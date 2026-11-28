package com.example.data

import androidx.compose.runtime.Immutable

enum class ServerRunState {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR
}

enum class LogCategory {
    INFO,
    HTTP,
    CMD,
    JS,
    PHP,
    SQL,
    ERROR
}

enum class StorageRootMode(val id: String, val label: String) {
    WORKSPACE("workspace", "Server Workspace"),
    DEVICE("device", "Penyimpanan HP")
}

@Immutable
data class LogEntry(
    val id: Long,
    val timestamp: String,
    val category: LogCategory,
    val message: String
)

@Immutable
data class ServerConfig(
    val port: Int = 8080,
    val pinEnabled: Boolean = false,
    val accessPin: String = "1234",
    val wakeLockEnabled: Boolean = true,
    val autoStartOnWifi: Boolean = false,
    val activeDatabase: String = "main.db",
    val autoRamGuardEnabled: Boolean = true,
    val ramThresholdPercent: Int = 75,
    val aggressiveThirdPartyKill: Boolean = true
)

@Immutable
data class RamBoostReport(
    val killedAppCount: Int = 0,
    val freedRamMb: Long = 0L,
    val beforeRamPercent: Int = 0,
    val afterRamPercent: Int = 0,
    val timestamp: String = "-",
    val triggerSource: String = "Manual",
    val killedSamples: List<String> = emptyList()
)

@Immutable
data class ListeningPortInfo(
    val port: Int,
    val protocol: String,
    val serviceName: String,
    val bindAddress: String
)

@Immutable
data class SystemMetrics(
    val cpuUsagePercent: Int = 0,
    val totalRamMb: Long = 0,
    val usedRamMb: Long = 0,
    val appHeapUsedMb: Long = 0,
    val appHeapMaxMb: Long = 0,
    val batteryPercent: Int = 100,
    val batteryTempCelsius: Float = 30.0f,
    val isCharging: Boolean = false,
    val chargingSource: String = "Battery",
    val cpuHistory: List<Int> = emptyList(),
    val ramHistory: List<Int> = emptyList()
) {
    val usedRamPercent: Int
        get() = if (totalRamMb > 0) ((usedRamMb * 100L) / totalRamMb).toInt().coerceIn(0, 100) else 0
}

@Immutable
data class ServerRuntimeSnapshot(
    val state: ServerRunState = ServerRunState.STOPPED,
    val port: Int = 8080,
    val lanAddresses: List<String> = emptyList(),
    val primaryUrl: String = "http://127.0.0.1:8080",
    val startedAtMillis: Long = 0L,
    val totalRequests: Long = 0L,
    val activeConnections: Int = 0,
    val errorMessage: String? = null,
    val wakeLockActive: Boolean = false,
    val wifiConnected: Boolean = false,
    val listeningPorts: List<ListeningPortInfo> = emptyList(),
    val lastRamBoost: RamBoostReport? = null,
    val batteryOptimizationIgnored: Boolean = false
)

@Immutable
data class FileNode(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val canRead: Boolean,
    val canWrite: Boolean,
    val extension: String
)

@Immutable
data class ColumnInfo(
    val cid: Int,
    val name: String,
    val type: String,
    val notNull: Boolean,
    val primaryKey: Boolean
)

@Immutable
data class TableInfo(
    val name: String,
    val rowCount: Long,
    val columns: List<ColumnInfo>
)

@Immutable
data class SqlQueryResult(
    val success: Boolean,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val affectedRows: Int = 0,
    val executionTimeMs: Long = 0L,
    val message: String = "",
    val error: String? = null
)

@Immutable
data class ScriptExecutionResult(
    val success: Boolean,
    val output: String,
    val error: String? = null,
    val durationMs: Long = 0L,
    val statusCode: Int = 200,
    val contentType: String = "text/plain"
)
