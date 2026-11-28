package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.components.SwissHardwareIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LogEntry
import com.example.data.ServerConfig
import com.example.data.ServerRunState
import com.example.data.ServerRuntimeSnapshot
import com.example.data.SystemMetrics
import com.example.ui.components.HardwareDipSwitch
import com.example.ui.components.HardwareLedIndicator
import com.example.ui.components.PinConfigDialog
import com.example.ui.components.PortConfigDialog
import com.example.ui.components.StatusBeaconBadge
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.TactileDialTelemetryCell
import com.example.ui.components.drawSwissRegistrationBorder
import com.example.ui.theme.AmberLed
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonLed
import com.example.ui.theme.CrimsonLedDim
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PhosphorGreen
import com.example.ui.theme.RecessedBay
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TechnicalCyan
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun ServerDashboardScreen(
    runtime: ServerRuntimeSnapshot,
    config: ServerConfig,
    metrics: SystemMetrics,
    recentLogs: List<LogEntry>,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onRestartServer: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onUpdatePort: (Int) -> Unit,
    onUpdatePin: (Boolean, String) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onToggleAutoWifi: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPortDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(runtime.state) {
        while (runtime.state == ServerRunState.RUNNING) {
            nowMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    val uptimeSeconds = if (runtime.state == ServerRunState.RUNNING && runtime.startedAtMillis > 0L) {
        ((nowMillis - runtime.startedAtMillis) / 1000L).coerceAtLeast(0L)
    } else 0L

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // SECTION 01: MASTER HARDWARE CONTROL UNIT
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "01",
                    title = "MASTER SERVER UNIT",
                    specCode = "MDL // PS-ARM64-V1"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Top Row: Editorial Title + Physical LED Array
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "NODE // 0.0.0.0:${runtime.port}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        letterSpacing = 1.2.sp,
                                        fontSize = 10.sp
                                    ),
                                    color = SignalOrange
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "POCKETSERVER",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 28.sp,
                                        letterSpacing = (-1.0).sp
                                    ),
                                    color = TextPrimary
                                )
                            }
                            StatusBeaconBadge(
                                state = runtime.state,
                                modifier = Modifier.testTag("server_status_badge")
                            )
                        }

                        // Physical 4-LED Status Strip
                        Surface(
                            color = RecessedBay,
                            shape = RoundedCornerShape(1.dp),
                            border = BorderStroke(1.dp, CarbonBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HardwareLedIndicator(
                                    label = "HTTPD",
                                    active = runtime.state == ServerRunState.RUNNING,
                                    activeColor = PhosphorGreen,
                                    pulseWhenActive = true
                                )
                                HardwareLedIndicator(
                                    label = "WAKELOCK",
                                    active = runtime.wakeLockActive,
                                    activeColor = SignalOrange
                                )
                                HardwareLedIndicator(
                                    label = "WLAN",
                                    active = runtime.wifiConnected,
                                    activeColor = TechnicalCyan
                                )
                                HardwareLedIndicator(
                                    label = "PIN-LOCK",
                                    active = config.pinEnabled,
                                    activeColor = AmberLed
                                )
                            }
                        }

                        // Recessed Monospace LCD Readout Bay (LAN URL + Uptime + Tactile Action Keys)
                        Surface(
                            color = RecessedBay,
                            shape = RoundedCornerShape(2.dp),
                            border = BorderStroke(1.dp, CarbonBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (runtime.wifiConnected) "LAN ENDPOINT [WI-FI]" else "LOOPBACK ENDPOINT [LOCAL]",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            letterSpacing = 1.sp
                                        ),
                                        color = TextMuted
                                    )
                                    Text(
                                        text = "UPTIME ${formatUptime(uptimeSeconds)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = if (runtime.state == ServerRunState.RUNNING) PhosphorGreen else TextMuted
                                    )
                                }

                                Text(
                                    text = runtime.primaryUrl,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 19.sp
                                    ),
                                    color = if (runtime.state == ServerRunState.RUNNING) PhosphorGreen else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                HorizontalDivider(thickness = 1.dp, color = CarbonBorder.copy(alpha = 0.6f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TactileKeyButton(
                                        label = "COPY URL",
                                        icon = SwissHardwareIcons.ContentCopy,
                                        onClick = { onCopyUrl(runtime.primaryUrl) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("copy_url_button")
                                    )
                                    TactileKeyButton(
                                        label = "WEB CONSOLE",
                                        icon = SwissHardwareIcons.OpenInNew,
                                        enabled = runtime.state == ServerRunState.RUNNING,
                                        accentColor = SignalOrange,
                                        onClick = { onOpenBrowser(runtime.primaryUrl) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("open_dashboard_button")
                                    )
                                }
                            }
                        }

                        if (!runtime.errorMessage.isNullOrBlank()) {
                            Surface(
                                color = CrimsonLedDim,
                                shape = RoundedCornerShape(1.dp),
                                border = BorderStroke(1.dp, CrimsonLed)
                            ) {
                                Text(
                                    text = "FAULT // ${runtime.errorMessage}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Mechanical Master Power Engage / Cutoff Switch Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isRunning = runtime.state == ServerRunState.RUNNING || runtime.state == ServerRunState.STARTING
                            Surface(
                                shape = RoundedCornerShape(2.dp),
                                color = if (isRunning) CrimsonLedDim else SignalOrange,
                                border = BorderStroke(1.dp, if (isRunning) CrimsonLed else SignalOrange),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clickable { if (isRunning) onStopServer() else onStartServer() }
                                    .testTag("toggle_server_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = SwissHardwareIcons.PowerSettingsNew,
                                            contentDescription = null,
                                            tint = if (isRunning) CrimsonLed else ObsidianBg,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = if (isRunning) "CUTOFF DAEMON [STOP]" else "ENGAGE DAEMON [START]",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.8.sp
                                                ),
                                                color = if (isRunning) TextPrimary else ObsidianBg
                                            )
                                            Text(
                                                text = if (isRunning) "FOREGROUND SERVICE ACTIVE" else "READY TO BIND 0.0.0.0:${config.port}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 9.sp
                                                ),
                                                color = if (isRunning) CrimsonLed else ObsidianBg.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isRunning) "[I/O: 1]" else "[I/O: 0]",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isRunning) CrimsonLed else ObsidianBg
                                    )
                                }
                            }

                            if (runtime.state == ServerRunState.RUNNING) {
                                Surface(
                                    shape = RoundedCornerShape(2.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(1.dp, CarbonBorder),
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clickable(onClick = onRestartServer)
                                        .testTag("restart_server_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Restart server",
                                            tint = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECTION 02: SWISS TELEMETRY DIAL & LED MATRIX RACK (2x2 Exposed Hairline Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "02",
                    title = "HARDWARE TELEMETRY MATRIX",
                    specCode = "SMPL // 2000MS"
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TactileDialTelemetryCell(
                            code = "CH.01",
                            label = "CPU LOAD",
                            valueText = "${metrics.cpuUsagePercent}",
                            unitText = "%",
                            subtitle = "${Runtime.getRuntime().availableProcessors()} CORES // ARM64",
                            fraction = metrics.cpuUsagePercent / 100f,
                            accentColor = SignalOrange,
                            useRadialDial = true,
                            history = metrics.cpuHistory,
                            modifier = Modifier.weight(1f)
                        )
                        val ramFrac = if (metrics.totalRamMb > 0) metrics.usedRamMb.toFloat() / metrics.totalRamMb.toFloat() else 0f
                        TactileDialTelemetryCell(
                            code = "CH.02",
                            label = "SYSTEM RAM",
                            valueText = "${metrics.usedRamMb}",
                            unitText = "MB",
                            subtitle = "TOT ${metrics.totalRamMb}M // HEAP ${metrics.appHeapUsedMb}M",
                            fraction = ramFrac,
                            accentColor = PhosphorGreen,
                            useRadialDial = true,
                            history = metrics.ramHistory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TactileDialTelemetryCell(
                            code = "CH.03",
                            label = "POWER CELL",
                            valueText = "${metrics.batteryPercent}",
                            unitText = "%",
                            subtitle = "${String.format("%.1f", metrics.batteryTempCelsius)}°C // ${metrics.chargingSource.uppercase()}",
                            fraction = metrics.batteryPercent / 100f,
                            accentColor = AmberLed,
                            useRadialDial = false,
                            history = listOf(metrics.batteryPercent),
                            modifier = Modifier.weight(1f)
                        )
                        val trafficFrac = ((runtime.activeConnections * 20) + (runtime.totalRequests % 100).toInt()).coerceIn(5, 100) / 100f
                        TactileDialTelemetryCell(
                            code = "CH.04",
                            label = "HTTP I/O",
                            valueText = "${runtime.totalRequests}",
                            unitText = "REQ",
                            subtitle = "ACTIVE SOCKETS: ${runtime.activeConnections}",
                            fraction = if (runtime.state == ServerRunState.RUNNING) trafficFrac else 0f,
                            accentColor = TechnicalCyan,
                            useRadialDial = false,
                            history = metrics.cpuHistory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // SECTION 03: PATCHBAY PORT & RUNTIME SPECIFICATION TABLE
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "03",
                    title = "PATCHBAY // ACTIVE PORTS & RUNTIMES",
                    specCode = "RTM // 4 ENGINES"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Blueprint Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RecessedBay)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("PROTO", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.width(68.dp))
                            Text("BIND", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.width(76.dp))
                            Text("SERVICE / ENGINE", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1f))
                            Text("PORT", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        if (runtime.listeningPorts.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "NO ACTIVE SOCKETS // PRESS ENGAGE DAEMON TO OPEN PORTS",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextSecondary
                                )
                                HardwareLedIndicator(label = "IDLE", active = false)
                            }
                        } else {
                            runtime.listeningPorts.forEachIndexed { idx, p ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = CarbonBorder.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = p.protocol,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = SignalOrange,
                                        modifier = Modifier.width(68.dp)
                                    )
                                    Text(
                                        text = p.bindAddress,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = TextSecondary,
                                        modifier = Modifier.width(76.dp)
                                    )
                                    Text(
                                        text = p.serviceName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (p.port > 0) ":${p.port}" else "LOCAL",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = PhosphorGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECTION 04: HARDWARE DIP SWITCH CONFIGURATION RACK
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "04",
                    title = "DIP SWITCH // HARDWARE CONFIG",
                    specCode = "CFG // NVRAM"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwissConfigActionRow(
                            swCode = "SW-1",
                            title = "TCP LISTENING PORT",
                            specValue = "PORT ${config.port}",
                            subtitle = "Socket bind port untuk HTTP, SSE, & Web Console",
                            testTag = "config_port_row",
                            onClick = { showPortDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissConfigActionRow(
                            swCode = "SW-2",
                            title = "WEB DASHBOARD PIN GUARD",
                            specValue = if (config.pinEnabled) "LOCKED" else "OPEN",
                            subtitle = if (config.pinEnabled) "Header X-Server-Pin wajib untuk akses admin LAN" else "Akses bebas di jaringan Wi-Fi lokal",
                            testTag = "config_pin_row",
                            onClick = { showPinDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissDipSwitchRow(
                            swCode = "SW-3",
                            title = "CPU WAKELOCK & WIFI LOCK",
                            subtitle = "Jaga server tetap hidup saat layar HP mati",
                            checked = config.wakeLockEnabled,
                            testTag = "config_wakelock_switch",
                            onCheckedChange = onToggleWakeLock
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissDipSwitchRow(
                            swCode = "SW-4",
                            title = "AUTO-ENGAGE ON WLAN",
                            subtitle = "Nyalakan daemon otomatis saat Wi-Fi tersambung",
                            checked = config.autoStartOnWifi,
                            testTag = "config_autowifi_switch",
                            onCheckedChange = onToggleAutoWifi
                        )
                    }
                }
            }
        }

        // SECTION 05: LIVE SERIAL MONITOR STRIP
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "05",
                    title = "SERIAL LOG // TAIL -N 5",
                    specCode = "STDOUT // TTY1"
                )

                Surface(
                    color = RecessedBay,
                    shape = RoundedCornerShape(1.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tail = recentLogs.takeLast(5)
                        if (tail.isEmpty()) {
                            Text(
                                text = "-- NO SERIAL TELEMETRY RECORDED --",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextMuted
                            )
                        } else {
                            tail.forEach { entry ->
                                val cleanMsg = if (entry.message.startsWith("__PROMPT__:")) {
                                    val after = entry.message.removePrefix("__PROMPT__:")
                                    val cwd = after.substringBefore("__CMD__:", "~")
                                    val cmd = after.substringAfter("__CMD__:", "")
                                    "u0_a241@pocketserver:$cwd$ $cmd"
                                } else entry.message
                                Text(
                                    text = "${entry.timestamp}  $cleanMsg",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp
                                    ),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPortDialog) {
        PortConfigDialog(
            currentPort = config.port,
            onDismiss = { showPortDialog = false },
            onConfirm = { newPort ->
                showPortDialog = false
                onUpdatePort(newPort)
            }
        )
    }

    if (showPinDialog) {
        PinConfigDialog(
            pinEnabled = config.pinEnabled,
            currentPin = config.accessPin,
            onDismiss = { showPinDialog = false },
            onConfirm = { enabled, pin ->
                showPinDialog = false
                onUpdatePin(enabled, pin)
            }
        )
    }
}

@Composable
private fun TactileKeyButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = TextPrimary
) {
    Surface(
        shape = RoundedCornerShape(2.dp),
        color = if (enabled) CarbonElevated else ObsidianBg,
        border = BorderStroke(1.dp, if (enabled) CarbonBorder else CarbonBorder.copy(alpha = 0.4f)),
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accentColor else TextMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = if (enabled) accentColor else TextMuted
            )
        }
    }
}

@Composable
private fun SwissConfigActionRow(
    swCode: String,
    title: String,
    specValue: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = RecessedBay,
            shape = RoundedCornerShape(1.dp),
            border = BorderStroke(1.dp, CarbonBorder)
        ) {
            Text(
                text = swCode,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = SignalOrange,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Surface(
            color = CarbonElevated,
            shape = RoundedCornerShape(2.dp),
            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f))
        ) {
            Text(
                text = "[$specValue]",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = SignalOrange,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun SwissDipSwitchRow(
    swCode: String,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = RecessedBay,
            shape = RoundedCornerShape(1.dp),
            border = BorderStroke(1.dp, CarbonBorder)
        ) {
            Text(
                text = swCode,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = if (checked) PhosphorGreen else TextMuted,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        HardwareDipSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun formatUptime(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
