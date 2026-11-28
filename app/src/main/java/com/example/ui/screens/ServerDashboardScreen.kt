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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.components.SwissHardwareIcons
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
import com.example.ui.theme.PhosphorGreenDim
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
    onBoostRam: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onUpdatePort: (Int) -> Unit,
    onUpdatePin: (Boolean, String) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onToggleAutoWifi: (Boolean) -> Unit,
    onToggleAutoRamGuard: (Boolean) -> Unit,
    onUpdateRamThreshold: (Int) -> Unit,
    onToggleAggressiveKill: (Boolean) -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // SECTION 01: STATUS SERVER & TOMBOL AKSI CEPAT 1-KETUKAN (MOBILE-FRIENDLY)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "01",
                    title = "KONTROL UTAMA SERVER",
                    specCode = "PRIORITAS RAM AKTIF"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Top Row: Nama Server & Status Badge Jelas
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (runtime.wifiConnected) "JARINGAN WI-FI LOKAL • PORT ${runtime.port}" else "MODE LOKAL HP • PORT ${runtime.port}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        letterSpacing = 0.8.sp,
                                        fontSize = 10.5.sp
                                    ),
                                    color = SignalOrange
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "PocketServer",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 26.sp,
                                        letterSpacing = (-0.6).sp
                                    ),
                                    color = TextPrimary
                                )
                            }
                            StatusBeaconBadge(
                                state = runtime.state,
                                modifier = Modifier.testTag("server_status_badge")
                            )
                        }

                        // Indikator Status Ringkas & Mudah Dipahami
                        Surface(
                            color = RecessedBay,
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, CarbonBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HardwareLedIndicator(
                                    label = if (runtime.state == ServerRunState.RUNNING) "SERVER AKTIF" else "STANDBY",
                                    active = runtime.state == ServerRunState.RUNNING,
                                    activeColor = PhosphorGreen,
                                    pulseWhenActive = true
                                )
                                HardwareLedIndicator(
                                    label = if (config.autoRamGuardEnabled) "AUTO-RAM ${config.ramThresholdPercent}%" else "RAM MANUAL",
                                    active = config.autoRamGuardEnabled,
                                    activeColor = SignalOrange
                                )
                                HardwareLedIndicator(
                                    label = if (runtime.wifiConnected) "WI-FI LAN" else "LOOPBACK",
                                    active = runtime.wifiConnected,
                                    activeColor = TechnicalCyan
                                )
                            }
                        }

                        // Kartu Alamat Server (URL) yang Lega & Mudah Disalin di HP
                        Surface(
                            color = RecessedBay,
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(
                                1.dp,
                                if (runtime.state == ServerRunState.RUNNING) PhosphorGreen.copy(alpha = 0.55f) else CarbonBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ALAMAT AKSES BROWSER / PERANGKAT LAIN",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = "AKTIF ${formatUptime(uptimeSeconds)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (runtime.state == ServerRunState.RUNNING) PhosphorGreen else TextMuted
                                    )
                                }

                                Text(
                                    text = runtime.primaryUrl,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp
                                    ),
                                    color = if (runtime.state == ServerRunState.RUNNING) PhosphorGreen else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { onCopyUrl(runtime.primaryUrl) }
                                )

                                Text(
                                    text = if (runtime.wifiConnected) {
                                        "Buka link di atas dari HP, laptop, atau perangkat lain di Wi-Fi yang sama."
                                    } else {
                                        "Hubungkan ke Wi-Fi agar bisa diakses dari perangkat lain."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        // 3 Tombol Aksi Cepat 1-Ketukan (Boost RAM, Salin URL, Buka Web)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "AKSI CEPAT 1-KETUKAN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = TextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuickActionPillButton(
                                    title = "BOOST RAM",
                                    subtitle = "Kill Latar",
                                    icon = SwissHardwareIcons.Memory,
                                    accentColor = PhosphorGreen,
                                    containerColor = PhosphorGreenDim,
                                    onClick = onBoostRam,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("boost_ram_button")
                                )
                                QuickActionPillButton(
                                    title = "SALIN URL",
                                    subtitle = "Copy Link",
                                    icon = SwissHardwareIcons.ContentCopy,
                                    accentColor = TextPrimary,
                                    containerColor = CarbonElevated,
                                    onClick = { onCopyUrl(runtime.primaryUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_url_button")
                                )
                                QuickActionPillButton(
                                    title = "BUKA WEB",
                                    subtitle = "Dashboard",
                                    icon = SwissHardwareIcons.OpenInNew,
                                    enabled = runtime.state == ServerRunState.RUNNING,
                                    accentColor = SignalOrange,
                                    containerColor = CarbonElevated,
                                    onClick = { onOpenBrowser(runtime.primaryUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_dashboard_button")
                                )
                            }
                        }

                        if (!runtime.errorMessage.isNullOrBlank()) {
                            Surface(
                                color = CrimsonLedDim,
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(1.dp, CrimsonLed)
                            ) {
                                Text(
                                    text = "PERINGATAN // ${runtime.errorMessage}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Tombol Utama Nyalakan / Matikan Server + Restart
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isRunning = runtime.state == ServerRunState.RUNNING || runtime.state == ServerRunState.STARTING
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = if (isRunning) CrimsonLedDim else SignalOrange,
                                border = BorderStroke(1.dp, if (isRunning) CrimsonLed else SignalOrange),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clickable { if (isRunning) onStopServer() else onStartServer() }
                                    .testTag("toggle_server_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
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
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column {
                                            Text(
                                                text = if (isRunning) "MATIKAN SERVER" else "NYALAKAN SERVER SEKARANG",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.6.sp
                                                ),
                                                color = if (isRunning) TextPrimary else ObsidianBg
                                            )
                                            Text(
                                                text = if (isRunning) {
                                                    "Berjalan sebagai prioritas utama di latar belakang"
                                                } else {
                                                    "Siap membuka port ${config.port} & mengoptimalkan RAM"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp
                                                ),
                                                color = if (isRunning) CrimsonLed else ObsidianBg.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isRunning) "ON" else "OFF",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isRunning) CrimsonLed else ObsidianBg
                                    )
                                }
                            }

                            if (runtime.state == ServerRunState.RUNNING) {
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(1.dp, CarbonBorder),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clickable(onClick = onRestartServer)
                                        .testTag("restart_server_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Mulai ulang server",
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

        // SECTION 02: PRIORITAS RAM UTAMA & PEMBERSIH LATAR BELAKANG OTOMATIS
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "02",
                    title = "PRIORITAS RAM & AUTO-KILL LATAR BELAKANG",
                    specCode = if (config.aggressiveThirdPartyKill) "MODE AGRESIF MAKSIMAL" else "MODE STANDAR"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val ramPercent = metrics.usedRamPercent
                        val isOverThreshold = ramPercent >= config.ramThresholdPercent
                        val barColor = when {
                            ramPercent >= 85 -> CrimsonLed
                            isOverThreshold -> AmberLed
                            else -> PhosphorGreen
                        }

                        // Header Status Pemakaian RAM & Ambang Batas
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PEMAKAIAN RAM PERANGKAT",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${metrics.usedRamMb} MB / ${metrics.totalRamMb} MB ($ramPercent%)",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = TextPrimary
                                )
                                val freeRamMb = (metrics.totalRamMb - metrics.usedRamMb).coerceAtLeast(0L)
                                Text(
                                    text = "Sisa RAM Bebas: $freeRamMb MB • Memori Server: ${metrics.appHeapUsedMb} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }

                            Surface(
                                color = if (config.autoRamGuardEnabled) PhosphorGreenDim else RecessedBay,
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (config.autoRamGuardEnabled) PhosphorGreen else CarbonBorder
                                )
                            ) {
                                Text(
                                    text = if (config.autoRamGuardEnabled) "GUARD > ${config.ramThresholdPercent}%" else "MANUAL",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (config.autoRamGuardEnabled) PhosphorGreen else TextMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Progress Bar RAM Visual dengan Garis Batas
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .background(RecessedBay, RoundedCornerShape(2.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((ramPercent / 100f).coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .background(barColor, RoundedCornerShape(2.dp))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Batas Aman OS & Wi-Fi Terlindungi",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextMuted
                                )
                                Text(
                                    text = "Batas Auto-Kill: ${config.ramThresholdPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SignalOrange
                                )
                            }
                        }

                        // Ringkasan Hasil Pembersihan Terakhir (Jika Ada)
                        runtime.lastRamBoost?.let { report ->
                            Surface(
                                color = RecessedBay,
                                shape = RoundedCornerShape(3.dp),
                                border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "PEMBERSIHAN TERAKHIR (${report.triggerSource})",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = PhosphorGreen
                                        )
                                        Text(
                                            text = "${report.killedAppCount} aplikasi latar dihentikan • +${report.freedRamMb} MB dibebaskan",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = TextPrimary
                                        )
                                        if (report.killedSamples.isNotEmpty()) {
                                            Text(
                                                text = "Target: ${report.killedSamples.take(4).joinToString(", ")}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp
                                                ),
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${report.beforeRamPercent}% → ${report.afterRamPercent}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = PhosphorGreen
                                    )
                                }
                            }
                        }

                        // Tombol Penuh: Bersihkan Semua Proses Latar Sekarang
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = PhosphorGreenDim,
                            border = BorderStroke(1.dp, PhosphorGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onBoostRam)
                                .minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = SwissHardwareIcons.Memory,
                                    contentDescription = null,
                                    tint = PhosphorGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "BERSIHKAN & PRIORITASKAN RAM SEKARANG",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = PhosphorGreen
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        // Pengaturan Otomatis Pembersihan RAM
                        SwissDipSwitchRow(
                            swCode = "RAM-1",
                            title = "AUTO-KILL SAAT RAM MELEWATI BATAS",
                            subtitle = "Otomatis matikan proses latar belakang setiap kali RAM melewati ${config.ramThresholdPercent}%",
                            checked = config.autoRamGuardEnabled,
                            testTag = "config_autoram_switch",
                            onCheckedChange = onToggleAutoRamGuard
                        )

                        // Pilihan Ambang Batas RAM (65% - 85%)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "AMBANG BATAS PEMICU PEMBERSIHAN OTOMATIS:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(65, 70, 75, 80, 85).forEach { pct ->
                                    val selected = config.ramThresholdPercent == pct
                                    Surface(
                                        shape = RoundedCornerShape(2.dp),
                                        color = if (selected) SignalOrange else RecessedBay,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) SignalOrange else CarbonBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onUpdateRamThreshold(pct) }
                                            .minimumInteractiveComponentSize()
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (selected) ObsidianBg else TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        // Sakelar Mode Agresif Maksimal
                        SwissDipSwitchRow(
                            swCode = "RAM-2",
                            title = "MODE AGRESIF MAKSIMAL (PIHAK KETIGA)",
                            subtitle = "Tutup semua aplikasi pihak ketiga di latar belakang, hanya sisakan OS inti, Wi-Fi, & PocketServer",
                            checked = config.aggressiveThirdPartyKill,
                            testTag = "config_aggressive_ram_switch",
                            onCheckedChange = onToggleAggressiveKill
                        )

                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        // Status Prioritas Baterai Tanpa Pembatasan
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onRequestBatteryUnrestricted)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PRIORITAS SISTEM & ANTI-DOZE ANDROID",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (runtime.batteryOptimizationIgnored) {
                                        "PocketServer sudah dikecualikan dari penghemat baterai OS"
                                    } else {
                                        "Ketuk untuk mengizinkan PocketServer berjalan tanpa batas di latar belakang"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = if (runtime.batteryOptimizationIgnored) PhosphorGreenDim else CarbonElevated,
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (runtime.batteryOptimizationIgnored) PhosphorGreen else SignalOrange
                                )
                            ) {
                                Text(
                                    text = if (runtime.batteryOptimizationIgnored) " PRIORITAS PENUH " else " IZINKAN ",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (runtime.batteryOptimizationIgnored) PhosphorGreen else SignalOrange,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // SECTION 03: KESEHATAN PERANGKAT (CPU, RAM, BATERAI, TRAFIK HTTP)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "03",
                    title = "KESEHATAN PERANGKAT & TRAFIK",
                    specCode = "REAL-TIME // 2 DETIK"
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TactileDialTelemetryCell(
                            code = "CPU",
                            label = "BEBAN PROSESOR",
                            valueText = "${metrics.cpuUsagePercent}",
                            unitText = "%",
                            subtitle = "${Runtime.getRuntime().availableProcessors()} CORE AKTIF",
                            fraction = metrics.cpuUsagePercent / 100f,
                            accentColor = SignalOrange,
                            useRadialDial = true,
                            history = metrics.cpuHistory,
                            modifier = Modifier.weight(1f)
                        )
                        val ramFrac = if (metrics.totalRamMb > 0) metrics.usedRamMb.toFloat() / metrics.totalRamMb.toFloat() else 0f
                        val freeRamCellMb = (metrics.totalRamMb - metrics.usedRamMb).coerceAtLeast(0L)
                        TactileDialTelemetryCell(
                            code = "RAM",
                            label = "MEMORI TERPAKAI",
                            valueText = "${metrics.usedRamMb}",
                            unitText = "MB",
                            subtitle = "DARI ${metrics.totalRamMb} MB • BEBAS ${freeRamCellMb}M",
                            fraction = ramFrac,
                            accentColor = PhosphorGreen,
                            useRadialDial = true,
                            history = metrics.ramHistory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TactileDialTelemetryCell(
                            code = "DAYA",
                            label = "BATERAI & SUHU",
                            valueText = "${metrics.batteryPercent}",
                            unitText = "%",
                            subtitle = "${String.format("%.1f", metrics.batteryTempCelsius)}°C • ${metrics.chargingSource.uppercase()}",
                            fraction = metrics.batteryPercent / 100f,
                            accentColor = AmberLed,
                            useRadialDial = false,
                            history = listOf(metrics.batteryPercent),
                            modifier = Modifier.weight(1f)
                        )
                        val trafficFrac = ((runtime.activeConnections * 20) + (runtime.totalRequests % 100).toInt()).coerceIn(5, 100) / 100f
                        TactileDialTelemetryCell(
                            code = "HTTP",
                            label = "TOTAL REQUEST",
                            valueText = "${runtime.totalRequests}",
                            unitText = "REQ",
                            subtitle = "KONEKSI AKTIF: ${runtime.activeConnections}",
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

        // SECTION 04: PENGATURAN CEPAT SERVER
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "04",
                    title = "PENGATURAN CEPAT SERVER",
                    specCode = "KONFIGURASI"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwissConfigActionRow(
                            swCode = "PORT",
                            title = "PORT SERVER HTTP",
                            specValue = "PORT ${config.port}",
                            subtitle = "Port akses untuk website, API, & Web Dashboard",
                            testTag = "config_port_row",
                            onClick = { showPortDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissConfigActionRow(
                            swCode = "PIN",
                            title = "KUNCI PIN WEB DASHBOARD",
                            specValue = if (config.pinEnabled) "TERKUNCI" else "TERBUKA",
                            subtitle = if (config.pinEnabled) "Wajib memasukkan PIN saat membuka Web Dashboard" else "Bebas diakses oleh perangkat di Wi-Fi yang sama",
                            testTag = "config_pin_row",
                            onClick = { showPinDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissDipSwitchRow(
                            swCode = "WAKE",
                            title = "JAGA TETAP HIDUP SAAT LAYAR MATI",
                            subtitle = "Kunci CPU & Wi-Fi agar server tidak terputus di latar belakang",
                            checked = config.wakeLockEnabled,
                            testTag = "config_wakelock_switch",
                            onCheckedChange = onToggleWakeLock
                        )
                        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                        SwissDipSwitchRow(
                            swCode = "WIFI",
                            title = "NYALAKAN OTOMATIS SAAT WI-FI TERSAMBUNG",
                            subtitle = "Jalankan server secara otomatis ketika HP terhubung ke Wi-Fi",
                            checked = config.autoStartOnWifi,
                            testTag = "config_autowifi_switch",
                            onCheckedChange = onToggleAutoWifi
                        )
                    }
                }
            }
        }

        // SECTION 05: LAYANAN & ENGINE AKTIF
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "05",
                    title = "LAYANAN & ENGINE RUNTIME AKTIF",
                    specCode = "HTTP • NODE • PHP • SQL"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .drawSwissRegistrationBorder(CarbonBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (runtime.listeningPorts.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Server sedang berhenti. Ketuk NYALAKAN SERVER untuk mengaktifkan layanan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                HardwareLedIndicator(label = "OFF", active = false)
                            }
                        } else {
                            runtime.listeningPorts.forEachIndexed { idx, p ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = CarbonBorder.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.serviceName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "${p.protocol} • Bind ${p.bindAddress}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = if (p.port > 0) "PORT ${p.port}" else "INTERNAL",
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

        // SECTION 06: LOG AKTIVITAS TERBARU
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwissSectionHeader(
                    index = "06",
                    title = "LOG AKTIVITAS TERBARU",
                    specCode = "5 BARIS TERAKHIR"
                )

                Surface(
                    color = RecessedBay,
                    shape = RoundedCornerShape(2.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val tail = recentLogs.takeLast(5)
                        if (tail.isEmpty()) {
                            Text(
                                text = "Belum ada log aktivitas terekam.",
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
private fun QuickActionPillButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = TextPrimary,
    containerColor: Color = CarbonElevated
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = if (enabled) containerColor else ObsidianBg,
        border = BorderStroke(
            1.dp,
            if (enabled) accentColor.copy(alpha = 0.65f) else CarbonBorder.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (enabled) accentColor else TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                ),
                color = if (enabled) accentColor else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp
                ),
                color = if (enabled) TextSecondary else TextMuted.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = RecessedBay,
            shape = RoundedCornerShape(2.dp),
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
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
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
                text = specValue,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = SignalOrange,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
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
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = RecessedBay,
            shape = RoundedCornerShape(2.dp),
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
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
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
