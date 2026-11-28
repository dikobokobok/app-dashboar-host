package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.DatabaseUiState
import com.example.ui.components.HardwareLedIndicator
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.drawSwissRegistrationBorder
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
fun DatabaseScreen(
    state: DatabaseUiState,
    onSelectDatabase: (String) -> Unit,
    onCreateDatabase: (String) -> Unit,
    onRefreshMeta: () -> Unit,
    onSqlChange: (String) -> Unit,
    onExecuteSql: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDbDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SwissSectionHeader(
            index = "04",
            title = "SQL STUDIO // SQLITE & MYSQL ENGINE",
            specCode = "DB // ${state.activeDatabase.uppercase()}"
        )

        // Indexed Database Archive Tabs
        Surface(
            shape = RoundedCornerShape(1.dp),
            color = CarbonSurface,
            border = BorderStroke(1.dp, CarbonBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "SCHEMA:",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextMuted
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.databases.forEach { dbName ->
                        val active = dbName == state.activeDatabase
                        Surface(
                            shape = RoundedCornerShape(1.dp),
                            color = if (active) SignalOrange else RecessedBay,
                            border = BorderStroke(1.dp, if (active) SignalOrange else CarbonBorder),
                            modifier = Modifier.clickable { onSelectDatabase(dbName) }
                        ) {
                            Text(
                                text = dbName,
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
                IconButton(
                    onClick = { showCreateDbDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("create_db_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Buat database baru", tint = PhosphorGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onRefreshMeta,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Muat ulang tabel", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Table Index Strip + SQL Macros
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.tables.forEach { table ->
                Surface(
                    shape = RoundedCornerShape(1.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.5f)),
                    modifier = Modifier.clickable {
                        onExecuteSql("SELECT * FROM \"${table.name}\" LIMIT 100;")
                    }
                ) {
                    Text(
                        text = "TBL:${table.name} [${table.rowCount}]",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = PhosphorGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            listOf(
                "SHOW TABLES;" to "SHOW TABLES",
                "SHOW DATABASES;" to "SHOW DBS",
                "DESCRIBE projects;" to "DESC PROJECTS",
                "CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, body TEXT);" to "+DDL TABLE"
            ).forEach { (query, label) ->
                Surface(
                    shape = RoundedCornerShape(1.dp),
                    color = RecessedBay,
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier.clickable {
                        onSqlChange(query)
                        if (!label.startsWith("+")) onExecuteSql(query)
                    }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TechnicalCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // SQL Query Buffer
        OutlinedTextField(
            value = state.sqlQuery,
            onValueChange = onSqlChange,
            label = {
                Text(
                    "SQL BUFFER // ${state.activeDatabase.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
            },
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                color = TextPrimary
            ),
            minLines = 3,
            maxLines = 5,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SignalOrange,
                unfocusedBorderColor = CarbonBorder,
                focusedContainerColor = RecessedBay,
                unfocusedContainerColor = RecessedBay
            ),
            shape = RoundedCornerShape(1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sql_query_input")
        )

        // Execution Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusText = when {
                state.isExecuting -> "EXECUTING QUERY..."
                state.queryResult?.error != null -> "ERR // ${state.queryResult.error}"
                state.queryResult != null -> "OK // ${state.queryResult.message} (${state.queryResult.executionTimeMs}ms)"
                else -> "READY // SUPPORTS SQLITE3 & MYSQL ALIASES"
            }
            HardwareLedIndicator(
                label = statusText,
                active = state.queryResult?.error == null,
                activeColor = if (state.queryResult?.error != null) CrimsonLed else PhosphorGreen,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(1.dp),
                color = if (!state.isExecuting && state.sqlQuery.isNotBlank()) SignalOrange else CarbonElevated,
                modifier = Modifier
                    .clickable(enabled = !state.isExecuting && state.sqlQuery.isNotBlank()) {
                        onExecuteSql(null)
                    }
                    .minimumInteractiveComponentSize()
                    .testTag("execute_sql_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "RUN QUERY [F5]",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = ObsidianBg
                    )
                }
            }
        }

        // Exposed Hairline SQL Data Grid
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CarbonSurface)
                .drawSwissRegistrationBorder(CarbonBorder)
        ) {
            val res = state.queryResult
            if (res == null || res.columns.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (res?.success == true) "QUERY OK // ${res.message.uppercase()}" else "-- SELECT TABLE OR EXECUTE SQL TO INSPECT RECORDS --",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextMuted
                    )
                }
            } else {
                val hScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(hScroll)
                ) {
                    Row(
                        modifier = Modifier
                            .background(RecessedBay)
                            .padding(vertical = 9.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = "#",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.width(36.dp).padding(horizontal = 4.dp)
                        )
                        res.columns.forEach { col ->
                            Text(
                                text = col.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SignalOrange,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .width(140.dp)
                                    .padding(horizontal = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(res.rows) { rowIdx, row ->
                            Row(
                                modifier = Modifier
                                    .background(if (rowIdx % 2 == 0) CarbonSurface else RecessedBay.copy(alpha = 0.45f))
                                    .padding(vertical = 8.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "${rowIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    modifier = Modifier.width(36.dp).padding(horizontal = 4.dp)
                                )
                                row.forEach { cell ->
                                    Text(
                                        text = cell,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (cell == "NULL") TextMuted else TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .width(140.dp)
                                            .padding(horizontal = 6.dp)
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = CarbonBorder.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }

    if (showCreateDbDialog) {
        var dbName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDbDialog = false },
            containerColor = CarbonSurface,
            shape = RoundedCornerShape(2.dp),
            title = {
                Text("CREATE NEW SQLITE DATABASE", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
            },
            text = {
                OutlinedTextField(
                    value = dbName,
                    onValueChange = { dbName = it },
                    label = { Text("DATABASE FILENAME (e.g. store.db)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (dbName.isNotBlank()) {
                            onCreateDatabase(dbName)
                            showCreateDbDialog = false
                        }
                    },
                    enabled = dbName.isNotBlank(),
                    shape = RoundedCornerShape(2.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
                ) {
                    Text("CREATE", color = ObsidianBg, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDbDialog = false }) {
                    Text("CANCEL", fontFamily = JetBrainsMonoFontFamily, color = TextSecondary)
                }
            }
        )
    }
}
