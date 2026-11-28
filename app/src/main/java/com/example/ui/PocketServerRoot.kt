package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ServerRunState
import com.example.ui.components.HardwareLedIndicator
import com.example.ui.screens.DatabaseScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.ServerDashboardScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PhosphorGreen
import com.example.ui.theme.RecessedBay
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class ServerTab(
    val route: String,
    val indexCode: String,
    val shortCode: String,
    val label: String
) {
    SERVER("server", "01", "SRV", "UNIT"),
    TERMINAL("terminal", "02", "TTY", "SHELL"),
    FILES("files", "03", "FS", "FILES"),
    DATABASE("database", "04", "SQL", "DATA")
}

@Composable
fun PocketServerRoot(
    viewModel: ServerViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableStateOf(ServerTab.SERVER) }

    val runtime by viewModel.runtime.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val terminalCwd by viewModel.terminalCwd.collectAsStateWithLifecycle()
    val commandHistory by viewModel.commandHistory.collectAsStateWithLifecycle()
    val logFilter by viewModel.logFilter.collectAsStateWithLifecycle()
    val fileState by viewModel.fileState.collectAsStateWithLifecycle()
    val dbState by viewModel.dbState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndTelemetry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showMessage("Izin notifikasi ditolak; status server tetap berjalan di latar belakang.")
        }
        viewModel.startServer()
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.refreshPermissionsAndTelemetry()
    }

    val allFilesSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsAndTelemetry()
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveUriDisplayName(context, uri)
            viewModel.importDocumentUri(uri, name)
        }
    }

    val requestStartServer: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startServer()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.startServer()
        }
    }

    val requestAllFilesAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val packageIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching {
                allFilesSettingsLauncher.launch(packageIntent)
            }.onFailure {
                val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                allFilesSettingsLauncher.launch(fallbackIntent)
            }
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    val batteryOptimizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsAndTelemetry()
    }

    val requestBatteryUnrestricted: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
            batteryOptimizationLauncher.launch(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                batteryOptimizationLauncher.launch(fallback)
            }.onFailure {
                viewModel.showMessage("Buka Pengaturan Baterai HP untuk menjadikan PocketServer Tanpa Pembatasan.")
            }
        }
    }

    val copyUrl: (String) -> Unit = { url ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("PocketServer URL", url))
        viewModel.showMessage("URL disalin: $url")
    }

    val openBrowser: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            viewModel.showMessage("Tidak ada browser tersedia untuk membuka $url")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                SwissChassisTopBar(
                    selectedTab = selectedTab,
                    serverRunning = runtime.state == ServerRunState.RUNNING,
                    primaryUrl = runtime.primaryUrl,
                    cpuPercent = metrics.cpuUsagePercent
                )
            },
            bottomBar = {
                if (!isWide) {
                    HardwareModuleSelectorBar(
                        selectedTab = selectedTab,
                        serverRunning = runtime.state == ServerRunState.RUNNING,
                        onSelectTab = { selectedTab = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    HardwareModuleSideRail(
                        selectedTab = selectedTab,
                        serverRunning = runtime.state == ServerRunState.RUNNING,
                        onSelectTab = { selectedTab = it }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        ServerTab.SERVER -> ServerDashboardScreen(
                            runtime = runtime,
                            config = config,
                            metrics = metrics,
                            recentLogs = logs,
                            onStartServer = requestStartServer,
                            onStopServer = viewModel::stopServer,
                            onRestartServer = viewModel::restartServer,
                            onBoostRam = viewModel::boostRamNow,
                            onCopyUrl = copyUrl,
                            onOpenBrowser = openBrowser,
                            onUpdatePort = viewModel::updatePort,
                            onUpdatePin = viewModel::updatePinConfig,
                            onToggleWakeLock = viewModel::toggleWakeLock,
                            onToggleAutoWifi = viewModel::toggleAutoStartWifi,
                            onToggleAutoRamGuard = viewModel::toggleAutoRamGuard,
                            onUpdateRamThreshold = viewModel::updateRamThresholdPercent,
                            onToggleAggressiveKill = viewModel::toggleAggressiveThirdPartyKill,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted
                        )

                        ServerTab.TERMINAL -> TerminalScreen(
                            logs = logs,
                            currentCwd = terminalCwd,
                            commandHistory = commandHistory,
                            activeFilter = logFilter,
                            onSelectFilter = viewModel::setLogFilter,
                            onExecuteCommand = viewModel::executeTerminalCommand,
                            onClearLogs = viewModel::clearTerminal
                        )

                        ServerTab.FILES -> FileManagerScreen(
                            state = fileState,
                            isExpandedLayout = isWide,
                            serverRunning = runtime.state == ServerRunState.RUNNING,
                            serverPrimaryUrl = runtime.primaryUrl,
                            onSwitchRoot = viewModel::switchStorageRoot,
                            onRequestAllFilesAccess = requestAllFilesAccess,
                            onNavigatePath = viewModel::navigateToPath,
                            onNavigateUp = viewModel::navigateUpDirectory,
                            onRefresh = { viewModel.loadFiles() },
                            onSearchChange = viewModel::updateFileSearch,
                            onOpenFile = viewModel::openFile,
                            onCloseFile = viewModel::closeOpenedFile,
                            onEditorContentChange = viewModel::updateEditorContent,
                            onSaveFile = viewModel::saveOpenedFile,
                            onRunScript = viewModel::runOpenedScript,
                            onOpenUrlInBrowser = openBrowser,
                            onCreateFile = viewModel::createNewFile,
                            onCreateFolder = viewModel::createNewFolder,
                            onRenameNode = viewModel::renameFileNode,
                            onDeleteNode = viewModel::deleteFileNode,
                            onImportFileClick = { importDocumentLauncher.launch(arrayOf("*/*")) }
                        )

                        ServerTab.DATABASE -> DatabaseScreen(
                            state = dbState,
                            onSelectDatabase = viewModel::selectDatabase,
                            onCreateDatabase = viewModel::createDatabase,
                            onRefreshMeta = viewModel::refreshDatabaseMeta,
                            onSqlChange = viewModel::updateSqlQuery,
                            onExecuteSql = viewModel::runSqlQuery
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwissChassisTopBar(
    selectedTab: ServerTab,
    serverRunning: Boolean,
    primaryUrl: String,
    cpuPercent: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CarbonSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = SignalOrange,
                    shape = RoundedCornerShape(1.dp)
                ) {
                    Text(
                        text = "PS//01",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = ObsidianBg,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "MOD.${selectedTab.indexCode} // ${selectedTab.shortCode}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = primaryUrl.removePrefix("http://"),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = if (serverRunning) PhosphorGreen else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                HardwareLedIndicator(
                    label = "CPU $cpuPercent%",
                    active = serverRunning,
                    activeColor = if (serverRunning) PhosphorGreen else TextMuted,
                    pulseWhenActive = serverRunning
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
    }
}

@Composable
private fun HardwareModuleSelectorBar(
    selectedTab: ServerTab,
    serverRunning: Boolean,
    onSelectTab: (ServerTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CarbonSurface)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            ServerTab.entries.forEachIndexed { idx, tab ->
                if (idx > 0) {
                    VerticalDivider(thickness = 1.dp, color = CarbonBorder)
                }
                val selected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selected) CarbonElevated else CarbonSurface)
                        .clickable { onSelectTab(tab) }
                        .minimumInteractiveComponentSize()
                        .testTag("nav_tab_${tab.route}")
                ) {
                    // Top physical indicator bar on active hardware key
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (selected) SignalOrange else Color.Transparent)
                            .align(Alignment.TopCenter)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "[${tab.indexCode}]",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = if (selected) SignalOrange else TextMuted
                            )
                            Text(
                                text = tab.shortCode,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = if (selected) TextSecondary else TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareModuleSideRail(
    selectedTab: ServerTab,
    serverRunning: Boolean,
    onSelectTab: (ServerTab) -> Unit
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(88.dp)
                .fillMaxHeight()
                .background(CarbonSurface)
        ) {
            ServerTab.entries.forEachIndexed { idx, tab ->
                if (idx > 0) {
                    HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
                }
                val selected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(if (selected) CarbonElevated else CarbonSurface)
                        .clickable { onSelectTab(tab) }
                        .minimumInteractiveComponentSize()
                        .testTag("rail_tab_${tab.route}")
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(if (selected) SignalOrange else Color.Transparent)
                            .align(Alignment.CenterStart)
                    )
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "[${tab.indexCode}] ${tab.shortCode}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (selected) SignalOrange else TextSecondary
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp
                            ),
                            color = if (selected) TextPrimary else TextMuted
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RecessedBay)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                HardwareLedIndicator(
                    label = if (serverRunning) "ONLINE" else "STBY",
                    active = serverRunning,
                    activeColor = PhosphorGreen
                )
            }
        }
        VerticalDivider(thickness = 1.dp, color = CarbonBorder)
    }
}

private fun resolveUriDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                return cursor.getString(idx) ?: "imported_file"
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_file"
}
