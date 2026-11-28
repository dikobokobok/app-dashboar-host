package com.example

import android.app.Application
import com.example.data.DeviceStorageManager
import com.example.data.ScriptRuntimeEngine
import com.example.data.ServerConfigStore
import com.example.data.SqlEngine
import com.example.data.SystemTelemetryProvider
import com.example.data.TerminalEngine
import com.example.server.ServerManager

class PocketServerApp : Application() {

    lateinit var configStore: ServerConfigStore
        private set
    lateinit var storageManager: DeviceStorageManager
        private set
    lateinit var sqlEngine: SqlEngine
        private set
    lateinit var scriptEngine: ScriptRuntimeEngine
        private set
    lateinit var telemetryProvider: SystemTelemetryProvider
        private set
    lateinit var terminalEngine: TerminalEngine
        private set
    lateinit var serverManager: ServerManager
        private set

    override fun onCreate() {
        super.onCreate()
        configStore = ServerConfigStore(this)
        storageManager = DeviceStorageManager(this)
        sqlEngine = SqlEngine(this)
        scriptEngine = ScriptRuntimeEngine(storageManager, sqlEngine)
        telemetryProvider = SystemTelemetryProvider(this)
        terminalEngine = TerminalEngine(storageManager, sqlEngine, scriptEngine, telemetryProvider)
        serverManager = ServerManager(
            context = this,
            configStore = configStore,
            storageManager = storageManager,
            sqlEngine = sqlEngine,
            scriptEngine = scriptEngine,
            telemetryProvider = telemetryProvider,
            terminalEngine = terminalEngine
        )
    }
}
