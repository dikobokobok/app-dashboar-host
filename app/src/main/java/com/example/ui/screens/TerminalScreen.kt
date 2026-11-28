package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import com.example.ui.components.SwissHardwareIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LogCategory
import com.example.data.LogEntry
import com.example.ui.components.HardwareLedIndicator
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.drawSwissRegistrationBorder
import com.example.ui.theme.AmberLed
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

@Composable
fun TerminalScreen(
    logs: List<LogEntry>,
    currentCwd: String,
    commandHistory: List<String>,
    activeFilter: LogCategory?,
    onSelectFilter: (LogCategory?) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputState by remember { mutableStateOf(TextFieldValue("")) }
    var historyCursor by remember(commandHistory.size) { mutableIntStateOf(commandHistory.size) }
    val listState = rememberLazyListState()

    val filteredLogs = remember(logs, activeFilter) {
        if (activeFilter == null) logs else logs.filter { it.category == activeFilter }
    }

    LaunchedEffect(filteredLogs.size) {
        if (filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(filteredLogs.lastIndex)
        }
    }

    val knownCommands = remember {
        listOf(
            "help", "pkg update", "pkg upgrade", "pkg list-all", "pkg list-installed",
            "pkg install htop", "pkg install git", "pkg install python", "pkg search ",
            "apt update", "apt list", "dpkg -l", "npm list", "npm install lodash-lite",
            "boost", "htop", "neofetch", "status", "ip", "ports", "pwd", "ls", "ls -l",
            "tree", "curl -I http://127.0.0.1:8080", "df -h", "cd ~", "cd /sdcard",
            "cat index.html", "node api/hello.js", "php info.php", "sql SHOW TABLES",
            "db list", "free -m", "ps", "restart", "clear"
        )
    }

    fun submitCommand(cmd: String = inputState.text) {
        val clean = cmd.trim()
        if (clean.isNotEmpty()) {
            onExecuteCommand(clean)
            inputState = TextFieldValue("")
            historyCursor = commandHistory.size + 1
        }
    }

    fun insertToken(token: String) {
        val cur = inputState.text
        val next = cur + token
        inputState = TextFieldValue(next, TextRange(next.length))
    }

    fun autoCompleteCommand() {
        val prefix = inputState.text.trim()
        if (prefix.isEmpty()) {
            insertToken("help")
            return
        }
        val match = knownCommands.firstOrNull { it.startsWith(prefix, ignoreCase = true) && it != prefix }
        if (match != null) {
            inputState = TextFieldValue(match, TextRange(match.length))
        }
    }

    fun browseHistory(delta: Int) {
        if (commandHistory.isEmpty()) return
        val nextIndex = (historyCursor + delta).coerceIn(0, commandHistory.size)
        historyCursor = nextIndex
        val text = if (nextIndex < commandHistory.size) commandHistory[nextIndex] else ""
        inputState = TextFieldValue(text, TextRange(text.length))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SwissSectionHeader(
            index = "02",
            title = "TTY1 // LINUX & TERMUX SHELL CONSOLE",
            specCode = "PTS/0 // AARCH64"
        )

        // Recessed Hardware CRT/OLED Console Bay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(RecessedBay)
                .drawSwissRegistrationBorder(CarbonBorder)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Console Hardware Top Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        HardwareLedIndicator(label = "TTY", active = true, activeColor = PhosphorGreen)
                        Text(
                            text = "u0_a241@pocketserver:$currentCwd",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(
                            null to "ALL",
                            LogCategory.CMD to "SH",
                            LogCategory.HTTP to "HTTP",
                            LogCategory.JS to "JS",
                            LogCategory.SQL to "SQL",
                            LogCategory.ERROR to "ERR"
                        ).forEach { (cat, label) ->
                            val selected = activeFilter == cat
                            Surface(
                                shape = RoundedCornerShape(1.dp),
                                color = if (selected) SignalOrange else RecessedBay,
                                border = BorderStroke(1.dp, if (selected) SignalOrange else CarbonBorder),
                                modifier = Modifier.clickable {
                                    onSelectFilter(if (activeFilter == cat && cat != null) null else cat)
                                }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) ObsidianBg else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("clear_terminal_button")
                        ) {
                            Icon(
                                SwissHardwareIcons.DeleteSweep,
                                contentDescription = "Bersihkan terminal",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                // Monospace Shell Buffer
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { entry ->
                            TerminalLogLine(entry = entry)
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = CarbonBorder)

                // Active Prompt Input Line
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0D10))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = PhosphorGreen, fontWeight = FontWeight.Bold)) {
                                append("u0_a241@pocketserver")
                            }
                            withStyle(SpanStyle(color = TextSecondary)) {
                                append(":")
                            }
                            withStyle(SpanStyle(color = TechnicalCyan, fontWeight = FontWeight.Bold)) {
                                append(currentCwd)
                            }
                            withStyle(SpanStyle(color = SignalOrange, fontWeight = FontWeight.Bold)) {
                                append("$ ")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (inputState.text.isEmpty()) {
                            Text(
                                text = "pkg install <paket> | apt | boost | htop | node...",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                ),
                                color = TextMuted.copy(alpha = 0.65f),
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = inputState,
                            onValueChange = { inputState = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = TextPrimary
                            ),
                            cursorBrush = SolidColor(SignalOrange),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitCommand() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("terminal_command_input")
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        shape = RoundedCornerShape(1.dp),
                        color = SignalOrange,
                        modifier = Modifier
                            .clickable { submitCommand() }
                            .minimumInteractiveComponentSize()
                            .testTag("terminal_send_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = SwissHardwareIcons.KeyboardReturn,
                                contentDescription = "Eksekusi perintah",
                                tint = ObsidianBg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "EXEC",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ObsidianBg
                            )
                        }
                    }
                }
            }
        }

        // Tactile Mechanical Keycap Bar (Termux Extra Keys + Preset Macros)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .drawSwissRegistrationBorder(CarbonBorder)
                .padding(6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TermuxKeycap("ESC", accent = true) { inputState = TextFieldValue("") }
                    TermuxKeycap("TAB", accent = true) { autoCompleteCommand() }
                    TermuxKeycap("CTRL+C", accent = true) {
                        inputState = TextFieldValue("")
                        onExecuteCommand("echo ^C")
                    }
                    TermuxKeycap("CTRL+L", accent = true) { onClearLogs() }
                    TermuxKeycap("▲") { browseHistory(-1) }
                    TermuxKeycap("▼") { browseHistory(1) }
                    TermuxKeycap("/") { insertToken("/") }
                    TermuxKeycap("~") { insertToken("~") }
                    TermuxKeycap("-") { insertToken("-") }
                    TermuxKeycap("|") { insertToken(" | ") }
                    TermuxKeycap(">") { insertToken(" > ") }
                    TermuxKeycap("$") { insertToken("$") }
                    TermuxKeycap("*") { insertToken("*") }
                    TermuxKeycap(";") { insertToken(";") }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "pkg update",
                        "pkg list-all",
                        "pkg install htop",
                        "boost",
                        "htop",
                        "neofetch",
                        "ls -l",
                        "tree",
                        "node api/hello.js",
                        "php info.php",
                        "sql SHOW TABLES",
                        "npm list",
                        "free -m",
                        "help"
                    ).forEach { cmd ->
                        MacroCommandKeycap(cmd = cmd, onClick = { submitCommand(cmd) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalLogLine(entry: LogEntry) {
    val raw = entry.message
    if (entry.category == LogCategory.CMD && raw.startsWith("__PROMPT__:")) {
        val afterPrefix = raw.removePrefix("__PROMPT__:")
        val cwdPart = afterPrefix.substringBefore("__CMD__:", "~")
        val cmdPart = afterPrefix.substringAfter("__CMD__:", "")
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = PhosphorGreen, fontWeight = FontWeight.Bold)) {
                    append("u0_a241@pocketserver")
                }
                withStyle(SpanStyle(color = TextSecondary)) {
                    append(":")
                }
                withStyle(SpanStyle(color = TechnicalCyan, fontWeight = FontWeight.Bold)) {
                    append(cwdPart)
                }
                withStyle(SpanStyle(color = SignalOrange, fontWeight = FontWeight.Bold)) {
                    append("$ ")
                }
                withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)) {
                    append(cmdPart)
                }
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp
            ),
            modifier = Modifier.padding(top = 4.dp)
        )
        return
    }

    if (entry.category == LogCategory.CMD && raw.startsWith("$ ")) {
        val cmdPart = raw.removePrefix("$ ")
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = PhosphorGreen, fontWeight = FontWeight.Bold)) {
                    append("u0_a241@pocketserver")
                }
                withStyle(SpanStyle(color = TextSecondary)) {
                    append(":~$ ")
                }
                withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)) {
                    append(cmdPart)
                }
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp
            ),
            modifier = Modifier.padding(top = 4.dp)
        )
        return
    }

    when (entry.category) {
        LogCategory.CMD -> {
            Text(
                text = raw,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.8.sp,
                    lineHeight = 16.5.sp
                ),
                color = TextPrimary
            )
        }

        LogCategory.JS, LogCategory.PHP, LogCategory.SQL -> {
            val tagColor = when (entry.category) {
                LogCategory.JS -> TechnicalCyan
                LogCategory.PHP -> SignalOrange
                else -> AmberLed
            }
            Text(
                text = raw,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.8.sp,
                    lineHeight = 16.5.sp
                ),
                color = tagColor
            )
        }

        LogCategory.ERROR -> {
            Text(
                text = raw,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.8.sp,
                    lineHeight = 16.5.sp
                ),
                color = CrimsonLed
            )
        }

        LogCategory.HTTP -> {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextMuted)) {
                        append("${entry.timestamp} ")
                    }
                    withStyle(SpanStyle(color = SignalOrange, fontWeight = FontWeight.Bold)) {
                        append("HTTPD // ")
                    }
                    withStyle(SpanStyle(color = TextSecondary)) {
                        append(raw)
                    }
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.2.sp,
                    lineHeight = 16.sp
                )
            )
        }

        LogCategory.INFO -> {
            Text(
                text = raw,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                ),
                color = PhosphorGreen
            )
        }
    }
}

@Composable
private fun TermuxKeycap(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(1.dp),
        color = if (accent) CarbonElevated else RecessedBay,
        border = BorderStroke(1.dp, if (accent) SignalOrange.copy(alpha = 0.7f) else CarbonBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp
            ),
            color = if (accent) SignalOrange else TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MacroCommandKeycap(
    cmd: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(1.dp),
        color = RecessedBay,
        border = BorderStroke(1.dp, CarbonBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = PhosphorGreen
            )
            Text(
                text = cmd,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp
                ),
                color = TextPrimary
            )
        }
    }
}
