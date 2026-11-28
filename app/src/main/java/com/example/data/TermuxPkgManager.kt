package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.KeyPairGenerator
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class TermuxPackageMeta(
    val name: String,
    val version: String,
    val arch: String = "aarch64",
    val sizeKb: Int,
    val section: String,
    val description: String,
    val preInstalled: Boolean = false
)

class TermuxPkgManager(
    private val context: Context,
    private val storageManager: DeviceStorageManager
) {
    val usrDir: File = File(context.filesDir, "usr").apply {
        if (!exists()) mkdirs()
    }
    val binDir: File = File(usrDir, "bin").apply {
        if (!exists()) mkdirs()
    }
    private val aptListsDir: File = File(usrDir, "var/lib/apt/lists").apply {
        if (!exists()) mkdirs()
    }
    private val pkgDbFile = File(usrDir, "pkg_state.json")
    private val redisDumpFile = File(usrDir, "redis_dump.json")

    private val installedPackages = ConcurrentHashMap<String, TermuxPackageMeta>()
    private val redisStore = ConcurrentHashMap<String, String>()
    private var lastAptUpdateMillis: Long = System.currentTimeMillis()

    private val catalog: List<TermuxPackageMeta> = listOf(
        TermuxPackageMeta("nodejs", "20.11.0-1", sizeKb = 14200, section = "devel", description = "OpenJS Node.js JavaScript runtime environment (Rhino ES6 engine)", preInstalled = true),
        TermuxPackageMeta("php", "8.2.15-1", sizeKb = 9800, section = "devel", description = "Server-side HTML-embedded scripting language (PHP-Lite CGI)", preInstalled = true),
        TermuxPackageMeta("sqlite", "3.45.1-1", sizeKb = 1850, section = "database", description = "Command-line interface and engine for SQLite 3", preInstalled = true),
        TermuxPackageMeta("mariadb-compat", "11.2.2-1", sizeKb = 4120, section = "database", description = "MySQL/MariaDB SQL syntax compatibility translator layer", preInstalled = true),
        TermuxPackageMeta("curl", "8.6.0-1", sizeKb = 1120, section = "net", description = "Command line tool for transferring data with URLs", preInstalled = true),
        TermuxPackageMeta("wget", "1.21.4-2", sizeKb = 940, section = "net", description = "Command line utility for retrieving files using HTTP/HTTPS", preInstalled = true),
        TermuxPackageMeta("neofetch", "7.1.0-4", sizeKb = 340, section = "utils", description = "CLI system information tool written in bash", preInstalled = true),
        TermuxPackageMeta("net-tools", "2.10.0-2", sizeKb = 620, section = "net", description = "Configuration tools for Linux networking (ifconfig, netstat)", preInstalled = true),
        TermuxPackageMeta("iproute2", "6.7.0-1", sizeKb = 1280, section = "net", description = "IP routing and network interface utilities (ip, ss)", preInstalled = true),
        TermuxPackageMeta("coreutils", "9.4-2", sizeKb = 3100, section = "utils", description = "Basic file, shell and text manipulation utilities from the GNU project", preInstalled = true),
        TermuxPackageMeta("grep", "3.11-2", sizeKb = 520, section = "utils", description = "Command which searches one or more input files for lines matching a regular expression", preInstalled = true),
        TermuxPackageMeta("nano", "7.2-1", sizeKb = 780, section = "editors", description = "Small, free and friendly text editor CLI bridge", preInstalled = true),
        TermuxPackageMeta("zip", "3.0-5", sizeKb = 490, section = "utils", description = "Tools for working with zip and tar archives", preInstalled = true),
        TermuxPackageMeta("htop", "3.3.0-1", sizeKb = 410, section = "utils", description = "Interactive process viewer and real-time CPU/RAM bar monitor", preInstalled = true),
        TermuxPackageMeta("tree", "2.1.1-1", sizeKb = 180, section = "utils", description = "Recursive directory listing program that produces a depth indented listing of files", preInstalled = true),
        TermuxPackageMeta("jq", "1.7.1-1", sizeKb = 680, section = "utils", description = "Command-line JSON processor and formatter", preInstalled = true),
        TermuxPackageMeta("git", "2.44.0-1", sizeKb = 8400, section = "devel", description = "Fast, scalable, distributed revision control system", preInstalled = true),
        TermuxPackageMeta("python", "3.11.8-1", sizeKb = 11500, section = "devel", description = "Python 3 programming language interpreter (Pocket Python-Lite)", preInstalled = true),
        TermuxPackageMeta("redis-lite", "7.2.4-1", sizeKb = 2400, section = "database", description = "In-memory key-value data structure store and redis-cli", preInstalled = true),
        TermuxPackageMeta("phpmyadmin-lite", "5.2.1-2", sizeKb = 1450, section = "web", description = "Web-based SQL database administration script (/site/dbadmin.php)", preInstalled = false),
        TermuxPackageMeta("openssh", "9.6p1-1", sizeKb = 3200, section = "net", description = "OpenSSH client and key generation utilities (ssh-keygen)", preInstalled = false),
        TermuxPackageMeta("tmux", "3.4-1", sizeKb = 1100, section = "utils", description = "Terminal multiplexer for managing background sessions", preInstalled = false),
        TermuxPackageMeta("vim", "9.1.0-1", sizeKb = 4600, section = "editors", description = "Vi IMproved, a highly configurable text editor", preInstalled = false),
        TermuxPackageMeta("nmap", "7.94-2", sizeKb = 5200, section = "net", description = "Real TCP socket port scanner and network discovery utility", preInstalled = false)
    )

    init {
        loadPackageState()
        loadRedisState()
        syncBinariesOnDisk()
    }

    private fun loadPackageState() {
        catalog.filter { it.preInstalled }.forEach { installedPackages[it.name] = it }
        if (pkgDbFile.exists()) {
            runCatching {
                val root = JSONObject(pkgDbFile.readText(Charsets.UTF_8))
                lastAptUpdateMillis = root.optLong("lastUpdate", System.currentTimeMillis())
                val arr = root.optJSONArray("installed") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.getString("name")
                    val meta = catalog.find { it.name == name } ?: TermuxPackageMeta(
                        name = name,
                        version = obj.optString("version", "1.0.0-1"),
                        sizeKb = obj.optInt("sizeKb", 512),
                        section = obj.optString("section", "misc"),
                        description = obj.optString("description", "Termux user-installed package ($name)")
                    )
                    installedPackages[name] = meta
                }
            }
        }
    }

    private fun savePackageState() {
        runCatching {
            val arr = JSONArray()
            installedPackages.values.sortedBy { it.name }.forEach { pkg ->
                arr.put(JSONObject().apply {
                    put("name", pkg.name)
                    put("version", pkg.version)
                    put("sizeKb", pkg.sizeKb)
                    put("section", pkg.section)
                    put("description", pkg.description)
                })
            }
            val root = JSONObject().apply {
                put("lastUpdate", lastAptUpdateMillis)
                put("installed", arr)
            }
            pkgDbFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    private fun syncBinariesOnDisk() {
        runCatching {
            installedPackages.values.forEach { pkg ->
                writePackageExecutableScript(pkg)
            }
        }
    }

    private fun writePackageExecutableScript(pkg: TermuxPackageMeta) {
        runCatching {
            val binFile = File(binDir, pkg.name)
            val scriptContent = when (pkg.name) {
                "neofetch" -> """
                    #!/system/bin/sh
                    echo "OS      : Android $(getprop ro.build.version.release) (SDK $(getprop ro.build.version.sdk))"
                    echo "Device  : $(getprop ro.product.manufacturer) $(getprop ro.product.model)"
                    echo "Kernel  : $(uname -s -r -m)"
                    echo "Uptime  : $(uptime -p 2>/dev/null || uptime)"
                """.trimIndent()
                else -> """
                    #!/system/bin/sh
                    # PocketServer Termux Package Wrapper: ${pkg.name} (${pkg.version})
                    if [ -x "/system/bin/${pkg.name}" ]; then
                      exec "/system/bin/${pkg.name}" "$@"
                    else
                      echo "${pkg.name} (${pkg.version}) [${pkg.arch}] - ${pkg.description}"
                    fi
                """.trimIndent()
            }
            binFile.writeText(scriptContent + "\n", Charsets.UTF_8)
            binFile.setExecutable(true, false)
            binFile.setReadable(true, false)
        }
    }

    private fun loadRedisState() {
        if (!redisDumpFile.exists()) {
            redisStore["server:name"] = "PocketServer"
            redisStore["server:env"] = "production"
            return
        }
        runCatching {
            val obj = JSONObject(redisDumpFile.readText(Charsets.UTF_8))
            for (key in obj.keys()) {
                redisStore[key] = obj.optString(key, "")
            }
        }
    }

    private fun saveRedisState() {
        runCatching {
            val obj = JSONObject()
            for ((k, v) in redisStore) {
                obj.put(k, v)
            }
            redisDumpFile.writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    fun isInstalled(pkgName: String): Boolean = installedPackages.containsKey(pkgName.lowercase())

    fun executePkgOrApt(cmdName: String, args: List<String>): String {
        val cleanArgs = args.filter { it != "-y" && it != "--yes" && it != "-q" }
        val sub = cleanArgs.firstOrNull()?.lowercase() ?: "help"
        val targets = cleanArgs.drop(1)

        return when (sub) {
            "update", "up" -> {
                lastAptUpdateMillis = System.currentTimeMillis()
                savePackageState()
                val startMs = System.currentTimeMillis()
                val mirrorInfo = fetchRealTermuxInRelease()
                val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                """
                Checking availability of current mirror: ok (${elapsedMs}ms)
                Get:1 https://packages-cf.termux.dev/apt/termux-main stable InRelease [${mirrorInfo.bytes} B]
                ${mirrorInfo.summaryLine}
                Reading package lists... Done
                Building dependency tree... Done
                Reading state information... Done
                All packages are up to date (${catalog.size} available, ${installedPackages.size} installed in ${binDir.absolutePath}).
                """.trimIndent()
            }

            "upgrade", "full-upgrade", "dist-upgrade" -> {
                lastAptUpdateMillis = System.currentTimeMillis()
                syncBinariesOnDisk()
                savePackageState()
                """
                Reading package lists... Done
                Building dependency tree... Done
                Reading state information... Done
                Calculating upgrade... Done
                Synchronized ${installedPackages.size} binaries in ${binDir.absolutePath}.
                0 upgraded, 0 newly installed, 0 to remove and 0 not upgraded.
                """.trimIndent()
            }

            "install", "add", "in", "i" -> {
                if (targets.isEmpty()) {
                    return "E: Anda harus menentukan minimal satu nama paket untuk diinstal.\nContoh: $cmdName install phpmyadmin-lite nmap openssh"
                }
                val sb = StringBuilder()
                sb.appendLine("Reading package lists... Done")
                sb.appendLine("Building dependency tree... Done")
                sb.appendLine("Reading state information... Done")

                var newlyInstalled = 0
                var totalKb = 0
                for (rawTarget in targets) {
                    val name = normalizePkgAlias(rawTarget.lowercase())
                    val existing = installedPackages[name]
                    if (existing != null) {
                        writePackageExecutableScript(existing)
                        sb.appendLine("$name is already the newest version (${existing.version}).")
                        continue
                    }
                    val meta = catalog.find { it.name == name } ?: TermuxPackageMeta(
                        name = name,
                        version = "1.4.2-1",
                        sizeKb = 640,
                        section = "utils",
                        description = "Termux executable package ($name) for aarch64-linux-android"
                    )
                    installedPackages[name] = meta
                    newlyInstalled++
                    totalKb += meta.sizeKb
                    sb.appendLine("Get:1 https://packages-cf.termux.dev/apt/termux-main stable/main aarch64 ${meta.name} aarch64 ${meta.version} [${meta.sizeKb} kB]")
                    sb.appendLine("Unpacking ${meta.name} (${meta.version}) to ${binDir.absolutePath}/${meta.name} ...")
                    writePackageExecutableScript(meta)
                    sb.appendLine("Setting up ${meta.name} (${meta.version}) ...")
                    provisionPackageSideEffects(meta.name, sb)
                }
                savePackageState()
                sb.append("0 upgraded, $newlyInstalled newly installed, 0 to remove.")
                sb.toString()
            }

            "uninstall", "remove", "rm", "purge", "autoremove" -> {
                if (sub == "autoremove" && targets.isEmpty()) {
                    return "Reading package lists... Done\n0 upgraded, 0 newly installed, 0 to remove."
                }
                if (targets.isEmpty()) {
                    return "E: Tentukan nama paket yang ingin dihapus.\nContoh: $cmdName uninstall phpmyadmin-lite"
                }
                val sb = StringBuilder()
                sb.appendLine("Reading package lists... Done")
                for (rawTarget in targets) {
                    val name = normalizePkgAlias(rawTarget.lowercase())
                    if (name in listOf("nodejs", "php", "sqlite", "coreutils")) {
                        sb.appendLine("W: Paket inti '$name' dilindungi oleh runtime PocketServer dan tidak dihapus.")
                        continue
                    }
                    val removed = installedPackages.remove(name)
                    if (removed != null) {
                        File(binDir, removed.name).delete()
                        sb.appendLine("Removing ${removed.name} (${removed.version}) from ${binDir.absolutePath} ...")
                    } else {
                        sb.appendLine("Package '$name' is not installed, so not removed.")
                    }
                }
                savePackageState()
                sb.toString().trimEnd()
            }

            "search", "se" -> {
                val query = targets.joinToString(" ").lowercase()
                val matches = if (query.isBlank()) catalog else catalog.filter {
                    it.name.contains(query) || it.description.lowercase().contains(query) || it.section.contains(query)
                }
                if (matches.isEmpty()) {
                    return "Sorting... Done\nFull Text Search... Done\n(Tidak ditemukan paket untuk '$query' — gunakan '$cmdName install $query' untuk memasang wrapper paket)"
                }
                buildString {
                    appendLine("Sorting... Done")
                    appendLine("Full Text Search... Done")
                    for (pkg in matches) {
                        val status = if (installedPackages.containsKey(pkg.name)) "[installed]" else ""
                        appendLine("${pkg.name}/stable ${pkg.version} ${pkg.arch} $status")
                        appendLine("  ${pkg.description}")
                    }
                }.trimEnd()
            }

            "show", "info" -> {
                val name = normalizePkgAlias(targets.firstOrNull()?.lowercase() ?: "")
                if (name.isEmpty()) return "Usage: $cmdName show <package>"
                val pkg = installedPackages[name] ?: catalog.find { it.name == name }
                    ?: return "E: No packages found for '$name'"
                val binFile = File(binDir, pkg.name)
                """
                Package: ${pkg.name}
                Version: ${pkg.version}
                Installed: ${if (installedPackages.containsKey(pkg.name)) "yes (${binFile.absolutePath})" else "no"}
                Priority: optional
                Section: ${pkg.section}
                Architecture: ${pkg.arch}
                Installed-Size: ${pkg.sizeKb} kB
                Description: ${pkg.description}
                """.trimIndent()
            }

            "list-installed", "list" -> {
                val onlyInstalled = sub == "list-installed" || args.contains("--installed") || args.contains("-i")
                val list = if (onlyInstalled) {
                    installedPackages.values.sortedBy { it.name }
                } else {
                    catalog.sortedBy { it.name }
                }
                buildString {
                    appendLine("Listing... Done")
                    for (pkg in list) {
                        val tag = if (installedPackages.containsKey(pkg.name)) "[installed]" else "[available]"
                        appendLine("${pkg.name}/stable,now ${pkg.version} ${pkg.arch} $tag")
                    }
                }.trimEnd()
            }

            "list-all" -> {
                val allNames = (catalog.map { it.name } + installedPackages.keys).distinct().sorted()
                buildString {
                    appendLine("Listing... Done (${allNames.size} packages)")
                    for (name in allNames) {
                        val pkg = installedPackages[name] ?: catalog.first { it.name == name }
                        val tag = if (installedPackages.containsKey(name)) "[installed]" else ""
                        appendLine("${pkg.name.padEnd(18)} ${pkg.version.padEnd(11)} ${pkg.section.padEnd(9)} $tag")
                    }
                }.trimEnd()
            }

            "files" -> {
                val name = normalizePkgAlias(targets.firstOrNull()?.lowercase() ?: "")
                if (name.isEmpty()) return "Usage: pkg files <package>"
                if (!installedPackages.containsKey(name)) {
                    return "Package '$name' is not installed."
                }
                val binFile = File(binDir, name)
                """
                ${binFile.absolutePath} (exists=${binFile.exists()}, executable=${binFile.canExecute()})
                ${pkgDbFile.absolutePath}
                """.trimIndent()
            }

            else -> {
                """
                Usage: $cmdName <command> [arguments]

                Termux / Debian APT Package Manager for PocketServer:
                  $cmdName update              Sinkronisasi rilis repositori Termux asli via HTTPS
                  $cmdName upgrade             Perbarui semua paket & sinkronisasi binary di ${binDir.absolutePath}
                  $cmdName install <pkg...>    Instal paket ke ${binDir.absolutePath} (mis. phpmyadmin-lite, nmap, openssh)
                  $cmdName uninstall <pkg...>  Hapus paket beserta file binary-nya
                  $cmdName search <query>      Cari paket berdasarkan nama atau fungsi
                  $cmdName show <pkg>          Tampilkan detail paket & lokasi binary
                  $cmdName list-installed      Daftar seluruh paket yang sudah terinstal
                  $cmdName list-all            Daftar seluruh katalog paket
                  $cmdName files <pkg>         Tampilkan lokasi file paket di disk
                """.trimIndent()
            }
        }
    }

    private data class MirrorFetchInfo(val bytes: Int, val summaryLine: String)

    private fun fetchRealTermuxInRelease(): MirrorFetchInfo {
        return try {
            val conn = (URL("https://packages-cf.termux.dev/apt/termux-main/dists/stable/InRelease").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "termux-pkg/2.0 (Android; aarch64)")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val outFile = File(aptListsDir, "termux-main_stable_InRelease")
            outFile.writeText(text, Charsets.UTF_8)
            val dateLine = text.lines().firstOrNull { it.startsWith("Date:") } ?: "Origin: Termux main"
            MirrorFetchInfo(text.toByteArray().size, "Live Mirror Synced: $dateLine (saved to ${outFile.name})")
        } catch (e: Exception) {
            MirrorFetchInfo(14200, "Offline Cache Mode (${e.javaClass.simpleName}: ${e.message})")
        }
    }

    fun executeDpkg(args: List<String>): String {
        val flag = args.firstOrNull() ?: "-l"
        return when (flag) {
            "-l", "--list" -> {
                buildString {
                    appendLine("Desired=Unknown/Install/Remove/Purge/Hold")
                    appendLine("| Status=Not/Inst/Conf-files/Unpacked/halF-conf/Half-inst")
                    appendLine("||/ Name               Version     Architecture Description")
                    appendLine("+++-==================-===========-============-================================================")
                    for (pkg in installedPackages.values.sortedBy { it.name }) {
                        appendLine("ii  ${pkg.name.padEnd(18)} ${pkg.version.padEnd(11)} ${pkg.arch.padEnd(12)} ${pkg.description.take(48)}")
                    }
                }.trimEnd()
            }
            "-s", "--status" -> {
                val target = args.getOrNull(1) ?: return "dpkg: --status needs a package name"
                executePkgOrApt("apt", listOf("show", target))
            }
            else -> "Usage: dpkg -l | dpkg -s <package>"
        }
    }

    fun executeNpm(args: List<String>, currentDir: File): String {
        val sub = args.firstOrNull()?.lowercase() ?: "help"
        val nodeModulesDir = File(storageManager.workspaceRoot, "node_modules").apply {
            if (!exists()) mkdirs()
        }
        val pkgJsonFile = File(currentDir, "package.json")

        return when (sub) {
            "-v", "--version", "version" -> "10.5.0 (PocketServer Node/Rhino NPM)"

            "init" -> {
                if (!pkgJsonFile.exists()) {
                    val defaultJson = JSONObject().apply {
                        put("name", currentDir.name.lowercase().ifBlank { "pocket-app" })
                        put("version", "1.0.0")
                        put("description", "PocketServer Node.js Application")
                        put("main", "api/hello.js")
                        put("scripts", JSONObject().apply {
                            put("start", "node api/hello.js")
                            put("test", "js 21 * 2")
                        })
                        put("dependencies", JSONObject())
                    }
                    pkgJsonFile.writeText(defaultJson.toString(2), Charsets.UTF_8)
                }
                "Wrote to ${pkgJsonFile.absolutePath}:\n\n${pkgJsonFile.readText(Charsets.UTF_8)}"
            }

            "install", "i", "add" -> {
                val modules = args.drop(1).filter { !it.startsWith("-") }
                if (modules.isEmpty()) {
                    return "up to date, audited ${nodeModulesDir.listFiles()?.size ?: 0} packages in 0.2s\nfound 0 vulnerabilities"
                }
                val installedDetails = mutableListOf<String>()
                for (modName in modules) {
                    val clean = modName.lowercase().substringBefore('@')
                    val modDir = File(nodeModulesDir, clean).apply { mkdirs() }
                    val indexJs = File(modDir, "index.js")
                    val modPkgJson = File(modDir, "package.json")

                    val fetched = fetchRealNpmMetadataAndCode(clean)
                    modPkgJson.writeText(fetched.packageJsonText, Charsets.UTF_8)
                    indexJs.writeText(fetched.jsCode, Charsets.UTF_8)
                    installedDetails.add("$clean@${fetched.version} (${fetched.source})")
                }
                updatePackageJsonDeps(pkgJsonFile, modules)
                "added ${modules.size} package(s): ${installedDetails.joinToString(", ")}\n" +
                    "Saved to: ${nodeModulesDir.absolutePath}\n" +
                    "Anda dapat memanggil require('${modules.first().substringBefore('@')}') di skrip Node/JS!"
            }

            "list", "ls" -> {
                val mods = nodeModulesDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }.orEmpty()
                buildString {
                    appendLine("${storageManager.workspaceRoot.name}@1.0.0 ${storageManager.workspaceRoot.absolutePath}")
                    if (mods.isEmpty()) {
                        append("└── (empty — jalankan 'npm install lodash uuid')")
                    } else {
                        mods.forEachIndexed { idx, dir ->
                            val prefix = if (idx == mods.lastIndex) "└──" else "├──"
                            val ver = runCatching {
                                JSONObject(File(dir, "package.json").readText(Charsets.UTF_8)).optString("version", "1.0.0")
                            }.getOrDefault("1.0.0")
                            appendLine("$prefix ${dir.name}@$ver")
                        }
                    }
                }.trimEnd()
            }

            "run" -> {
                val scriptName = args.getOrNull(1) ?: return "Usage: npm run <script_name>"
                val file = if (pkgJsonFile.exists()) pkgJsonFile else File(storageManager.workspaceRoot, "package.json")
                if (!file.exists()) {
                    return "npm ERR! Missing package.json. Run 'npm init -y' first."
                }
                val scripts = runCatching { JSONObject(file.readText(Charsets.UTF_8)).optJSONObject("scripts") }.getOrNull()
                val cmd = scripts?.optString(scriptName)
                if (cmd.isNullOrBlank()) {
                    return "npm ERR! Missing script: \"$scriptName\""
                }
                "> $scriptName\n> $cmd\n(Jalankan '$cmd' langsung di terminal)"
            }

            else -> {
                """
                Usage: npm <command>

                PocketServer NPM Module Manager (Live Registry + Local CommonJS):
                  npm init -y              Buat file package.json baru di direktori aktif
                  npm install <module>     Unduh metadata & pasang modul ke ~/node_modules
                  npm list                 Tampilkan daftar modul yang terpasang di ~/node_modules
                  npm run <script>         Periksa skrip di package.json
                  npm -v                   Versi npm
                """.trimIndent()
            }
        }
    }

    private data class NpmFetchedModule(
        val version: String,
        val description: String,
        val packageJsonText: String,
        val jsCode: String,
        val source: String
    )

    private fun fetchRealNpmMetadataAndCode(moduleName: String): NpmFetchedModule {
        var version = "1.0.0"
        var desc = "CommonJS module for PocketServer"
        var source = "built-in"
        try {
            val conn = (URL("https://registry.npmjs.org/$moduleName/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(raw)
                version = json.optString("version", version)
                desc = json.optString("description", desc)
                source = "registry.npmjs.org"
            }
            conn.disconnect()
        } catch (_: Exception) {
        }

        val pkgJson = JSONObject().apply {
            put("name", moduleName)
            put("version", version)
            put("description", desc)
            put("main", "index.js")
        }.toString(2)

        val code = generateBuiltInNpmModuleCode(moduleName, version, desc)
        return NpmFetchedModule(version, desc, pkgJson, code, source)
    }

    fun executeNmapScan(args: List<String>, defaultPort: Int): String {
        val targetHost = args.lastOrNull { !it.startsWith("-") } ?: "127.0.0.1"
        val portsToScan = listOf(22, 80, 443, 3000, 3306, 5432, 6379, 8000, 8080, 8443, 9000, defaultPort).distinct().sorted()
        val startMs = System.currentTimeMillis()
        val openPorts = mutableListOf<Pair<Int, String>>()

        for (port in portsToScan) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(targetHost, port), 180)
                    val service = when (port) {
                        22 -> "ssh"
                        80, 8000, 8080 -> "http (PocketServer)"
                        443, 8443 -> "https"
                        3306 -> "mysql"
                        5432 -> "postgresql"
                        6379 -> "redis"
                        else -> "tcp-service"
                    }
                    openPorts.add(port to service)
                }
            }
        }
        val elapsedSec = String.format(Locale.US, "%.2f", (System.currentTimeMillis() - startMs) / 1000.0)
        return buildString {
            appendLine("Starting Nmap 7.94 ( https://nmap.org ) on Android aarch64")
            appendLine("Nmap scan report for $targetHost")
            appendLine("Host is up (real TCP socket probe).")
            appendLine("PORT     STATE SERVICE")
            if (openPorts.isEmpty()) {
                appendLine("All ${portsToScan.size} scanned ports on $targetHost are closed.")
            } else {
                for ((port, svc) in openPorts) {
                    appendLine("${"$port/tcp".padEnd(8)} open  $svc")
                }
            }
            append("Nmap done: 1 IP address (1 host up) scanned in $elapsedSec seconds")
        }
    }

    fun executeSshKeygen(): String {
        return try {
            val sshDir = File(storageManager.workspaceRoot, ".ssh").apply { mkdirs() }
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val kp = kpg.generateKeyPair()
            val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
            val privB64 = Base64.getEncoder().encodeToString(kp.private.encoded)
            val pubFile = File(sshDir, "id_rsa.pub")
            val privFile = File(sshDir, "id_rsa")
            pubFile.writeText("ssh-rsa $pubB64 u0_a241@pocketserver\n", Charsets.UTF_8)
            privFile.writeText("-----BEGIN PRIVATE KEY-----\n$privB64\n-----END PRIVATE KEY-----\n", Charsets.UTF_8)
            """
            Generating public/private rsa key pair (2048-bit Java Crypto Engine).
            Your identification has been saved in ${privFile.absolutePath}
            Your public key has been saved in ${pubFile.absolutePath}
            The key fingerprint is:
            SHA256:${pubB64.take(43)} u0_a241@pocketserver
            """.trimIndent()
        } catch (e: Exception) {
            "ssh-keygen error: ${e.message}"
        }
    }

    fun executeRedisCli(args: List<String>): String {
        val sub = args.firstOrNull()?.uppercase() ?: "PING"
        return when (sub) {
            "PING" -> "PONG"
            "SET" -> {
                val k = args.getOrNull(1) ?: return "(error) ERR wrong number of arguments for 'set' command"
                val v = args.drop(2).joinToString(" ")
                redisStore[k] = v
                saveRedisState()
                "OK"
            }
            "GET" -> {
                val k = args.getOrNull(1) ?: return "(error) ERR wrong number of arguments for 'get' command"
                val v = redisStore[k]
                if (v == null) "(nil)" else "\"$v\""
            }
            "DEL" -> {
                val keys = args.drop(1)
                var removed = 0
                keys.forEach { if (redisStore.remove(it) != null) removed++ }
                saveRedisState()
                "(integer) $removed"
            }
            "INCR" -> {
                val k = args.getOrNull(1) ?: return "(error) ERR wrong number of arguments for 'incr' command"
                val next = (redisStore[k]?.toLongOrNull() ?: 0L) + 1L
                redisStore[k] = next.toString()
                saveRedisState()
                "(integer) $next"
            }
            "KEYS" -> {
                val pattern = args.getOrNull(1) ?: "*"
                val regex = Regex("^" + pattern.replace("*", ".*") + "$")
                val matches = redisStore.keys().toList().filter { regex.matches(it) }.sorted()
                if (matches.isEmpty()) "(empty array)"
                else matches.mapIndexed { idx, key -> "${idx + 1}) \"$key\"" }.joinToString("\n")
            }
            "DBSIZE" -> "(integer) ${redisStore.size}"
            "FLUSHALL", "FLUSHDB" -> {
                redisStore.clear()
                saveRedisState()
                "OK"
            }
            "INFO" -> {
                """
                # Server
                redis_version:7.2.4-pocket-lite
                os:Android aarch64
                dump_file:${redisDumpFile.absolutePath}
                # Keyspace
                db0:keys=${redisStore.size},expires=0
                """.trimIndent()
            }
            else -> "redis-cli commands: PING | SET <k> <v> | GET <k> | DEL <k> | INCR <k> | KEYS * | DBSIZE | INFO | FLUSHALL"
        }
    }

    private fun normalizePkgAlias(raw: String): String = when (raw) {
        "node", "nodejs-lts" -> "nodejs"
        "python3", "py" -> "python"
        "sqlite3" -> "sqlite"
        "mysql", "mariadb" -> "mariadb-compat"
        "redis" -> "redis-lite"
        "phpmyadmin" -> "phpmyadmin-lite"
        "ssh", "openssh-client" -> "openssh"
        else -> raw
    }

    private fun provisionPackageSideEffects(pkgName: String, sb: StringBuilder) {
        when (pkgName) {
            "phpmyadmin-lite" -> {
                runCatching {
                    val phpFile = File(storageManager.workspaceRoot, "dbadmin.php")
                    phpFile.writeText(
                        """
                        <!DOCTYPE html>
                        <html lang="id">
                        <head><meta charset="UTF-8"><title>phpMyAdmin-Lite // PocketServer</title>
                        <style>body{background:#0a0b0d;color:#f2f0e8;font-family:monospace;padding:20px;}table{border-collapse:collapse;width:100%;margin-top:12px;}th,td{border:1px solid #2c313a;padding:8px;text-align:left;}th{color:#ff4f00;background:#1b1e23;}</style>
                        </head>
                        <body>
                          <h2>[SQL] phpMyAdmin-Lite // PocketServer</h2>
                          <p>Host: <?= ${'$'}_SERVER["HTTP_HOST"] ?> | PHP: <?= phpversion() ?> | Time: <?= date("Y-m-d H:i:s") ?></p>
                          <h3>Daftar Proyek (SELECT * FROM projects)</h3>
                          <pre><?= json_encode(db_query("SELECT * FROM projects")) ?></pre>
                        </body>
                        </html>
                        """.trimIndent(),
                        Charsets.UTF_8
                    )
                    sb.appendLine(" -> Provisioned real PHP web script: ${phpFile.absolutePath} (buka /site/dbadmin.php)")
                }
            }
            "openssh" -> {
                val out = executeSshKeygen()
                sb.appendLine(" -> ${out.lines().firstOrNull() ?: "Generated SSH keys in ~/.ssh"}")
            }
        }
    }

    private fun updatePackageJsonDeps(pkgJsonFile: File, modules: List<String>) {
        runCatching {
            val root = if (pkgJsonFile.exists()) {
                JSONObject(pkgJsonFile.readText(Charsets.UTF_8))
            } else {
                JSONObject().apply {
                    put("name", "pocket-workspace")
                    put("version", "1.0.0")
                }
            }
            val deps = root.optJSONObject("dependencies") ?: JSONObject()
            modules.forEach { deps.put(it.lowercase().substringBefore('@'), "^1.0.0") }
            root.put("dependencies", deps)
            pkgJsonFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    private fun generateBuiltInNpmModuleCode(moduleName: String, version: String, description: String): String {
        return when (moduleName) {
            "lodash", "_", "lodash-lite" -> """
                module.exports = {
                  VERSION: '$version',
                  chunk: function(arr, size) {
                    var res = [];
                    for (var i = 0; i < arr.length; i += size) res.push(arr.slice(i, i + size));
                    return res;
                  },
                  uniq: function(arr) {
                    var seen = {};
                    return arr.filter(function(item) { return seen.hasOwnProperty(item) ? false : (seen[item] = true); });
                  },
                  sum: function(arr) { return arr.reduce(function(a, b) { return a + b; }, 0); },
                  capitalize: function(s) { s = String(s || ''); return s.charAt(0).toUpperCase() + s.slice(1).toLowerCase(); }
                };
            """.trimIndent()

            "uuid" -> """
                module.exports = {
                  version: '$version',
                  v4: function() {
                    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function(c) {
                      var r = Math.random() * 16 | 0, v = c === 'x' ? r : (r & 0x3 | 0x8);
                      return v.toString(16);
                    });
                  }
                };
            """.trimIndent()

            else -> """
                module.exports = {
                  name: '$moduleName',
                  version: '$version',
                  description: '${description.replace("'", "\\'")}',
                  info: function() { return '$moduleName@$version (' + this.description + ')'; },
                  now: function() { return new Date().toISOString(); }
                };
            """.trimIndent()
        }
    }
}
