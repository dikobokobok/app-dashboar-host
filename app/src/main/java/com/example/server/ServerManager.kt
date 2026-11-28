package com.example.server

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.ContextCompat
import com.example.data.DeviceStorageManager
import com.example.data.ListeningPortInfo
import com.example.data.LogCategory
import com.example.data.LogEntry
import com.example.data.ScriptRuntimeEngine
import com.example.data.ServerConfig
import com.example.data.ServerConfigStore
import com.example.data.ServerRunState
import com.example.data.ServerRuntimeSnapshot
import com.example.data.SqlEngine
import com.example.data.SystemMetrics
import com.example.data.SystemTelemetryProvider
import com.example.data.TerminalEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class ServerManager(
    private val context: Context,
    val configStore: ServerConfigStore,
    val storageManager: DeviceStorageManager,
    val sqlEngine: SqlEngine,
    val scriptEngine: ScriptRuntimeEngine,
    val telemetryProvider: SystemTelemetryProvider,
    val terminalEngine: TerminalEngine
) {
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val logIdGen = AtomicLong(1L)

    private val _config = MutableStateFlow(ServerConfig())
    val config: StateFlow<ServerConfig> = _config.asStateFlow()

    private val _runtime = MutableStateFlow(ServerRuntimeSnapshot())
    val runtime: StateFlow<ServerRuntimeSnapshot> = _runtime.asStateFlow()

    private val _metrics = MutableStateFlow(SystemMetrics())
    val metrics: StateFlow<SystemMetrics> = _metrics.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _terminalCwd = MutableStateFlow(terminalEngine.getDisplayPath())
    val terminalCwd: StateFlow<String> = _terminalCwd.asStateFlow()

    private val _logStream = MutableSharedFlow<LogEntry>(extraBufferCapacity = 64)
    val logStream: SharedFlow<LogEntry> = _logStream.asSharedFlow()

    init {
        managerScope.launch {
            configStore.configFlow.collect { cfg ->
                _config.value = cfg
                sqlEngine.useDatabase(cfg.activeDatabase)
            }
        }
        refreshTelemetryAndNetwork()
        appendLog(
            LogCategory.INFO,
            "Welcome to PocketServer Terminal (GNU/Linux Android Shell)\n" +
                " * Documentation & CLI : ketik 'help' atau 'neofetch'\n" +
                " * Embedded Runtimes   : node (Rhino ES6), php (PHP-Lite 8.2), sql (SQLite/MySQL)"
        )
        registerWifiMonitor()
    }

    fun startServer() {
        if (_runtime.value.state == ServerRunState.RUNNING || _runtime.value.state == ServerRunState.STARTING) {
            return
        }
        _runtime.update { it.copy(state = ServerRunState.STARTING, errorMessage = null) }
        val intent = Intent(context, MiniServerService::class.java).apply {
            action = MiniServerService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopServer() {
        val intent = Intent(context, MiniServerService::class.java).apply {
            action = MiniServerService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun restartServer() {
        managerScope.launch {
            stopServer()
            kotlinx.coroutines.delay(500)
            startServer()
        }
    }

    fun updateRuntimeFromService(
        state: ServerRunState,
        port: Int = _config.value.port,
        wakeLockActive: Boolean = false,
        errorMessage: String? = null
    ) {
        val ips = telemetryProvider.getLanIpv4Addresses()
        val primaryIp = ips.firstOrNull() ?: "127.0.0.1"
        val ports = if (state == ServerRunState.RUNNING) {
            listOf(
                ListeningPortInfo(port, "HTTP/SSE", "Web Dashboard & Hosted Site", "0.0.0.0"),
                ListeningPortInfo(port, "JS/API", "Rhino Embedded JS Runner (/site/api/*)", "0.0.0.0"),
                ListeningPortInfo(port, "PHP-Lite", "Embedded PHP Script Evaluator", "0.0.0.0"),
                ListeningPortInfo(0, "LOCAL", "SQLite SQL Engine (${sqlEngine.activeDbName})", "127.0.0.1")
            )
        } else {
            emptyList()
        }
        _runtime.update { cur ->
            cur.copy(
                state = state,
                port = port,
                lanAddresses = ips,
                primaryUrl = "http://$primaryIp:$port",
                startedAtMillis = if (state == ServerRunState.RUNNING && cur.startedAtMillis == 0L) System.currentTimeMillis()
                else if (state != ServerRunState.RUNNING) 0L else cur.startedAtMillis,
                errorMessage = errorMessage,
                wakeLockActive = wakeLockActive,
                wifiConnected = telemetryProvider.isWifiConnected(),
                listeningPorts = ports
            )
        }
    }

    fun incrementRequestCount() {
        _runtime.update { it.copy(totalRequests = it.totalRequests + 1) }
    }

    fun adjustActiveConnections(delta: Int) {
        _runtime.update { it.copy(activeConnections = (it.activeConnections + delta).coerceAtLeast(0)) }
    }

    fun refreshTelemetryAndNetwork() {
        _metrics.value = telemetryProvider.readMetrics()
        val ips = telemetryProvider.getLanIpv4Addresses()
        val port = _config.value.port
        val primaryIp = ips.firstOrNull() ?: "127.0.0.1"
        _runtime.update {
            it.copy(
                lanAddresses = ips,
                primaryUrl = "http://$primaryIp:$port",
                wifiConnected = telemetryProvider.isWifiConnected()
            )
        }
    }

    fun appendLog(category: LogCategory, message: String) {
        val ts = synchronized(timeFormat) { timeFormat.format(Date()) }
        val entry = LogEntry(
            id = logIdGen.getAndIncrement(),
            timestamp = ts,
            category = category,
            message = message
        )
        _logs.update { current ->
            if (current.size >= 160) current.drop(current.size - 159) + entry else current + entry
        }
        _logStream.tryEmit(entry)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    suspend fun runTerminalCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        val cwdPrompt = terminalEngine.getDisplayPath()
        appendLog(LogCategory.CMD, "__PROMPT__:${cwdPrompt}__CMD__:$trimmed")
        val res = terminalEngine.execute(trimmed, _runtime.value)
        _terminalCwd.value = terminalEngine.getDisplayPath()
        if (res.clearScreen) {
            clearLogs()
            return
        }
        if (res.output.isNotBlank()) {
            appendLog(res.category, res.output)
        }
        if (res.requestRestart) {
            restartServer()
        }
    }

    private fun registerWifiMonitor() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    telemetryProvider.invalidateNetworkCache()
                    refreshTelemetryAndNetwork()
                    if (_config.value.autoStartOnWifi && _runtime.value.state == ServerRunState.STOPPED) {
                        appendLog(LogCategory.INFO, "Wi-Fi terhubung, auto-start server aktif...")
                        startServer()
                    }
                }

                override fun onLost(network: Network) {
                    telemetryProvider.invalidateNetworkCache()
                    refreshTelemetryAndNetwork()
                }
            })
        }
    }
}
