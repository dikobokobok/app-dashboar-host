package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PocketServerApp
import com.example.data.FileNode
import com.example.data.LogCategory
import com.example.data.LogEntry
import com.example.data.ServerConfig
import com.example.data.ServerRuntimeSnapshot
import com.example.data.SqlQueryResult
import com.example.data.StorageRootMode
import com.example.data.SystemMetrics
import com.example.data.TableInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FileBrowserUiState(
    val rootMode: StorageRootMode = StorageRootMode.WORKSPACE,
    val currentPath: String = "",
    val items: List<FileNode> = emptyList(),
    val searchQuery: String = "",
    val hasAllFilesAccess: Boolean = false,
    val errorMessage: String? = null,
    val openedFile: FileNode? = null,
    val editorContent: String = "",
    val isDirty: Boolean = false,
    val runOutput: String? = null
)

data class DatabaseUiState(
    val databases: List<String> = listOf("main.db"),
    val activeDatabase: String = "main.db",
    val tables: List<TableInfo> = emptyList(),
    val sqlQuery: String = "SELECT * FROM projects;",
    val queryResult: SqlQueryResult? = null,
    val isExecuting: Boolean = false
)

class ServerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PocketServerApp
    private val serverManager = app.serverManager
    private val storageManager = app.storageManager
    private val sqlEngine = app.sqlEngine
    private val scriptEngine = app.scriptEngine
    private val configStore = app.configStore

    val runtime: StateFlow<ServerRuntimeSnapshot> = serverManager.runtime
    val config: StateFlow<ServerConfig> = serverManager.config
    val metrics: StateFlow<SystemMetrics> = serverManager.metrics
    val logs: StateFlow<List<LogEntry>> = serverManager.logs
    val terminalCwd: StateFlow<String> = serverManager.terminalCwd

    private val _commandHistory = MutableStateFlow<List<String>>(
        listOf("pkg update", "pkg list-all", "boost", "htop", "neofetch", "ls -l", "node api/hello.js")
    )
    val commandHistory: StateFlow<List<String>> = _commandHistory.asStateFlow()

    private val _logFilter = MutableStateFlow<LogCategory?>(null)
    val logFilter: StateFlow<LogCategory?> = _logFilter.asStateFlow()

    private val _fileState = MutableStateFlow(
        FileBrowserUiState(hasAllFilesAccess = storageManager.hasAllFilesAccess())
    )
    val fileState: StateFlow<FileBrowserUiState> = _fileState.asStateFlow()

    private val _dbState = MutableStateFlow(DatabaseUiState())
    val dbState: StateFlow<DatabaseUiState> = _dbState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        loadFiles()
        refreshDatabaseMeta()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun startServer() = serverManager.startServer()

    fun stopServer() = serverManager.stopServer()

    fun restartServer() = serverManager.restartServer()

    fun boostRamNow() {
        serverManager.boostRamAsync("Dashboard Quick Boost") { report ->
            showMessage(
                "Boost RAM selesai: ${report.killedAppCount} aplikasi latar belakang ditutup (+${report.freedRamMb} MB dibebaskan)"
            )
        }
    }

    fun refreshPermissionsAndTelemetry() {
        serverManager.refreshTelemetryAndNetwork()
        val hasAccess = storageManager.hasAllFilesAccess()
        _fileState.update { it.copy(hasAllFilesAccess = hasAccess) }
        loadFiles()
    }

    fun updatePort(port: Int) {
        viewModelScope.launch {
            configStore.updatePort(port)
            showMessage("Port server disimpan: $port")
            if (runtime.value.state == com.example.data.ServerRunState.RUNNING) {
                serverManager.restartServer()
            } else {
                serverManager.refreshTelemetryAndNetwork()
            }
        }
    }

    fun updatePinConfig(enabled: Boolean, pin: String) {
        viewModelScope.launch {
            configStore.updatePinConfig(enabled, pin)
            showMessage(if (enabled) "Access PIN diaktifkan" else "Access PIN dinonaktifkan")
        }
    }

    fun toggleWakeLock(enabled: Boolean) {
        viewModelScope.launch { configStore.updateWakeLock(enabled) }
    }

    fun toggleAutoStartWifi(enabled: Boolean) {
        viewModelScope.launch { configStore.updateAutoStartOnWifi(enabled) }
    }

    fun toggleAutoRamGuard(enabled: Boolean) {
        viewModelScope.launch {
            configStore.updateAutoRamGuard(enabled)
            showMessage(if (enabled) "Auto-Guard Prioritas RAM diaktifkan" else "Auto-Guard Prioritas RAM dinonaktifkan")
        }
    }

    fun updateRamThresholdPercent(threshold: Int) {
        viewModelScope.launch {
            configStore.updateRamThresholdPercent(threshold)
            showMessage("Ambang batas Auto-Kill RAM disetel ke $threshold%")
        }
    }

    fun toggleAggressiveThirdPartyKill(enabled: Boolean) {
        viewModelScope.launch {
            configStore.updateAggressiveThirdPartyKill(enabled)
            showMessage(
                if (enabled) "Mode Agresif Maksimal (tutup semua aplikasi pihak ketiga) aktif"
                else "Mode Standar aktif"
            )
        }
    }

    fun setLogFilter(category: LogCategory?) {
        _logFilter.value = category
    }

    fun executeTerminalCommand(command: String) {
        val clean = command.trim()
        if (clean.isNotEmpty()) {
            _commandHistory.update { prev ->
                (prev.filterNot { it == clean } + clean).takeLast(50)
            }
        }
        viewModelScope.launch {
            serverManager.runTerminalCommand(command)
        }
    }

    fun clearTerminal() = serverManager.clearLogs()

    // --- File Manager Actions ---

    fun switchStorageRoot(mode: StorageRootMode) {
        val hasAccess = storageManager.hasAllFilesAccess()
        val initialPath = if (mode == StorageRootMode.DEVICE && hasAccess) {
            storageManager.deviceStorageRoot.absolutePath
        } else ""
        _fileState.update {
            it.copy(
                rootMode = mode,
                currentPath = initialPath,
                openedFile = null,
                editorContent = "",
                isDirty = false,
                runOutput = null,
                hasAllFilesAccess = hasAccess,
                errorMessage = null
            )
        }
        loadFiles(initialPath, mode)
    }

    fun navigateToPath(path: String) {
        loadFiles(path, _fileState.value.rootMode)
    }

    fun navigateUpDirectory() {
        val cur = _fileState.value.currentPath
        if (cur.isBlank() || cur == "/") return
        val mode = _fileState.value.rootMode
        val parent = java.io.File(cur).parent
        val nextPath = when {
            mode == StorageRootMode.WORKSPACE -> {
                val parts = cur.split("/").filter { it.isNotBlank() }.dropLast(1)
                parts.joinToString("/")
            }
            parent != null && parent.isNotBlank() -> parent
            else -> "/"
        }
        loadFiles(nextPath, mode)
    }

    fun updateFileSearch(query: String) {
        _fileState.update { it.copy(searchQuery = query) }
    }

    fun loadFiles(
        path: String = _fileState.value.currentPath,
        mode: StorageRootMode = _fileState.value.rootMode
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val hasAccess = storageManager.hasAllFilesAccess()
            if (mode == StorageRootMode.DEVICE && !hasAccess) {
                _fileState.update {
                    it.copy(
                        hasAllFilesAccess = false,
                        items = emptyList(),
                        errorMessage = null
                    )
                }
                return@launch
            }
            val effectivePath = if (mode == StorageRootMode.DEVICE && path.isBlank()) {
                storageManager.deviceStorageRoot.absolutePath
            } else path

            storageManager.listFiles(mode, effectivePath).fold(
                onSuccess = { (resolved, items) ->
                    _fileState.update {
                        it.copy(
                            currentPath = resolved,
                            items = items,
                            hasAllFilesAccess = hasAccess,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _fileState.update {
                        it.copy(
                            hasAllFilesAccess = hasAccess,
                            items = emptyList(),
                            errorMessage = err.message ?: "Gagal membuka direktori"
                        )
                    }
                }
            )
        }
    }

    fun openFile(node: FileNode) {
        if (node.isDirectory) {
            navigateToPath(node.relativePath)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.readTextFile(_fileState.value.rootMode, node.relativePath).fold(
                onSuccess = { content ->
                    _fileState.update {
                        it.copy(
                            openedFile = node,
                            editorContent = content,
                            isDirty = false,
                            runOutput = null,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    showMessage(err.message ?: "Tidak dapat membuka file")
                }
            )
        }
    }

    fun closeOpenedFile() {
        _fileState.update {
            it.copy(openedFile = null, editorContent = "", isDirty = false, runOutput = null)
        }
    }

    fun updateEditorContent(text: String) {
        _fileState.update { it.copy(editorContent = text, isDirty = true) }
    }

    fun saveOpenedFile() {
        val state = _fileState.value
        val file = state.openedFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.writeTextFile(state.rootMode, file.relativePath, state.editorContent).fold(
                onSuccess = { updated ->
                    _fileState.update { it.copy(openedFile = updated, isDirty = false) }
                    loadFiles(state.currentPath, state.rootMode)
                    showMessage("File ${updated.name} disimpan")
                },
                onFailure = { err ->
                    showMessage("Gagal menyimpan: ${err.message}")
                }
            )
        }
    }

    fun runOpenedScript() {
        val state = _fileState.value
        val file = state.openedFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = state.editorContent
            val output = when (file.extension) {
                "js", "mjs" -> {
                    val res = scriptEngine.executeJavaScript(content, file.name)
                    if (res.success) "[JS ${res.durationMs}ms]\n${res.output}" else "Error: ${res.error}"
                }
                "php" -> {
                    val res = scriptEngine.executePhpTemplate(content)
                    if (res.success) "[PHP-Lite ${res.durationMs}ms]\n${res.output}" else "Error: ${res.error}"
                }
                "sql" -> {
                    val res = sqlEngine.executeQuery(content)
                    if (res.success) "${res.message} (${res.executionTimeMs}ms)" else "SQL Error: ${res.error}"
                }
                else -> "Preview langsung tersedia untuk file .js, .php, .sql, atau .html via Web Server."
            }
            _fileState.update { it.copy(runOutput = output) }
        }
    }

    fun createNewFile(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val state = _fileState.value
        val targetPath = if (state.currentPath.isBlank()) clean else "${state.currentPath.trimEnd('/')}/$clean"
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.writeTextFile(state.rootMode, targetPath, "").fold(
                onSuccess = { node ->
                    loadFiles(state.currentPath, state.rootMode)
                    openFile(node)
                    showMessage("File $clean dibuat")
                },
                onFailure = { showMessage("Gagal membuat file: ${it.message}") }
            )
        }
    }

    fun createNewFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val state = _fileState.value
        val targetPath = if (state.currentPath.isBlank()) clean else "${state.currentPath.trimEnd('/')}/$clean"
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.createDirectory(state.rootMode, targetPath).fold(
                onSuccess = {
                    loadFiles(state.currentPath, state.rootMode)
                    showMessage("Folder $clean dibuat")
                },
                onFailure = { showMessage("Gagal membuat folder: ${it.message}") }
            )
        }
    }

    fun renameFileNode(node: FileNode, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.renameItem(_fileState.value.rootMode, node.relativePath, newName).fold(
                onSuccess = {
                    loadFiles()
                    showMessage("Nama diubah ke $newName")
                },
                onFailure = { showMessage("Gagal ubah nama: ${it.message}") }
            )
        }
    }

    fun deleteFileNode(node: FileNode) {
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.deleteItem(_fileState.value.rootMode, node.relativePath).fold(
                onSuccess = {
                    if (_fileState.value.openedFile?.relativePath == node.relativePath) {
                        closeOpenedFile()
                    }
                    loadFiles()
                    showMessage("Dihapus: ${node.name}")
                },
                onFailure = { showMessage("Gagal hapus: ${it.message}") }
            )
        }
    }

    fun importDocumentUri(uri: Uri, displayName: String) {
        val state = _fileState.value
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.importFromUri(state.rootMode, state.currentPath, uri, displayName).fold(
                onSuccess = { savedName ->
                    loadFiles(state.currentPath, state.rootMode)
                    showMessage("File $savedName diimpor")
                },
                onFailure = { showMessage("Gagal mengimpor: ${it.message}") }
            )
        }
    }

    // --- SQL Database Actions ---

    fun refreshDatabaseMeta() {
        viewModelScope.launch(Dispatchers.IO) {
            val dbs = sqlEngine.listDatabases()
            val tables = sqlEngine.getTables()
            _dbState.update {
                it.copy(
                    databases = dbs,
                    activeDatabase = sqlEngine.activeDbName,
                    tables = tables
                )
            }
        }
    }

    fun selectDatabase(dbName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            sqlEngine.useDatabase(dbName).onSuccess { active ->
                configStore.updateActiveDatabase(active)
                refreshDatabaseMeta()
                showMessage("Database aktif: $active")
            }
        }
    }

    fun createDatabase(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            sqlEngine.createDatabase(name).fold(
                onSuccess = { active ->
                    configStore.updateActiveDatabase(active)
                    refreshDatabaseMeta()
                    showMessage("Database $active dibuat")
                },
                onFailure = { showMessage("Gagal: ${it.message}") }
            )
        }
    }

    fun updateSqlQuery(sql: String) {
        _dbState.update { it.copy(sqlQuery = sql) }
    }

    fun runSqlQuery(overrideSql: String? = null) {
        val sqlToRun = (overrideSql ?: _dbState.value.sqlQuery).trim()
        if (sqlToRun.isEmpty()) return
        if (overrideSql != null) {
            _dbState.update { it.copy(sqlQuery = overrideSql) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _dbState.update { it.copy(isExecuting = true) }
            val result = sqlEngine.executeQuery(sqlToRun)
            val dbs = sqlEngine.listDatabases()
            val tables = sqlEngine.getTables()
            _dbState.update {
                it.copy(
                    isExecuting = false,
                    queryResult = result,
                    databases = dbs,
                    activeDatabase = sqlEngine.activeDbName,
                    tables = tables
                )
            }
        }
    }
}
