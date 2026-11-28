package com.example.data

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class TerminalEngine(
    private val storageManager: DeviceStorageManager,
    private val sqlEngine: SqlEngine,
    private val scriptEngine: ScriptRuntimeEngine,
    private val telemetryProvider: SystemTelemetryProvider
) {
    @Volatile
    var currentDir: File = storageManager.workspaceRoot
        private set

    fun getDisplayPath(): String {
        val wsPath = storageManager.workspaceRoot.canonicalPath
        val sdPath = runCatching { storageManager.deviceStorageRoot.canonicalPath }.getOrDefault("/sdcard")
        val cur = runCatching { currentDir.canonicalPath }.getOrDefault(wsPath)
        return when {
            cur == wsPath -> "~"
            cur.startsWith("$wsPath/") -> "~/" + cur.removePrefix("$wsPath/")
            cur == sdPath -> "/sdcard"
            cur.startsWith("$sdPath/") -> "/sdcard/" + cur.removePrefix("$sdPath/")
            else -> cur
        }
    }

    data class TerminalCommandOutput(
        val output: String,
        val category: LogCategory = LogCategory.CMD,
        val clearScreen: Boolean = false,
        val requestRestart: Boolean = false
    )

    suspend fun execute(
        rawCommand: String,
        runtimeSnapshot: ServerRuntimeSnapshot
    ): TerminalCommandOutput = withContext(Dispatchers.IO) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return@withContext TerminalCommandOutput("")
        }

        val parts = parseArgs(trimmed)
        val cmd = parts.firstOrNull()?.lowercase() ?: return@withContext TerminalCommandOutput("")
        val args = parts.drop(1)

        when (cmd) {
            "clear", "cls" -> TerminalCommandOutput("", clearScreen = true)

            "help", "?" -> TerminalCommandOutput(
                """
                GNU/PocketServer bash-lite, release 1.0 (aarch64-linux-android)
                Perintah internal yang tersedia:

                  help                  Tampilkan panduan perintah ini
                  neofetch              Ringkasan sistem Android, CPU, RAM, & runtime server
                  status                Status daemon HTTP, uptime, & statistik request
                  ip / ifconfig         Alamat IPv4 Wi-Fi LAN & port listening
                  ports / netstat       Daftar socket/port & engine layanan aktif
                  pwd                   Tampilkan direktori kerja saat ini
                  ls [-l] [path]        Daftar isi direktori (~ = workspace, /sdcard = HP)
                  cd <path>             Pindah direktori (~, .., /sdcard, /storage/emulated/0)
                  cat <file>            Tampilkan isi file teks ke stdout
                  touch <file>          Buat file kosong atau perbarui timestamp
                  mkdir <dir>           Buat direktori baru
                  rm <path>             Hapus file atau direktori secara rekursif
                  node <file.js>        Jalankan skrip JavaScript (Rhino Node-compatible)
                  js <ekspresi>         Evaluasi kode JavaScript interaktif (REPL)
                  php <file.php>        Evaluasi skrip PHP-Lite lokal
                  sql <query>           Eksekusi kueri SQL / MySQL pada database aktif
                  db list | use <nama>  Daftar atau ganti file database SQLite aktif
                  free / mem            Info penggunaan RAM perangkat, JVM Heap, & baterai
                  ps                    Daftar proses daemon & engine PocketServer
                  whoami / uname        Identitas user shell & kernel Linux perangkat
                  restart               Mulai ulang daemon HTTP server
                  clear                 Bersihkan layar terminal
                """.trimIndent()
            )

            "neofetch", "screenfetch" -> {
                val m = telemetryProvider.readMetrics()
                val ips = telemetryProvider.getLanIpv4Addresses()
                val ipStr = ips.firstOrNull() ?: "127.0.0.1"
                val uptimeSec = if (runtimeSnapshot.startedAtMillis > 0 && runtimeSnapshot.state == ServerRunState.RUNNING) {
                    (System.currentTimeMillis() - runtimeSnapshot.startedAtMillis) / 1000L
                } else 0L
                val cores = Runtime.getRuntime().availableProcessors()
                TerminalCommandOutput(
                    """
                      .---.   .---.      u0_a241@pocketserver
                     /     \ /     \     --------------------
                    |   ()  |  ()   |    OS      : Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
                     \     / \     /     Device  : ${Build.MANUFACTURER} ${Build.MODEL}
                      '---'   '---'      Kernel  : ${System.getProperty("os.name")} ${System.getProperty("os.version")}
                      |  [ >_ ]   |      Server  : ${runtimeSnapshot.state} (Port ${runtimeSnapshot.port})
                      |  [====]   |      LAN URL : http://$ipStr:${runtimeSnapshot.port}
                      '-----------'      Uptime  : ${uptimeSec}s (${runtimeSnapshot.totalRequests} reqs)
                                         Runtimes: Rhino ES6 • PHP-Lite 8.2 • SQLite3
                                         DB Aktif: ${sqlEngine.activeDbName}
                                         CPU     : $cores Cores (${m.cpuUsagePercent}% load)
                                         Memory  : ${m.usedRamMb}MiB / ${m.totalRamMb}MiB (Heap ${m.appHeapUsedMb}MiB)
                                         Battery : ${m.batteryPercent}% (${m.batteryTempCelsius}°C, ${m.chargingSource})
                    """.trimIndent()
                )
            }

            "whoami" -> TerminalCommandOutput("u0_a241")

            "hostname" -> TerminalCommandOutput("pocketserver")

            "status" -> {
                val uptimeSec = if (runtimeSnapshot.startedAtMillis > 0 && runtimeSnapshot.state == ServerRunState.RUNNING) {
                    (System.currentTimeMillis() - runtimeSnapshot.startedAtMillis) / 1000L
                } else 0L
                val dot = if (runtimeSnapshot.state == ServerRunState.RUNNING) "● active (running)" else "○ inactive (dead)"
                TerminalCommandOutput(
                    """
                    ● pocketserver.service - PocketServer Embedded HTTP/JS/PHP/SQL Daemon
                       Loaded: loaded (/data/user/0/pocketserver; enabled)
                       Active: $dot • Uptime ${uptimeSec}s
                     Main URL: ${runtimeSnapshot.primaryUrl} (0.0.0.0:${runtimeSnapshot.port})
                     Requests: ${runtimeSnapshot.totalRequests} total • ${runtimeSnapshot.activeConnections} active
                     WakeLock: ${if (runtimeSnapshot.wakeLockActive) "HELD (PARTIAL_WAKE_LOCK + WIFI_LOCK)" else "RELEASED"}
                     Database: ${sqlEngine.activeDbName}
                    """.trimIndent()
                )
            }

            "ip", "ifconfig" -> {
                val ips = telemetryProvider.getLanIpv4Addresses()
                if (ips.isEmpty()) {
                    TerminalCommandOutput("lo: inet 127.0.0.1/8 scope host lo\n(Wi-Fi LAN belum terhubung)")
                } else {
                    val lines = ips.mapIndexed { i, ip ->
                        "wlan$i: flags=4163<UP,BROADCAST,RUNNING,MULTICAST>\n    inet $ip  port ${runtimeSnapshot.port}  ->  http://$ip:${runtimeSnapshot.port}"
                    }.joinToString("\n")
                    TerminalCommandOutput(lines)
                }
            }

            "ports", "netstat" -> {
                if (runtimeSnapshot.listeningPorts.isEmpty()) {
                    TerminalCommandOutput("Proto  Local Address          State       Service\n(tidak ada socket listening - server offline)")
                } else {
                    val header = "Proto     Local Address          State       Service/Engine"
                    val rows = runtimeSnapshot.listeningPorts.joinToString("\n") {
                        val addr = "${it.bindAddress}:${it.port}".padEnd(21)
                        "${it.protocol.padEnd(9)} $addr  LISTEN      ${it.serviceName}"
                    }
                    TerminalCommandOutput("$header\n$rows")
                }
            }

            "pwd" -> TerminalCommandOutput(currentDir.canonicalPath)

            "cd" -> {
                val targetArg = args.firstOrNull() ?: "~"
                val target = resolveTerminalFile(targetArg)
                if (target.exists() && target.isDirectory && target.canRead()) {
                    currentDir = target.canonicalFile
                    TerminalCommandOutput("")
                } else {
                    TerminalCommandOutput("bash: cd: $targetArg: No such file or directory", LogCategory.ERROR)
                }
            }

            "ls", "ll", "la" -> {
                val longFormat = cmd == "ll" || cmd == "la" || args.contains("-l") || args.contains("-la") || args.contains("-al")
                val pathArg = args.firstOrNull { !it.startsWith("-") }
                val target = if (pathArg == null) currentDir else resolveTerminalFile(pathArg)
                if (!target.exists()) {
                    TerminalCommandOutput("ls: cannot access '${target.path}': No such file or directory", LogCategory.ERROR)
                } else if (!target.canRead()) {
                    TerminalCommandOutput("ls: cannot open directory '${target.path}': Permission denied", LogCategory.ERROR)
                } else if (target.isFile) {
                    TerminalCommandOutput("-rw-r--r-- 1 u0_a241 u0_a241 ${target.length().toString().padStart(8)} ${target.name}")
                } else {
                    val items = target.listFiles()?.toList().orEmpty()
                        .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                    if (items.isEmpty()) {
                        TerminalCommandOutput("total 0")
                    } else if (longFormat) {
                        val lines = items.joinToString("\n") { f ->
                            val perm = buildString {
                                append(if (f.isDirectory) "d" else "-")
                                append(if (f.canRead()) "r" else "-")
                                append(if (f.canWrite()) "w" else "-")
                                append(if (f.isDirectory || f.extension in listOf("js", "php", "sh")) "x" else "-")
                                append("r--r--")
                            }
                            val size = if (f.isDirectory) "4096" else f.length().toString()
                            val suffix = if (f.isDirectory) "/" else ""
                            "$perm 1 u0_a241 u0_a241 ${size.padStart(8)}  ${f.name}$suffix"
                        }
                        TerminalCommandOutput("total ${items.size}\n$lines")
                    } else {
                        val formatted = items.map { f ->
                            if (f.isDirectory) "${f.name}/" else f.name
                        }
                        TerminalCommandOutput(formatted.chunked(3).joinToString("\n") { row ->
                            row.joinToString("  ") { it.padEnd(20) }.trimEnd()
                        })
                    }
                }
            }

            "cat" -> {
                val path = args.firstOrNull()
                    ?: return@withContext TerminalCommandOutput("cat: missing file operand", LogCategory.ERROR)
                val target = resolveTerminalFile(path)
                if (!target.exists() || target.isDirectory) {
                    TerminalCommandOutput("cat: $path: No such file or directory", LogCategory.ERROR)
                } else if (!target.canRead()) {
                    TerminalCommandOutput("cat: $path: Permission denied", LogCategory.ERROR)
                } else if (target.length() > 256 * 1024) {
                    TerminalCommandOutput("cat: $path: File too large (>256KB)", LogCategory.ERROR)
                } else {
                    TerminalCommandOutput(target.readText(Charsets.UTF_8))
                }
            }

            "touch" -> {
                val path = args.firstOrNull()
                    ?: return@withContext TerminalCommandOutput("touch: missing file operand", LogCategory.ERROR)
                val target = resolveTerminalFile(path)
                runCatching {
                    target.parentFile?.mkdirs()
                    if (!target.exists()) target.createNewFile() else target.setLastModified(System.currentTimeMillis())
                    ""
                }.fold(
                    onSuccess = { TerminalCommandOutput(it) },
                    onFailure = { TerminalCommandOutput("touch: cannot touch '$path': ${it.message}", LogCategory.ERROR) }
                )
            }

            "mkdir" -> {
                val path = args.firstOrNull { !it.startsWith("-") }
                    ?: return@withContext TerminalCommandOutput("mkdir: missing operand", LogCategory.ERROR)
                val target = resolveTerminalFile(path)
                if (target.mkdirs()) {
                    TerminalCommandOutput("")
                } else {
                    TerminalCommandOutput("mkdir: cannot create directory '${target.name}': File exists or permission denied", LogCategory.ERROR)
                }
            }

            "rm" -> {
                val path = args.firstOrNull { !it.startsWith("-") }
                    ?: return@withContext TerminalCommandOutput("rm: missing operand", LogCategory.ERROR)
                val target = resolveTerminalFile(path).canonicalFile
                if (target.path == storageManager.workspaceRoot.canonicalPath) {
                    return@withContext TerminalCommandOutput("rm: refusing to remove workspace root directory", LogCategory.ERROR)
                }
                val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
                if (ok) TerminalCommandOutput("")
                else TerminalCommandOutput("rm: cannot remove '$path': No such file or directory", LogCategory.ERROR)
            }

            "node" -> {
                val path = args.firstOrNull()
                    ?: return@withContext TerminalCommandOutput("Usage: node <script.js>", LogCategory.ERROR)
                if (path == "-v" || path == "--version") {
                    return@withContext TerminalCommandOutput("v20.11.0-rhino-android", LogCategory.JS)
                }
                val target = resolveTerminalFile(path)
                if (!target.exists() || target.isDirectory) {
                    return@withContext TerminalCommandOutput("node: Cannot find module '${target.path}'", LogCategory.ERROR)
                }
                val res = scriptEngine.executeJavaScript(
                    code = target.readText(Charsets.UTF_8),
                    scriptName = target.name
                )
                if (res.success) {
                    TerminalCommandOutput(res.output, LogCategory.JS)
                } else {
                    TerminalCommandOutput("Uncaught Error: ${res.error}", LogCategory.ERROR)
                }
            }

            "js" -> {
                val code = trimmed.substringAfter("js", "").trim()
                if (code.isEmpty()) {
                    return@withContext TerminalCommandOutput("Usage: js <javascript_expression>", LogCategory.ERROR)
                }
                val res = scriptEngine.executeJavaScript(code = code, scriptName = "repl.js")
                if (res.success) {
                    TerminalCommandOutput(res.output, LogCategory.JS)
                } else {
                    TerminalCommandOutput("Uncaught Error: ${res.error}", LogCategory.ERROR)
                }
            }

            "php" -> {
                val path = args.firstOrNull()
                    ?: return@withContext TerminalCommandOutput("Usage: php <file.php>", LogCategory.ERROR)
                if (path == "-v" || path == "--version") {
                    return@withContext TerminalCommandOutput("PHP 8.2.0-pocket-lite (cli) (built for Android JVM)", LogCategory.PHP)
                }
                val target = resolveTerminalFile(path)
                if (!target.exists() || target.isDirectory) {
                    return@withContext TerminalCommandOutput("Could not open input file: $path", LogCategory.ERROR)
                }
                val res = scriptEngine.executePhpTemplate(target.readText(Charsets.UTF_8))
                if (res.success) {
                    TerminalCommandOutput(res.output, LogCategory.PHP)
                } else {
                    TerminalCommandOutput(res.error ?: "PHP Fatal error", LogCategory.ERROR)
                }
            }

            "sql", "mysql", "sqlite3" -> {
                val query = trimmed.substringAfter(cmd, "").trim()
                if (query.isEmpty()) {
                    return@withContext TerminalCommandOutput("Usage: sql <SQL_QUERY> (active DB: ${sqlEngine.activeDbName})", LogCategory.ERROR)
                }
                val res = sqlEngine.executeQuery(query)
                if (!res.success) {
                    return@withContext TerminalCommandOutput("ERROR 1064 (42000): ${res.error}", LogCategory.ERROR)
                }
                val text = if (res.columns.isNotEmpty()) {
                    formatAsciiSqlTable(res.columns, res.rows.take(50), res.executionTimeMs)
                } else {
                    "Query OK, ${res.affectedRows} row(s) affected (${res.executionTimeMs} ms)\n${res.message}"
                }
                TerminalCommandOutput(text, LogCategory.SQL)
            }

            "db" -> {
                val sub = args.firstOrNull()?.lowercase() ?: "list"
                when (sub) {
                    "list" -> {
                        val dbs = sqlEngine.listDatabases()
                        val listText = dbs.joinToString("\n") {
                            if (it == sqlEngine.activeDbName) " * $it (active)" else "   $it"
                        }
                        TerminalCommandOutput("Databases in local engine:\n$listText", LogCategory.SQL)
                    }
                    "use" -> {
                        val name = args.getOrNull(1)
                            ?: return@withContext TerminalCommandOutput("Usage: db use <name.db>", LogCategory.ERROR)
                        sqlEngine.useDatabase(name).fold(
                            onSuccess = { TerminalCommandOutput("Database changed to '$it'", LogCategory.SQL) },
                            onFailure = { TerminalCommandOutput("ERROR: ${it.message}", LogCategory.ERROR) }
                        )
                    }
                    else -> TerminalCommandOutput("Usage: db list | db use <name.db>", LogCategory.ERROR)
                }
            }

            "free", "mem", "battery" -> {
                val m = telemetryProvider.readMetrics()
                val freeRam = (m.totalRamMb - m.usedRamMb).coerceAtLeast(0)
                TerminalCommandOutput(
                    """
                                  total        used        free
                    Mem:       ${m.totalRamMb.toString().padStart(8)}    ${m.usedRamMb.toString().padStart(8)}    ${freeRam.toString().padStart(8)}  (MB)
                    JVM Heap:  ${m.appHeapMaxMb.toString().padStart(8)}    ${m.appHeapUsedMb.toString().padStart(8)}    ${(m.appHeapMaxMb - m.appHeapUsedMb).toString().padStart(8)}  (MB)
                    CPU Load:  ${m.cpuUsagePercent}% • Battery: ${m.batteryPercent}% (${m.batteryTempCelsius}°C, ${m.chargingSource})
                    """.trimIndent()
                )
            }

            "ps" -> {
                val m = telemetryProvider.readMetrics()
                TerminalCommandOutput(
                    """
                      PID TTY          TIME CMD
                     1001 pts/0    00:00:02 pocketserver-httpd (${runtimeSnapshot.state.name.lowercase()})
                     1002 pts/0    00:00:00 rhino-js-worker (ES6/Node-lite)
                     1003 pts/0    00:00:00 sqlite3-engine (${sqlEngine.activeDbName})
                     1004 pts/0    00:00:00 php-lite-cgi (heap ${m.appHeapUsedMb}MB)
                    """.trimIndent()
                )
            }

            "restart" -> TerminalCommandOutput("Restarting pocketserver.service...", requestRestart = true)

            else -> runAndroidShellCommand(trimmed)
        }
    }

    private fun formatAsciiSqlTable(columns: List<String>, rows: List<List<String>>, elapsedMs: Long): String {
        val widths = IntArray(columns.size) { i -> columns[i].length.coerceAtLeast(3) }
        for (row in rows) {
            for (i in columns.indices) {
                val cellLen = (row.getOrNull(i) ?: "").length.coerceAtMost(32)
                if (cellLen > widths[i]) widths[i] = cellLen
            }
        }
        val border = "+" + widths.joinToString("+") { "-".repeat(it + 2) } + "+"
        val header = "|" + columns.mapIndexed { i, col -> " " + col.take(32).padEnd(widths[i]) + " " }.joinToString("|") + "|"
        val body = rows.joinToString("\n") { row ->
            "|" + columns.indices.map { i ->
                val v = (row.getOrNull(i) ?: "").replace("\n", " ").take(32)
                " " + v.padEnd(widths[i]) + " "
            }.joinToString("|") + "|"
        }
        return buildString {
            appendLine(border)
            appendLine(header)
            appendLine(border)
            if (rows.isNotEmpty()) {
                appendLine(body)
                appendLine(border)
            }
            append("${rows.size} row(s) in set (${elapsedMs} ms)")
        }
    }

    private fun resolveTerminalFile(pathArg: String): File {
        return when {
            pathArg == "~" -> storageManager.workspaceRoot
            pathArg.startsWith("~/") -> File(storageManager.workspaceRoot, pathArg.removePrefix("~/"))
            pathArg == "/sdcard" || pathArg.startsWith("/sdcard/") -> {
                val suffix = pathArg.removePrefix("/sdcard").trimStart('/')
                if (suffix.isEmpty()) storageManager.deviceStorageRoot
                else File(storageManager.deviceStorageRoot, suffix)
            }
            pathArg.startsWith("/") -> File(pathArg)
            else -> File(currentDir, pathArg)
        }.canonicalFile
    }

    private fun runAndroidShellCommand(command: String): TerminalCommandOutput {
        return try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            pb.directory(currentDir)
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val finished = proc.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return TerminalCommandOutput("bash: command timed out (>8s)", LogCategory.ERROR)
            }
            val text = proc.inputStream.bufferedReader().use { it.readText() }.trimEnd()
            val exitCode = proc.exitValue()
            val out = if (text.isBlank()) {
                if (exitCode == 0) "" else "bash: exit status $exitCode"
            } else text
            TerminalCommandOutput(out, if (exitCode == 0) LogCategory.CMD else LogCategory.ERROR)
        } catch (e: Exception) {
            TerminalCommandOutput("bash: ${e.message}", LogCategory.ERROR)
        }
    }

    private fun parseArgs(input: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inSingle = false
        var inDouble = false
        for (ch in input) {
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch.isWhitespace() && !inSingle && !inDouble -> {
                    if (cur.isNotEmpty()) {
                        result.add(cur.toString())
                        cur.clear()
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) result.add(cur.toString())
        return result
    }
}
