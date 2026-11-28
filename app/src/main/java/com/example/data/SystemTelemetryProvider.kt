package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.roundToInt

class SystemTelemetryProvider(private val context: Context) {

    private val activityManager by lazy {
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    }
    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    private val reusableMemInfo = ActivityManager.MemoryInfo()
    private val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    private val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    private var lastProcCpuMs: Long = Process.getElapsedCpuTime()
    private var lastWallMs: Long = SystemClock.elapsedRealtime()
    private val cpuHistory = ArrayDeque<Int>(16)
    private val ramHistory = ArrayDeque<Int>(16)

    @Volatile
    private var cachedLanIps: List<String> = emptyList()
    @Volatile
    private var lastLanIpScanMs: Long = 0L

    fun invalidateNetworkCache() {
        lastLanIpScanMs = 0L
    }

    @Synchronized
    fun readMetrics(): SystemMetrics {
        activityManager.getMemoryInfo(reusableMemInfo)

        val totalRamMb = (reusableMemInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = reusableMemInfo.availMem / (1024L * 1024L)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val ramPct = ((usedRamMb.toFloat() / totalRamMb.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

        val runtime = Runtime.getRuntime()
        val heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
        val heapMaxMb = runtime.maxMemory() / (1024L * 1024L)

        val cpuPct = sampleCpuPercent()

        val batteryStatus = context.registerReceiver(null, batteryFilter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 100
        val tempTenths = batteryStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10f
        val statusInt = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusInt == BatteryManager.BATTERY_STATUS_FULL
        val plugged = batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Adapter"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (isCharging) "Charging" else "Battery"
        }

        if (cpuHistory.size >= 16) cpuHistory.removeFirst()
        cpuHistory.addLast(cpuPct)
        if (ramHistory.size >= 16) ramHistory.removeFirst()
        ramHistory.addLast(ramPct)

        return SystemMetrics(
            cpuUsagePercent = cpuPct,
            totalRamMb = totalRamMb,
            usedRamMb = usedRamMb,
            appHeapUsedMb = heapUsedMb,
            appHeapMaxMb = heapMaxMb,
            batteryPercent = batteryPct.coerceIn(0, 100),
            batteryTempCelsius = tempC,
            isCharging = isCharging,
            chargingSource = source,
            cpuHistory = cpuHistory.toList(),
            ramHistory = ramHistory.toList()
        )
    }

    private fun sampleCpuPercent(): Int {
        val nowWall = SystemClock.elapsedRealtime()
        val nowProc = Process.getElapsedCpuTime()
        val wallDelta = (nowWall - lastWallMs).coerceAtLeast(1L)
        val procDelta = (nowProc - lastProcCpuMs).coerceAtLeast(0L)
        lastWallMs = nowWall
        lastProcCpuMs = nowProc

        val processPct = ((procDelta.toFloat() / (wallDelta * cpuCores).toFloat()) * 100f).roundToInt()
        return processPct.coerceIn(1, 100)
    }

    fun getLanIpv4Addresses(): List<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLanIpScanMs < 10_000L && cachedLanIps.isNotEmpty()) {
            return cachedLanIps
        }
        val addresses = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!addresses.contains(ip)) {
                            addresses.add(ip)
                        }
                    }
                }
            }
        }
        val sorted = addresses.sortedByDescending { it.startsWith("192.168.") || it.startsWith("10.") }
        cachedLanIps = sorted
        lastLanIpScanMs = now
        return sorted
    }

    fun isWifiConnected(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
