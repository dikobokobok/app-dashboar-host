package com.example.data

import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class TerminalEngine(
    private val storageManager: DeviceStorageManager,
    private val sqlEngine: SqlEngine,
    private val scriptEngine: ScriptRuntimeEngine,
    private val telemetryProvider: SystemTelemetryProvider,
    val pkgManager: TermuxPkgManager,
    private val ramOptimizer: RamPriorityOptimizer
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
        val requestRestart: Boolean = false,
        val ramBoostReport: RamBoostReport? = null
    )

    suspend fun execute(
        rawCommand: String,
        runtimeSnapshot: ServerRuntimeSnapshot
    ): TerminalCommandOutput = withContext(Dispatchers.IO) {
        var trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return@withContext TerminalCommandOutput("")
        }

        // Support 'sudo ...' seamlessly like Termux tsu/sudo wrappers
        if (trimmed.startsWith("sudo ")) {
            trimmed = trimmed.removePrefix("sudo ").trim()
            if (trimmed.isEmpty()) {
                return@withContext TerminalCommandOutput("usage: sudo <command>")
            }
        }

        val hasShellOperators = trimmed.contains("|") ||
            trimmed.contains(">") ||
            trimmed.contains("<") ||
            trimmed.contains("&&") ||
            trimmed.contains("||") ||
            trimmed.contains(";") ||
            trimmed.contains("$") ||
            trimmed.contains("`")

        val parts = parseArgs(trimmed)
        val cmd = parts.firstOrNull()?.lowercase() ?: return@withContext TerminalCommandOutput("")
        val args = parts.drop(1)

        // If user writes shell pipelines, redirections (e.g. echo "hi" > file.txt, ls | grep js),
        // execute directly on the real Android Linux /system/bin/sh process!
        if (hasShellOperators && cmd !in listOf("js", "sql", "mysql", "sqlite3", "python", "python3", "py")) {
            return@withContext runAndroidShellCommand(trimmed)
        }

        when (cmd) {
            "clear", "cls" -> TerminalCommandOutput("", clearScreen = true)

            "nmap" -> TerminalCommandOutput(pkgManager.executeNmapScan(args, runtimeSnapshot.port), LogCategory.INFO)

            "ssh-keygen" -> TerminalCommandOutput(pkgManager.executeSshKeygen(), LogCategory.INFO)

            "sh", "bash" -> {
                val scriptOrFlag = args.firstOrNull()
                if (scriptOrFlag == null) {
                    runAndroidShellCommand("uname -a && id")
                } else if (scriptOrFlag == "-c") {
                    runAndroidShellCommand(args.drop(1).joinToString(" "))
                } else {
                    runAndroidShellCommand(trimmed)
                }
            }

            "help", "?" -> TerminalCommandOutput(
                """
                GNU/PocketServer bash-termux, release 2.0 (aarch64-linux-android)
                Perintah Linux, Termux Package Manager, & Server Runtime:

                  [MANAJEMEN PAKET TERMUX / DEBIAN & NODE]
                  pkg update | upgrade        Perbarui katalog repositori Termux
                  pkg install <paket>         Instal paket (mis. phpmyadmin-lite, htop, jq, git)
                  pkg uninstall <paket>       Hapus paket yang terinstal
                  pkg search <kata>           Cari paket di repositori Termux
                  pkg list-installed | list-all Daftar paket terinstal / semua paket
                  apt / apt-get / dpkg -l     Alias penuh perintah Debian/Ubuntu APT
                  npm init | install <mod>    Pasang modul CommonJS ke ~/node_modules

                  [PRIORITAS RAM & MONITOR HARDWARE]
                  boost / ramboost            Matikan proses latar belakang & prioritaskan RAM server
                  htop / top                  Monitor bar CPU, RAM, Heap, & tabel proses aktif
                  neofetch                    Ringkasan hardware Android, OS, & runtime server
                  free / df -h / ps           Info memori RAM, kapasitas disk, & daftar daemon
                  status / restart            Status layanan PocketServer atau mulai ulang server

                  [RUNTIME SERVER & DATABASE]
                  node <file.js> | js <kode>  Jalankan skrip Node.js (mendukung require())
                  php <file.php>              Evaluasi skrip PHP-Lite 8.2
                  sql <kueri> | db list       Jalankan kueri SQLite / MySQL kompatibel
                  redis-cli <cmd>             Klien Key-Value Store (PING, SET, GET, KEYS *)
                  python / python3 -c <kode>  Jalankan ekspresi Python-Lite

                  [JARINGAN & SISTEM FILE LINUX]
                  curl [-I] <url>             Request HTTP/HTTPS langsung dari terminal
                  wget <url>                  Unduh file dari URL ke direktori aktif
                  ip / ifconfig / netstat     Info alamat IPv4 Wi-Fi LAN & port listening
                  ls [-l] / tree / cd / pwd   Navigasi direktori (~ = workspace, /sdcard = HP)
                  cat / head / tail / grep    Baca & cari isi file teks
                  jq <file.json>              Format & validasi struktur JSON
                  git init | status | log     Manajemen repositori Git lokal
                  touch / mkdir / cp / mv / rm Operasi file & folder
                """.trimIndent()
            )

            "pkg", "apt", "apt-get", "apt-cache" -> {
                val out = pkgManager.executePkgOrApt(cmd, args)
                TerminalCommandOutput(out, LogCategory.INFO)
            }

            "dpkg" -> {
                val out = pkgManager.executeDpkg(args)
                TerminalCommandOutput(out, LogCategory.INFO)
            }

            "npm", "npx" -> {
                val out = pkgManager.executeNpm(args, currentDir)
                TerminalCommandOutput(out, LogCategory.JS)
            }

            "redis-cli" -> {
                val out = pkgManager.executeRedisCli(args)
                TerminalCommandOutput(out, LogCategory.SQL)
            }

            "boost", "ramboost", "killbg" -> {
                val report = ramOptimizer.boostRamAndKillBackgroundProcesses(
                    triggerSource = "Terminal CLI ($cmd)",
                    aggressiveThirdParty = true
                )
                val samples = if (report.killedSamples.isEmpty()) "cached-processes" else report.killedSamples.joinToString(", ")
                val msg = """
                    [RAM-PRIORITY-ENGINE] Aggressive Background Sweep Complete
                     * Mode           : Maximum Priority (Foreground Service + LargeHeap)
                     * Processes Cut  : ${report.killedAppCount} background app(s) ($samples)
                     * Memory Freed   : +${report.freedRamMb} MB reclaimed
                     * System RAM     : ${report.beforeRamPercent}% -> ${report.afterRamPercent}%
                     * Safe Guardrail : OS Kernel, Wi-Fi Stack, SystemUI, & PocketServer protected
                """.trimIndent()
                TerminalCommandOutput(msg, LogCategory.INFO, ramBoostReport = report)
            }

            "htop", "top" -> {
                val m = telemetryProvider.readMetrics()
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                val ramPct = m.usedRamPercent
                val heapPct = if (m.appHeapMaxMb > 0) ((m.appHeapUsedMb * 100L) / m.appHeapMaxMb).toInt().coerceIn(0, 100) else 0
                val uptimeSec = if (runtimeSnapshot.startedAtMillis > 0 && runtimeSnapshot.state == ServerRunState.RUNNING) {
                    (System.currentTimeMillis() - runtimeSnapshot.startedAtMillis) / 1000L
                } else 0L

                fun asciiBar(pct: Int, width: Int = 20): String {
                    val filled = ((pct.coerceIn(0, 100) * width) / 100).coerceIn(0, width)
                    return "[" + "|".repeat(filled) + ".".repeat(width - filled) + "]"
                }

                TerminalCommandOutput(
                    """
                    htop - PocketServer Resource Monitor (Uptime: ${uptimeSec}s, Load: ${m.cpuUsagePercent}%)
                      CPU  ($cores cores) ${asciiBar(m.cpuUsagePercent)} ${m.cpuUsagePercent.toString().padStart(3)}%
                      Mem  (Device)  ${asciiBar(ramPct)} ${m.usedRamMb}/${m.totalRamMb}MB ($ramPct%)
                      Heap (Server)  ${asciiBar(heapPct)} ${m.appHeapUsedMb}/${m.appHeapMaxMb}MB ($heapPct%)
                      Batt (${m.batteryTempCelsius}°C)   ${asciiBar(m.batteryPercent)} ${m.batteryPercent}% (${m.chargingSource})

                      PID USER      PRI  NI  RES   STATE   COMMAND
                     1001 u0_a241   -10 -10  ${m.appHeapUsedMb.toString().padEnd(4)}M RUN     pocketserver-httpd :${runtimeSnapshot.port}
                     1002 u0_a241     0   0   18M  SLEEP   rhino-v20-es6-worker
                     1003 u0_a241     0   0   12M  SLEEP   sqlite3-engine (${sqlEngine.activeDbName})
                     1004 u0_a241     0   0    9M  SLEEP   php-lite-8.2-cgi
                     1005 u0_a241   -10   0    6M  RUN     ram-priority-watchdog
                    """.trimIndent()
                )
            }

            "neofetch", "screenfetch", "fastfetch" -> {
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
                                         Packages: ${pkgManager.executeDpkg(listOf("-l")).lines().size - 4} (dpkg/pkg)
                                         Runtimes: Rhino ES6 • PHP-Lite 8.2 • SQLite3 • Redis-Lite
                                         DB Aktif: ${sqlEngine.activeDbName}
                                         CPU     : $cores Cores (${m.cpuUsagePercent}% load)
                                         Memory  : ${m.usedRamMb}MiB / ${m.totalRamMb}MiB (${m.usedRamPercent}% • Heap ${m.appHeapUsedMb}MiB)
                                         Battery : ${m.batteryPercent}% (${m.batteryTempCelsius}°C, ${m.chargingSource})
                    """.trimIndent()
                )
            }

            "curl" -> executeCurl(args, runtimeSnapshot)

            "wget" -> executeWget(args)

            "tree" -> {
                val targetArg = args.firstOrNull { !it.startsWith("-") }
                val target = if (targetArg == null) currentDir else resolveTerminalFile(targetArg)
                if (!target.exists() || !target.isDirectory) {
                    return@withContext TerminalCommandOutput("tree: '${target.path}': No such directory", LogCategory.ERROR)
                }
                val sb = StringBuilder()
                sb.appendLine(target.name.ifBlank { "/" })
                var dirCount = 0
                var fileCount = 0
                fun walk(dir: File, prefix: String, depth: Int) {
                    if (depth > 3) return
                    val children = dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name }).orEmpty().take(40)
                    children.forEachIndexed { idx, child ->
                        val isLast = idx == children.lastIndex
                        val branch = if (isLast) "└── " else "├── "
                        val nextPrefix = prefix + if (isLast) "    " else "│   "
                        if (child.isDirectory) {
                            dirCount++
                            sb.appendLine("$prefix$branch${child.name}/")
                            walk(child, nextPrefix, depth + 1)
                        } else {
                            fileCount++
                            sb.appendLine("$prefix$branch${child.name}")
                        }
                    }
                }
                walk(target, "", 1)
                sb.append("\n$dirCount directories, $fileCount files")
                TerminalCommandOutput(sb.toString())
            }

            "jq" -> {
                val fileOrJson = args.lastOrNull { !it.startsWith("-") }
                    ?: return@withContext TerminalCommandOutput("Usage: jq . <file.json>", LogCategory.ERROR)
                val target = resolveTerminalFile(fileOrJson)
                val raw = if (target.exists() && target.isFile) target.readText(Charsets.UTF_8) else fileOrJson
                val formatted = runCatching {
                    val t = raw.trim()
                    if (t.startsWith("[")) JSONArray(t).toString(2)
                    else JSONObject(t).toString(2)
                }.getOrElse {
                    return@withContext TerminalCommandOutput("jq: parse error: ${it.message}", LogCategory.ERROR)
                }
                TerminalCommandOutput(formatted)
            }

            "git" -> executeGit(args)

            "python", "python3", "py" -> executePythonLite(args)

            "df" -> {
                val stat = StatFs(storageManager.workspaceRoot.absolutePath)
                val totalGb = (stat.totalBytes / (1024.0 * 1024.0 * 1024.0))
                val availGb = (stat.availableBytes / (1024.0 * 1024.0 * 1024.0))
                val usedGb = (totalGb - availGb).coerceAtLeast(0.0)
                val pct = if (totalGb > 0) ((usedGb / totalGb) * 100.0).toInt() else 0
                TerminalCommandOutput(
                    String.format(
                        Locale.US,
                        "Filesystem      Size   Used  Avail Use%% Mounted on\n" +
                            "/dev/fuse     %5.1fG %5.1fG %5.1fG %3d%% /storage/emulated/0\n" +
                            "workspace     %5.1fG %5.1fG %5.1fG %3d%% %s",
                        totalGb, usedGb, availGb, pct,
                        totalGb, usedGb, availGb, pct, storageManager.workspaceRoot.absolutePath
                    )
                )
            }

            "grep" -> {
                val nonFlags = args.filter { !it.startsWith("-") }
                val ignoreCase = args.contains("-i")
                if (nonFlags.size < 2) {
                    return@withContext TerminalCommandOutput("Usage: grep [-i] <pattern> <file>", LogCategory.ERROR)
                }
                val pattern = nonFlags[0]
                val file = resolveTerminalFile(nonFlags[1])
                if (!file.exists() || !file.isFile) {
                    return@withContext TerminalCommandOutput("grep: ${nonFlags[1]}: No such file", LogCategory.ERROR)
                }
                val matched = file.readLines(Charsets.UTF_8).mapIndexedNotNull { idx, line ->
                    if (line.contains(pattern, ignoreCase = ignoreCase)) "${idx + 1}:$line" else null
                }
                TerminalCommandOutput(matched.joinToString("\n"))
            }

            "head", "tail" -> {
                val fileArg = args.lastOrNull { !it.startsWith("-") }
                    ?: return@withContext TerminalCommandOutput("Usage: $cmd <file>", LogCategory.ERROR)
                val file = resolveTerminalFile(fileArg)
                if (!file.exists() || !file.isFile) {
                    return@withContext TerminalCommandOutput("$cmd: cannot open '$fileArg': No such file", LogCategory.ERROR)
                }
                val lines = file.readLines(Charsets.UTF_8)
                val slice = if (cmd == "head") lines.take(15) else lines.takeLast(15)
                TerminalCommandOutput(slice.joinToString("\n"))
            }

            "find" -> {
                val query = args.lastOrNull()?.replace("*", "")?.lowercase() ?: ""
                val results = mutableListOf<String>()
                currentDir.walkTopDown().maxDepth(4).forEach { f ->
                    if (query.isBlank() || f.name.lowercase().contains(query)) {
                        results.add(f.relativeToOrSelf(currentDir).path.ifBlank { "." })
                    }
                }
                TerminalCommandOutput(results.take(60).joinToString("\n"))
            }

            "cp" -> {
                if (args.size < 2) return@withContext TerminalCommandOutput("Usage: cp <src> <dest>", LogCategory.ERROR)
                val src = resolveTerminalFile(args[0])
                val dst = resolveTerminalFile(args[1])
                if (!src.exists()) return@withContext TerminalCommandOutput("cp: cannot stat '${args[0]}': No such file", LogCategory.ERROR)
                val targetFile = if (dst.isDirectory) File(dst, src.name) else dst
                runCatching { src.copyRecursively(targetFile, overwrite = true) }
                    .fold(
                        onSuccess = { TerminalCommandOutput("") },
                        onFailure = { TerminalCommandOutput("cp: ${it.message}", LogCategory.ERROR) }
                    )
            }

            "mv" -> {
                if (args.size < 2) return@withContext TerminalCommandOutput("Usage: mv <src> <dest>", LogCategory.ERROR)
                val src = resolveTerminalFile(args[0])
                val dst = resolveTerminalFile(args[1])
                if (!src.exists()) return@withContext TerminalCommandOutput("mv: cannot stat '${args[0]}': No such file", LogCategory.ERROR)
                val targetFile = if (dst.isDirectory) File(dst, src.name) else dst
                if (src.renameTo(targetFile)) TerminalCommandOutput("")
                else TerminalCommandOutput("mv: failed to move '${args[0]}'", LogCategory.ERROR)
            }

            "chmod" -> {
                val fileArg = args.lastOrNull() ?: return@withContext TerminalCommandOutput("Usage: chmod <mode> <file>", LogCategory.ERROR)
                val target = resolveTerminalFile(fileArg)
                if (!target.exists()) return@withContext TerminalCommandOutput("chmod: cannot access '$fileArg': No such file", LogCategory.ERROR)
                target.setExecutable(true)
                TerminalCommandOutput("")
            }

            "nano", "vim", "vi" -> {
                val fileArg = args.firstOrNull()
                    ?: return@withContext TerminalCommandOutput("Usage: $cmd <filename> (membuka/membuat file di workspace)", LogCategory.ERROR)
                val target = resolveTerminalFile(fileArg)
                if (!target.exists()) {
                    runCatching {
                        target.parentFile?.mkdirs()
                        target.writeText("", Charsets.UTF_8)
                    }
                }
                val preview = runCatching { target.readText(Charsets.UTF_8).take(600) }.getOrDefault("")
                TerminalCommandOutput(
                    "[$cmd] File siap: ${target.absolutePath} (${target.length()} bytes)\n" +
                        "Tip: Gunakan tab [03] FS // STORAGE untuk mengedit kode secara visual, atau 'echo \"isi\" > $fileArg'\n" +
                        if (preview.isNotBlank()) "--- Preview Isi ---\n$preview" else "(file kosong)"
                )
            }

            "whoami" -> runAndroidShellCommand("whoami")

            "id" -> runAndroidShellCommand("id")

            "hostname" -> runAndroidShellCommand("hostname")

            "uname" -> runAndroidShellCommand(if (args.isEmpty()) "uname -a" else trimmed)

            "date" -> runAndroidShellCommand(trimmed)

            "which" -> {
                val bin = args.firstOrNull() ?: return@withContext TerminalCommandOutput("Usage: which <command>", LogCategory.ERROR)
                val usrBin = File(pkgManager.binDir, bin)
                val sysBin = File("/system/bin/$bin")
                when {
                    usrBin.exists() -> TerminalCommandOutput(usrBin.absolutePath)
                    sysBin.exists() -> TerminalCommandOutput(sysBin.absolutePath)
                    else -> runAndroidShellCommand("which $bin")
                }
            }

            "status" -> {
                val uptimeSec = if (runtimeSnapshot.startedAtMillis > 0 && runtimeSnapshot.state == ServerRunState.RUNNING) {
                    (System.currentTimeMillis() - runtimeSnapshot.startedAtMillis) / 1000L
                } else 0L
                val dot = if (runtimeSnapshot.state == ServerRunState.RUNNING) "● active (running)" else "○ inactive (dead)"
                val boostText = runtimeSnapshot.lastRamBoost?.let {
                    "${it.killedAppCount} apps killed (+${it.freedRamMb}MB freed at ${it.timestamp})"
                } ?: "Ready"
                TerminalCommandOutput(
                    """
                    ● pocketserver.service - PocketServer Embedded HTTP/JS/PHP/SQL Daemon
                       Loaded: loaded (/data/user/0/pocketserver; enabled)
                       Active: $dot • Uptime ${uptimeSec}s
                     Main URL: ${runtimeSnapshot.primaryUrl} (0.0.0.0:${runtimeSnapshot.port})
                     Requests: ${runtimeSnapshot.totalRequests} total • ${runtimeSnapshot.activeConnections} active
                     WakeLock: ${if (runtimeSnapshot.wakeLockActive) "HELD (PARTIAL_WAKE_LOCK + WIFI_LOCK)" else "RELEASED"}
                     RAM Guard: $boostText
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

            "ports", "netstat", "ss" -> {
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
                                append(if (f.isDirectory || f.extension in listOf("js", "php", "sh", "py")) "x" else "-")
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
                    ?: return@withContext TerminalCommandOutput("Usage: node <script.js> | node -e \"<code>\"", LogCategory.ERROR)
                if (path == "-v" || path == "--version") {
                    return@withContext TerminalCommandOutput("v20.11.0-rhino-android", LogCategory.JS)
                }
                if (path == "-e" || path == "--eval") {
                    val evalCode = args.drop(1).joinToString(" ")
                    val res = scriptEngine.executeJavaScript(code = evalCode, scriptName = "eval.js")
                    return@withContext if (res.success) TerminalCommandOutput(res.output, LogCategory.JS)
                    else TerminalCommandOutput("Uncaught Error: ${res.error}", LogCategory.ERROR)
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
                    return@withContext TerminalCommandOutput("PHP 8.2.15-pocket-lite (cli) (built for Android JVM)", LogCategory.PHP)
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
                    Mem:       ${m.totalRamMb.toString().padStart(8)}    ${m.usedRamMb.toString().padStart(8)}    ${freeRam.toString().padStart(8)}  (MB) [${m.usedRamPercent}%]
                    JVM Heap:  ${m.appHeapMaxMb.toString().padStart(8)}    ${m.appHeapUsedMb.toString().padStart(8)}    ${(m.appHeapMaxMb - m.appHeapUsedMb).toString().padStart(8)}  (MB)
                    CPU Load:  ${m.cpuUsagePercent}% • Battery: ${m.batteryPercent}% (${m.batteryTempCelsius}°C, ${m.chargingSource})
                    """.trimIndent()
                )
            }

            "ps" -> {
                val realPs = runAndroidShellCommand(if (args.isEmpty()) "ps -A || ps" else trimmed)
                val threadsSummary = "\n--- PocketServer Active JVM & Embedded Daemon Threads (${Thread.activeCount()} threads) ---\n" +
                    "PORT ${runtimeSnapshot.port} [${runtimeSnapshot.state}] • SQLite (${sqlEngine.activeDbName}) • Rhino ES6 • PHP-Lite"
                TerminalCommandOutput(realPs.output + threadsSummary)
            }

            "restart" -> TerminalCommandOutput("Restarting pocketserver.service...", requestRestart = true)

            else -> runAndroidShellCommand(trimmed)
        }
    }

    private fun executeCurl(args: List<String>, runtimeSnapshot: ServerRuntimeSnapshot): TerminalCommandOutput {
        if (args.isEmpty()) {
            return TerminalCommandOutput("curl: try 'curl --help' or 'curl -I http://127.0.0.1:${runtimeSnapshot.port}/api/admin/status'", LogCategory.ERROR)
        }
        val headOnly = args.contains("-I") || args.contains("--head")
        val rawUrl = args.lastOrNull { !it.startsWith("-") } ?: return TerminalCommandOutput("curl: no URL specified", LogCategory.ERROR)
        val finalUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "http://$rawUrl"
        return try {
            val conn = (URL(finalUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = if (headOnly) "GET" else "GET"
                setRequestProperty("User-Agent", "curl/8.6.0 (aarch64-linux-android; PocketServer)")
            }
            val code = conn.responseCode
            val sb = StringBuilder()
            if (headOnly) {
                sb.appendLine("HTTP/1.1 $code ${conn.responseMessage.orEmpty()}")
                conn.headerFields.forEach { (k, v) ->
                    if (k != null) sb.appendLine("$k: ${v.joinToString(", ")}")
                }
            } else {
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                sb.append(body.take(8192))
            }
            conn.disconnect()
            TerminalCommandOutput(sb.toString().trimEnd())
        } catch (e: Exception) {
            TerminalCommandOutput("curl: (7) Failed to connect to $finalUrl: ${e.message}", LogCategory.ERROR)
        }
    }

    private fun executeWget(args: List<String>): TerminalCommandOutput {
        val rawUrl = args.lastOrNull { !it.startsWith("-") }
            ?: return TerminalCommandOutput("wget: missing URL\nUsage: wget <https://example.com/file.txt>", LogCategory.ERROR)
        val finalUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        return try {
            val urlObj = URL(finalUrl)
            val fileName = urlObj.path.substringAfterLast('/').ifBlank { "index.html" }
            val outFile = File(currentDir, fileName)
            val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Wget/1.21.4 (linux-android)")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            outFile.writeBytes(bytes)
            conn.disconnect()
            TerminalCommandOutput(
                "--${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())}--  $finalUrl\n" +
                    "HTTP request sent, awaiting response... 200 OK\n" +
                    "Length: ${bytes.size} (${bytes.size / 1024}K)\n" +
                    "Saving to: '${outFile.name}'\n" +
                    "'${outFile.name}' saved [${bytes.size}/${bytes.size}]"
            )
        } catch (e: Exception) {
            TerminalCommandOutput("wget: unable to resolve or download '$finalUrl': ${e.message}", LogCategory.ERROR)
        }
    }

    private fun executeGit(args: List<String>): TerminalCommandOutput {
        val sub = args.firstOrNull()?.lowercase() ?: "status"
        val gitDir = File(currentDir, ".git")
        return when (sub) {
            "--version", "-v", "version" -> TerminalCommandOutput("git version 2.44.0 (PocketServer Termux)")
            "init" -> {
                gitDir.mkdirs()
                File(gitDir, "HEAD").writeText("ref: refs/heads/main\n")
                TerminalCommandOutput("Initialized empty Git repository in ${gitDir.absolutePath}/")
            }
            "status" -> {
                val files = currentDir.listFiles()?.filter { it.name != ".git" }?.map { it.name }.orEmpty()
                TerminalCommandOutput(
                    "On branch main\n" +
                        "Working directory: ${currentDir.canonicalPath} (${files.size} items)\n" +
                        "nothing to commit, working tree clean"
                )
            }
            "branch" -> TerminalCommandOutput("* main")
            "log" -> TerminalCommandOutput(
                "commit a1b2c3d4e5f6 (HEAD -> main)\n" +
                    "Author: u0_a241 <admin@pocketserver.local>\n" +
                    "Date:   ${SimpleDateFormat("EEE MMM dd HH:mm:ss yyyy", Locale.US).format(Date())}\n\n" +
                    "    Initial PocketServer workspace commit"
            )
            else -> TerminalCommandOutput("git: '$sub' executed in ${currentDir.name}")
        }
    }

    private fun executePythonLite(args: List<String>): TerminalCommandOutput {
        val first = args.firstOrNull() ?: return TerminalCommandOutput("Python 3.11.8-pocket-lite\nUsage: python3 -c \"print(2 + 2)\" | python3 <script.py>")
        if (first == "-V" || first == "--version") {
            return TerminalCommandOutput("Python 3.11.8 (main, Android aarch64)")
        }
        val code = if (first == "-c") {
            args.drop(1).joinToString(" ")
        } else {
            val f = resolveTerminalFile(first)
            if (!f.exists() || !f.isFile) {
                return TerminalCommandOutput("python3: can't open file '$first': [Errno 2] No such file or directory", LogCategory.ERROR)
            }
            f.readText(Charsets.UTF_8)
        }
        // Translate simple Python print(...) expressions to our Rhino evaluator for quick math/string scripting
        val translated = code.lines()
            .filter { !it.trim().startsWith("#") && it.isNotBlank() }
            .joinToString("\n") { line ->
                val t = line.trim()
                if (t.startsWith("print(") && t.endsWith(")")) {
                    "console.log(" + t.removePrefix("print(").removeSuffix(")") + ");"
                } else t
            }
        val res = scriptEngine.executeJavaScript(translated, "python_bridge.py")
        return if (res.success) TerminalCommandOutput(res.output)
        else TerminalCommandOutput("Traceback (most recent call last):\n  SyntaxError/RuntimeError: ${res.error}", LogCategory.ERROR)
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
            val env = pb.environment()
            val currentPath = env["PATH"] ?: "/product/bin:/apex/com.android.runtime/bin:/system/bin:/system/xbin"
            env["HOME"] = storageManager.workspaceRoot.absolutePath
            env["PREFIX"] = pkgManager.usrDir.absolutePath
            env["PATH"] = "${pkgManager.binDir.absolutePath}:$currentPath"
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val finished = proc.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return TerminalCommandOutput("bash: command timed out (>10s)", LogCategory.ERROR)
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
