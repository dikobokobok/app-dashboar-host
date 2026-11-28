package com.example.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PocketServerApp
import com.example.R
import com.example.data.LogCategory
import com.example.data.ServerRunState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MiniServerService : Service() {

    companion object {
        const val ACTION_START = "com.example.server.ACTION_START"
        const val ACTION_STOP = "com.example.server.ACTION_STOP"
        private const val CHANNEL_ID = "pocket_server_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var httpServer: EmbeddedHttpServer? = null
    private var telemetryJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val serverManager: ServerManager
        get() = (application as PocketServerApp).serverManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startForegroundWithNotification("Memulai server & mengaktifkan prioritas RAM...")
                startServerEngine()
                return START_STICKY
            }
        }
        return START_STICKY
    }

    private fun startServerEngine() {
        if (httpServer != null) return
        val cfg = serverManager.config.value
        val port = cfg.port

        try {
            serverManager.ramOptimizer.elevateServerProcessPriority()
            acquireLocks(cfg.wakeLockEnabled)

            val server = EmbeddedHttpServer(
                port = port,
                storageManager = serverManager.storageManager,
                sqlEngine = serverManager.sqlEngine,
                scriptEngine = serverManager.scriptEngine,
                terminalEngine = serverManager.terminalEngine,
                getConfig = { serverManager.config.value },
                getSnapshot = { serverManager.runtime.value },
                getMetrics = { serverManager.metrics.value },
                getRecentLogs = { serverManager.logs.value },
                logStream = serverManager.logStream,
                onLog = { cat, msg -> serverManager.appendLog(cat, msg) },
                onRequestIncrement = { serverManager.incrementRequestCount() },
                onActiveConnectionDelta = { delta -> serverManager.adjustActiveConnections(delta) },
                onRequestRestart = { serverManager.restartServer() },
                onRequestRamBoost = { source -> serverManager.boostRamNow(source) }
            )
            server.start()
            httpServer = server

            val wakeActive = wakeLock?.isHeld == true
            serverManager.updateRuntimeFromService(
                state = ServerRunState.RUNNING,
                port = port,
                wakeLockActive = wakeActive
            )

            // Perform initial background process sweep when server starts if Auto RAM Guard is active
            if (cfg.autoRamGuardEnabled) {
                serviceScope.launch {
                    serverManager.boostRamNow("Server Startup Priority")
                }
            }

            val snap = serverManager.runtime.value
            serverManager.appendLog(
                LogCategory.INFO,
                "Server HTTP & Web Dashboard aktif di ${snap.primaryUrl} (Bind 0.0.0.0:$port)"
            )
            updateNotification("${snap.primaryUrl} • Prioritas RAM Utama Aktif")

            telemetryJob?.cancel()
            telemetryJob = serviceScope.launch {
                while (isActive) {
                    serverManager.refreshTelemetryAndNetwork()
                    serverManager.checkAndRunAutoRamGuard()
                    val activeConns = serverManager.runtime.value.activeConnections
                    delay(if (activeConns > 0) 2500L else 4000L)
                }
            }
        } catch (e: Exception) {
            serverManager.appendLog(LogCategory.ERROR, "Gagal memulai server pada port $port: ${e.message}")
            serverManager.updateRuntimeFromService(
                state = ServerRunState.ERROR,
                port = port,
                wakeLockActive = false,
                errorMessage = e.message ?: "Port $port tidak dapat dibuka"
            )
            stopAllAndSelf()
        }
    }

    private fun acquireLocks(enableWakeLock: Boolean) {
        if (enableWakeLock) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PocketServer::MiniServerWakeLock").apply {
                setReferenceCounted(false)
                acquire(12 * 60 * 60 * 1000L)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "PocketServer::WifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun stopAllAndSelf() {
        telemetryJob?.cancel()
        telemetryJob = null
        httpServer?.stop()
        httpServer = null
        releaseLocks()
        if (serverManager.runtime.value.state != ServerRunState.ERROR) {
            serverManager.updateRuntimeFromService(state = ServerRunState.STOPPED, wakeLockActive = false)
            serverManager.appendLog(LogCategory.INFO, "Server dihentikan.")
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        httpServer?.stop()
        httpServer = null
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundWithNotification(subtitle: String) {
        val notification = buildNotification(subtitle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(subtitle: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(subtitle))
    }

    private fun buildNotification(subtitle: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MiniServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title_running))
            .setContentText(subtitle)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
