package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.components.SwissHardwareIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.FileNode
import com.example.data.StorageRootMode
import com.example.ui.FileBrowserUiState
import com.example.ui.components.HardwareLedIndicator
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.drawSwissRegistrationBorder
import com.example.ui.theme.AmberLed
import com.example.ui.theme.AmberLedDim
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonLed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PhosphorGreen
import com.example.ui.theme.RecessedBay
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TechnicalCyan
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FileManagerScreen(
    state: FileBrowserUiState,
    isExpandedLayout: Boolean,
    serverRunning: Boolean,
    serverPrimaryUrl: String,
    onSwitchRoot: (StorageRootMode) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onNavigatePath: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenFile: (FileNode) -> Unit,
    onCloseFile: () -> Unit,
    onEditorContentChange: (String) -> Unit,
    onSaveFile: () -> Unit,
    onRunScript: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameNode: (FileNode, String) -> Unit,
    onDeleteNode: (FileNode) -> Unit,
    onImportFileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingNode by remember { mutableStateOf<FileNode?>(null) }

    if (!isExpandedLayout && state.openedFile != null) {
        BackHandler { onCloseFile() }
    } else if (state.currentPath.isNotBlank() && state.currentPath != "/") {
        BackHandler { onNavigateUp() }
    }

    val filteredItems = remember(state.items, state.searchQuery) {
        if (state.searchQuery.isBlank()) state.items
        else state.items.filter { it.name.contains(state.searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SwissSectionHeader(
            index = "03",
            title = "STORAGE // DATASHEET & CODE BAY",
            specCode = "MOUNT // ${state.rootMode.id.uppercase()}"
        )

        // Hardware 2-Position Rotary/Toggle Mount Selector ([A] WORKSPACE vs [B] DEVICE STORAGE)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(CarbonSurface)
                .drawSwissRegistrationBorder(CarbonBorder)
        ) {
            StorageRootMode.entries.forEachIndexed { index, mode ->
                if (index > 0) VerticalDivider(thickness = 1.dp, color = CarbonBorder)
                val selected = state.rootMode == mode
                val codePrefix = if (index == 0) "MNT.A" else "MNT.B"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selected) CarbonElevated else CarbonSurface)
                        .clickable { onSwitchRoot(mode) }
                        .testTag("root_switch_${mode.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HardwareLedIndicator(
                            label = "$codePrefix // ${mode.label}",
                            active = selected,
                            activeColor = if (index == 0) SignalOrange else PhosphorGreen
                        )
                    }
                }
            }
        }

        if (state.rootMode == StorageRootMode.DEVICE && !state.hasAllFilesAccess) {
            Surface(
                shape = RoundedCornerShape(1.dp),
                color = AmberLedDim,
                border = BorderStroke(1.dp, AmberLed)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "AUTH REQUIRED // MANAGE_EXTERNAL_STORAGE",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AmberLed
                    )
                    Text(
                        "Aktifkan izin Akses Semua File agar Manajer File dan server web dapat membaca serta menyunting seluruh direktori penyimpanan HP Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Button(
                        onClick = onRequestAllFilesAccess,
                        shape = RoundedCornerShape(1.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberLed, contentColor = ObsidianBg),
                        modifier = Modifier.testTag("grant_all_files_button")
                    ) {
                        Icon(SwissHardwareIcons.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "GRANT ALL FILES ACCESS",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (isExpandedLayout) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FileBrowserPane(
                    state = state,
                    filteredItems = filteredItems,
                    onNavigatePath = onNavigatePath,
                    onNavigateUp = onNavigateUp,
                    onRefresh = onRefresh,
                    onSearchChange = onSearchChange,
                    onOpenFile = onOpenFile,
                    onCreateFileClick = { showNewFileDialog = true },
                    onCreateFolderClick = { showNewFolderDialog = true },
                    onImportFileClick = onImportFileClick,
                    onRenameRequest = { renamingNode = it },
                    onDeleteNode = onDeleteNode,
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                )
                FileEditorPane(
                    state = state,
                    serverRunning = serverRunning,
                    serverPrimaryUrl = serverPrimaryUrl,
                    showBackButton = false,
                    onCloseFile = onCloseFile,
                    onEditorContentChange = onEditorContentChange,
                    onSaveFile = onSaveFile,
                    onRunScript = onRunScript,
                    onOpenUrlInBrowser = onOpenUrlInBrowser,
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                )
            }
        } else {
            if (state.openedFile != null) {
                FileEditorPane(
                    state = state,
                    serverRunning = serverRunning,
                    serverPrimaryUrl = serverPrimaryUrl,
                    showBackButton = true,
                    onCloseFile = onCloseFile,
                    onEditorContentChange = onEditorContentChange,
                    onSaveFile = onSaveFile,
                    onRunScript = onRunScript,
                    onOpenUrlInBrowser = onOpenUrlInBrowser,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                FileBrowserPane(
                    state = state,
                    filteredItems = filteredItems,
                    onNavigatePath = onNavigatePath,
                    onNavigateUp = onNavigateUp,
                    onRefresh = onRefresh,
                    onSearchChange = onSearchChange,
                    onOpenFile = onOpenFile,
                    onCreateFileClick = { showNewFileDialog = true },
                    onCreateFolderClick = { showNewFolderDialog = true },
                    onImportFileClick = onImportFileClick,
                    onRenameRequest = { renamingNode = it },
                    onDeleteNode = onDeleteNode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    if (showNewFileDialog) {
        SimpleNameInputDialog(
            title = "NEW FILE // CREATE",
            label = "PATH / FILENAME (e.g. api/users.js)",
            initial = "",
            onDismiss = { showNewFileDialog = false },
            onConfirm = {
                showNewFileDialog = false
                onCreateFile(it)
            }
        )
    }

    if (showNewFolderDialog) {
        SimpleNameInputDialog(
            title = "NEW DIRECTORY // MKDIR",
            label = "DIRECTORY NAME",
            initial = "",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = {
                showNewFolderDialog = false
                onCreateFolder(it)
            }
        )
    }

    renamingNode?.let { node ->
        SimpleNameInputDialog(
            title = "RENAME // ${node.name}",
            label = "NEW NAME",
            initial = node.name,
            onDismiss = { renamingNode = null },
            onConfirm = { newName ->
                renamingNode = null
                onRenameNode(node, newName)
            }
        )
    }
}

@Composable
private fun FileBrowserPane(
    state: FileBrowserUiState,
    filteredItems: List<FileNode>,
    onNavigatePath: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenFile: (FileNode) -> Unit,
    onCreateFileClick: () -> Unit,
    onCreateFolderClick: () -> Unit,
    onImportFileClick: () -> Unit,
    onRenameRequest: (FileNode) -> Unit,
    onDeleteNode: (FileNode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (state.rootMode == StorageRootMode.DEVICE && state.hasAllFilesAccess) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "/SDCARD" to "/storage/emulated/0",
                    "/DOWNLOAD" to "/storage/emulated/0/Download",
                    "/DOCUMENTS" to "/storage/emulated/0/Documents",
                    "/ROOT" to "/"
                ).forEach { (label, path) ->
                    val active = state.currentPath == path
                    Surface(
                        shape = RoundedCornerShape(1.dp),
                        color = if (active) SignalOrange else CarbonSurface,
                        border = BorderStroke(1.dp, if (active) SignalOrange else CarbonBorder),
                        modifier = Modifier.clickable { onNavigatePath(path) }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (active) ObsidianBg else TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Technical Path & Command Strip
        Surface(
            shape = RoundedCornerShape(1.dp),
            color = RecessedBay,
            border = BorderStroke(1.dp, CarbonBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateUp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("file_up_button")
                ) {
                    Icon(SwissHardwareIcons.ArrowUpward, contentDescription = "Naik folder", tint = SignalOrange, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "DIR: " + state.currentPath.ifBlank { "/" },
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCreateFileClick, modifier = Modifier.minimumInteractiveComponentSize().testTag("new_file_button")) {
                    Icon(Icons.Default.Add, contentDescription = "File baru", tint = PhosphorGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onCreateFolderClick, modifier = Modifier.minimumInteractiveComponentSize().testTag("new_folder_button")) {
                    Icon(SwissHardwareIcons.CreateNewFolder, contentDescription = "Folder baru", tint = TechnicalCyan, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onImportFileClick, modifier = Modifier.minimumInteractiveComponentSize().testTag("import_file_button")) {
                    Icon(SwissHardwareIcons.UploadFile, contentDescription = "Impor file", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRefresh, modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_files_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Muat ulang", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    "FILTER FILENAME...",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextMuted
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, color = TextPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SignalOrange,
                unfocusedBorderColor = CarbonBorder,
                focusedContainerColor = CarbonSurface,
                unfocusedContainerColor = CarbonSurface
            ),
            shape = RoundedCornerShape(1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("file_search_input")
        )

        if (!state.errorMessage.isNullOrBlank()) {
            Text(
                text = "ERR // ${state.errorMessage}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = CrimsonLed
            )
        }

        // Swiss Datasheet File Table
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CarbonSurface)
                .drawSwissRegistrationBorder(CarbonBorder)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Table Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedBay)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TYPE", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.width(50.dp))
                    Text("NAME", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1f))
                    Text("SIZE", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.width(68.dp))
                    Spacer(modifier = Modifier.width(36.dp))
                }
                HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                if (filteredItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "-- 0 ENTRIES IN DIRECTORY --",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextMuted
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filteredItems, key = { _, it -> it.absolutePath }) { idx, node ->
                            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = CarbonBorder.copy(alpha = 0.5f))
                            FileNodeDatasheetRow(
                                node = node,
                                onClick = { onOpenFile(node) },
                                onRename = { onRenameRequest(node) },
                                onDelete = { onDeleteNode(node) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileNodeDatasheetRow(
    node: FileNode,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(node.lastModifiedMillis) {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(node.lastModifiedMillis))
    }

    val typeTag = when {
        node.isDirectory -> "DIR"
        node.extension.isNotBlank() -> node.extension.uppercase().take(4)
        else -> "FILE"
    }
    val typeColor = when {
        node.isDirectory -> SignalOrange
        node.extension == "js" -> TechnicalCyan
        node.extension == "php" -> AmberLed
        node.extension == "html" -> PhosphorGreen
        else -> TextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = RecessedBay,
            shape = RoundedCornerShape(1.dp),
            border = BorderStroke(1.dp, typeColor.copy(alpha = 0.5f)),
            modifier = Modifier.width(44.dp)
        ) {
            Text(
                text = typeTag,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp
                ),
                color = typeColor,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (node.isDirectory) "${node.name}/" else node.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (node.isDirectory) FontWeight.Bold else FontWeight.Normal
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = TextMuted
            )
        }
        val sizeLabel = if (node.isDirectory) "${node.sizeBytes} ITM" else formatFileSize(node.sizeBytes)
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = TextSecondary,
            modifier = Modifier.width(68.dp)
        )
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opsi file ${node.name}", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("RENAME", fontFamily = JetBrainsMonoFontFamily) },
                    leadingIcon = { Icon(SwissHardwareIcons.DriveFileRenameOutline, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("DELETE", color = CrimsonLed, fontFamily = JetBrainsMonoFontFamily) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CrimsonLed) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun FileEditorPane(
    state: FileBrowserUiState,
    serverRunning: Boolean,
    serverPrimaryUrl: String,
    showBackButton: Boolean,
    onCloseFile: () -> Unit,
    onEditorContentChange: (String) -> Unit,
    onSaveFile: () -> Unit,
    onRunScript: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val file = state.openedFile
    Box(
        modifier = modifier
            .background(CarbonSurface)
            .drawSwissRegistrationBorder(CarbonBorder)
    ) {
        if (file == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "-- SELECT FILE FROM DATASHEET TO OPEN CODE BAY --",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextMuted
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showBackButton) {
                        IconButton(onClick = onCloseFile, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke daftar file", tint = SignalOrange)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name + if (state.isDirty) " [MODIFIED]" else "",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (state.isDirty) SignalOrange else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = file.relativePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (file.extension in listOf("js", "mjs", "php", "sql")) {
                        Surface(
                            shape = RoundedCornerShape(1.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, PhosphorGreen),
                            modifier = Modifier
                                .clickable(onClick = onRunScript)
                                .minimumInteractiveComponentSize()
                                .testTag("run_script_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("RUN", style = MaterialTheme.typography.labelSmall, color = PhosphorGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (state.rootMode == StorageRootMode.WORKSPACE && file.extension == "html" && serverRunning) {
                        Surface(
                            shape = RoundedCornerShape(1.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TechnicalCyan),
                            modifier = Modifier
                                .clickable { onOpenUrlInBrowser("$serverPrimaryUrl/site/${file.relativePath}") }
                                .minimumInteractiveComponentSize()
                        ) {
                            Text(
                                "PREVIEW",
                                style = MaterialTheme.typography.labelSmall,
                                color = TechnicalCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(1.dp),
                        color = SignalOrange,
                        modifier = Modifier
                            .clickable(onClick = onSaveFile)
                            .minimumInteractiveComponentSize()
                            .testTag("save_file_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(SwissHardwareIcons.Save, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SAVE", style = MaterialTheme.typography.labelSmall, color = ObsidianBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = state.editorContent,
                    onValueChange = onEditorContentChange,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextPrimary,
                        lineHeight = 18.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalOrange,
                        unfocusedBorderColor = CarbonBorder,
                        focusedContainerColor = RecessedBay,
                        unfocusedContainerColor = RecessedBay
                    ),
                    shape = RoundedCornerShape(1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("code_editor_field")
                )

                if (!state.runOutput.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(1.dp),
                        color = RecessedBay,
                        border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text("STDOUT // EXECUTION RESULT", style = MaterialTheme.typography.labelSmall, color = PhosphorGreen)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.runOutput,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleNameInputDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(2.dp),
        title = {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
        },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (value.isNotBlank()) onConfirm(value) },
                enabled = value.isNotBlank(),
                shape = RoundedCornerShape(2.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
            ) {
                Text("CONFIRM", color = ObsidianBg, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = JetBrainsMonoFontFamily, color = TextSecondary)
            }
        }
    )
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024f * 1024f))
    }
}
