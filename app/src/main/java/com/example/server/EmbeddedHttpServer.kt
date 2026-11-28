package com.example.server

import com.example.data.DeviceStorageManager
import com.example.data.LogCategory
import com.example.data.LogEntry
import com.example.data.RamBoostReport
import com.example.data.ScriptRuntimeEngine
import com.example.data.ServerConfig
import com.example.data.ServerRuntimeSnapshot
import com.example.data.SqlEngine
import com.example.data.StorageRootMode
import com.example.data.SystemMetrics
import com.example.data.TerminalEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream

class EmbeddedHttpServer(
    private val port: Int,
    private val storageManager: DeviceStorageManager,
    private val sqlEngine: SqlEngine,
    private val scriptEngine: ScriptRuntimeEngine,
    private val terminalEngine: TerminalEngine,
    private val getConfig: () -> ServerConfig,
    private val getSnapshot: () -> ServerRuntimeSnapshot,
    private val getMetrics: () -> SystemMetrics,
    private val getRecentLogs: () -> List<LogEntry>,
    private val logStream: SharedFlow<LogEntry>,
    private val onLog: (LogCategory, String) -> Unit,
    private val onRequestIncrement: () -> Unit,
    private val onActiveConnectionDelta: (Int) -> Unit,
    private val onRequestRestart: () -> Unit,
    private val onRequestRamBoost: (String) -> RamBoostReport
) {
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private val activeConnections = AtomicInteger(0)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun start() {
        val srvScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(16))
        scope = srvScope
        val socket = ServerSocket(port, 64, InetAddress.getByName("0.0.0.0"))
        socket.reuseAddress = true
        serverSocket = socket

        acceptJob = srvScope.launch {
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch {
                        handleClient(client)
                    }
                } catch (_: Exception) {
                    if (socket.isClosed) break
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        scope?.cancel()
        scope = null
    }

    private suspend fun handleClient(socket: Socket) {
        activeConnections.incrementAndGet()
        onActiveConnectionDelta(1)
        try {
            socket.soTimeout = 15_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream(), 8192)
            val output = BufferedOutputStream(socket.getOutputStream(), 8192)

            val request = parseHttpRequest(input) ?: return
            val acceptsGzip = request.headers["accept-encoding"]?.contains("gzip", ignoreCase = true) == true
            val remoteIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
            onRequestIncrement()

            if (request.method == "OPTIONS") {
                writeResponse(output, 204, "text/plain", ByteArray(0), acceptsGzip = false)
                return
            }

            if (request.path != "/api/admin/logs/stream" && request.path != "/api/admin/status") {
                onLog(LogCategory.HTTP, "${request.method} ${request.path} ($remoteIp)")
            }

            val config = getConfig()
            if (request.path.startsWith("/api/admin/") && config.pinEnabled) {
                val suppliedPin = request.headers["x-server-pin"] ?: request.query["pin"] ?: ""
                if (suppliedPin != config.accessPin) {
                    val err = JSONObject().put("error", "PIN tidak valid atau kosong").toString()
                    writeJson(output, 401, err, acceptsGzip)
                    return
                }
            }

            when {
                request.path == "/" || request.path == "/dashboard" || request.path == "/dashboard/" -> {
                    if (acceptsGzip) {
                        writeResponse(
                            output = output,
                            status = 200,
                            contentType = "text/html; charset=utf-8",
                            body = WebDashboardAssets.dashboardHtmlGzipBytes,
                            acceptsGzip = false,
                            alreadyGzipped = true
                        )
                    } else {
                        writeResponse(
                            output = output,
                            status = 200,
                            contentType = "text/html; charset=utf-8",
                            body = WebDashboardAssets.dashboardHtmlBytes,
                            acceptsGzip = false
                        )
                    }
                }

                request.path == "/api/admin/logs/stream" -> {
                    handleSseStream(socket, output)
                }

                request.path == "/api/admin/status" -> {
                    val snap = getSnapshot()
                    val m = getMetrics()
                    val uptime = if (snap.startedAtMillis > 0) (System.currentTimeMillis() - snap.startedAtMillis) / 1000L else 0L
                    val json = JSONObject().apply {
                        put("state", snap.state.name)
                        put("port", snap.port)
                        put("primaryUrl", snap.primaryUrl)
                        put("lanAddresses", JSONArray(snap.lanAddresses))
                        put("uptimeSeconds", uptime)
                        put("totalRequests", snap.totalRequests)
                        put("activeConnections", snap.activeConnections)
                        put("metrics", JSONObject().apply {
                            put("cpuUsagePercent", m.cpuUsagePercent)
                            put("totalRamMb", m.totalRamMb)
                            put("usedRamMb", m.usedRamMb)
                            put("appHeapUsedMb", m.appHeapUsedMb)
                            put("appHeapMaxMb", m.appHeapMaxMb)
                            put("batteryPercent", m.batteryPercent)
                            put("batteryTempCelsius", m.batteryTempCelsius.toDouble())
                            put("chargingSource", m.chargingSource)
                        })
                        put("listeningPorts", JSONArray().apply {
                            snap.listeningPorts.forEach { p ->
                                put(JSONObject().apply {
                                    put("port", p.port)
                                    put("protocol", p.protocol)
                                    put("serviceName", p.serviceName)
                                    put("bindAddress", p.bindAddress)
                                })
                            }
                        })
                        put("ramGuard", JSONObject().apply {
                            put("autoEnabled", config.autoRamGuardEnabled)
                            put("thresholdPercent", config.ramThresholdPercent)
                            put("aggressiveKill", config.aggressiveThirdPartyKill)
                            val boost = snap.lastRamBoost
                            if (boost != null) {
                                put("lastBoost", JSONObject().apply {
                                    put("killedAppCount", boost.killedAppCount)
                                    put("freedRamMb", boost.freedRamMb)
                                    put("beforeRamPercent", boost.beforeRamPercent)
                                    put("afterRamPercent", boost.afterRamPercent)
                                    put("timestamp", boost.timestamp)
                                    put("triggerSource", boost.triggerSource)
                                })
                            } else {
                                put("lastBoost", JSONObject.NULL)
                            }
                        })
                    }
                    writeJson(output, 200, json.toString(), acceptsGzip)
                }

                request.path == "/api/admin/ram/boost" && request.method == "POST" -> {
                    val report = onRequestRamBoost("Web Dashboard")
                    val json = JSONObject().apply {
                        put("ok", true)
                        put("killedAppCount", report.killedAppCount)
                        put("freedRamMb", report.freedRamMb)
                        put("beforeRamPercent", report.beforeRamPercent)
                        put("afterRamPercent", report.afterRamPercent)
                        put("timestamp", report.timestamp)
                        put("triggerSource", report.triggerSource)
                    }
                    writeJson(output, 200, json.toString(), acceptsGzip)
                }

                request.path == "/api/admin/terminal" && request.method == "POST" -> {
                    val bodyJson = runCatching { JSONObject(request.body) }.getOrNull()
                    val cmd = bodyJson?.optString("command")?.trim().orEmpty()
                    val cwdBefore = terminalEngine.getDisplayPath()
                    onLog(LogCategory.CMD, "__PROMPT__:${cwdBefore}__CMD__:$cmd")
                    val res = terminalEngine.execute(cmd, getSnapshot())
                    if (res.output.isNotBlank()) {
                        onLog(res.category, res.output)
                    }
                    if (res.requestRestart) {
                        onRequestRestart()
                    }
                    val resp = JSONObject().apply {
                        put("output", res.output)
                        put("cwd", terminalEngine.getDisplayPath())
                        put("clearScreen", res.clearScreen)
                    }
                    writeJson(output, 200, resp.toString(), acceptsGzip)
                }

                request.path == "/api/admin/files" && request.method == "GET" -> {
                    val mode = parseRootMode(request.query["root"])
                    val dirPath = request.query["path"].orEmpty()
                    val result = storageManager.listFiles(mode, dirPath)
                    result.fold(
                        onSuccess = { (resolvedPath, items) ->
                            val json = JSONObject().apply {
                                put("currentPath", resolvedPath)
                                put("hasAllFilesAccess", storageManager.hasAllFilesAccess())
                                put("items", JSONArray().apply {
                                    items.forEach { f ->
                                        put(JSONObject().apply {
                                            put("name", f.name)
                                            put("relativePath", f.relativePath)
                                            put("isDirectory", f.isDirectory)
                                            put("sizeBytes", f.sizeBytes)
                                            put("extension", f.extension)
                                        })
                                    }
                                })
                            }
                            writeJson(output, 200, json.toString(), acceptsGzip)
                        },
                        onFailure = {
                            val json = JSONObject().apply {
                                put("currentPath", dirPath)
                                put("hasAllFilesAccess", storageManager.hasAllFilesAccess())
                                put("items", JSONArray())
                                put("error", it.message ?: "Gagal memuat direktori")
                            }
                            writeJson(output, 200, json.toString(), acceptsGzip)
                        }
                    )
                }

                request.path == "/api/admin/file" && request.method == "GET" -> {
                    val mode = parseRootMode(request.query["root"])
                    val filePath = request.query["path"].orEmpty()
                    storageManager.readTextFile(mode, filePath).fold(
                        onSuccess = { content ->
                            writeJson(output, 200, JSONObject().put("content", content).toString(), acceptsGzip)
                        },
                        onFailure = { err ->
                            writeJson(output, 200, JSONObject().put("error", err.message ?: "Gagal membaca file").toString(), acceptsGzip)
                        }
                    )
                }

                request.path == "/api/admin/file" && request.method == "POST" -> {
                    val bodyJson = runCatching { JSONObject(request.body) }.getOrNull() ?: JSONObject()
                    val mode = parseRootMode(bodyJson.optString("root"))
                    val path = bodyJson.optString("path")
                    val isDir = bodyJson.optBoolean("isDirectory", false)
                    val res = if (isDir) {
                        storageManager.createDirectory(mode, path).map { "Folder dibuat" }
                    } else {
                        storageManager.writeTextFile(mode, path, bodyJson.optString("content", "")).map { "File disimpan" }
                    }
                    res.fold(
                        onSuccess = { msg -> writeJson(output, 200, JSONObject().put("ok", true).put("message", msg).toString(), acceptsGzip) },
                        onFailure = { err -> writeJson(output, 400, JSONObject().put("error", err.message ?: "Gagal").toString(), acceptsGzip) }
                    )
                }

                request.path == "/api/admin/file" && request.method == "DELETE" -> {
                    val mode = parseRootMode(request.query["root"])
                    val path = request.query["path"].orEmpty()
                    storageManager.deleteItem(mode, path).fold(
                        onSuccess = { writeJson(output, 200, JSONObject().put("ok", true).toString(), acceptsGzip) },
                        onFailure = { err -> writeJson(output, 400, JSONObject().put("error", err.message ?: "Gagal hapus").toString(), acceptsGzip) }
                    )
                }

                request.path == "/api/admin/db/list" -> {
                    val dbs = sqlEngine.listDatabases()
                    val tables = sqlEngine.getTables()
                    val json = JSONObject().apply {
                        put("activeDatabase", sqlEngine.activeDbName)
                        put("databases", JSONArray(dbs))
                        put("tables", JSONArray().apply {
                            tables.forEach { t ->
                                put(JSONObject().apply {
                                    put("name", t.name)
                                    put("rowCount", t.rowCount)
                                })
                            }
                        })
                    }
                    writeJson(output, 200, json.toString(), acceptsGzip)
                }

                request.path == "/api/admin/db/create" && request.method == "POST" -> {
                    val name = runCatching { JSONObject(request.body).optString("name") }.getOrDefault("")
                    sqlEngine.createDatabase(name).fold(
                        onSuccess = { writeJson(output, 200, JSONObject().put("activeDatabase", it).toString(), acceptsGzip) },
                        onFailure = { writeJson(output, 400, JSONObject().put("error", it.message).toString(), acceptsGzip) }
                    )
                }

                request.path == "/api/admin/db/use" && request.method == "POST" -> {
                    val name = runCatching { JSONObject(request.body).optString("name") }.getOrDefault("")
                    sqlEngine.useDatabase(name).fold(
                        onSuccess = { writeJson(output, 200, JSONObject().put("activeDatabase", it).toString(), acceptsGzip) },
                        onFailure = { writeJson(output, 400, JSONObject().put("error", it.message).toString(), acceptsGzip) }
                    )
                }

                request.path == "/api/admin/db/query" && request.method == "POST" -> {
                    val sql = runCatching { JSONObject(request.body).optString("sql") }.getOrDefault("")
                    onLog(LogCategory.SQL, sql.replace("\n", " ").take(120))
                    val res = sqlEngine.executeQuery(sql)
                    val json = JSONObject().apply {
                        put("success", res.success)
                        put("columns", JSONArray(res.columns))
                        put("rows", JSONArray().apply {
                            res.rows.forEach { r -> put(JSONArray(r)) }
                        })
                        put("affectedRows", res.affectedRows)
                        put("executionTimeMs", res.executionTimeMs)
                        put("message", res.message)
                        put("error", res.error ?: JSONObject.NULL)
                    }
                    writeJson(output, 200, json.toString(), acceptsGzip)
                }

                request.path.startsWith("/site") -> {
                    handleSiteRequest(request, remoteIp, output, acceptsGzip)
                }

                else -> {
                    writeResponse(output, 404, "text/plain; charset=utf-8", "404 Not Found: ${request.path}".toByteArray(), acceptsGzip)
                }
            }
        } catch (_: Exception) {
            // Client disconnected or timeout
        } finally {
            activeConnections.decrementAndGet()
            onActiveConnectionDelta(-1)
            runCatching { socket.close() }
        }
    }

    private suspend fun handleSseStream(socket: Socket, output: OutputStream) {
        socket.soTimeout = 0
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Connection: keep-alive\r\n")
            append("Access-Control-Allow-Origin: *\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))

        // Send recent history first
        for (entry in getRecentLogs().takeLast(60)) {
            val payload = JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.timestamp)
                put("category", entry.category.name)
                put("message", entry.message)
            }.toString()
            output.write("data: $payload\n\n".toByteArray(Charsets.UTF_8))
        }
        output.flush()

        logStream.collect { entry ->
            val payload = JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.timestamp)
                put("category", entry.category.name)
                put("message", entry.message)
            }.toString()
            output.write("data: $payload\n\n".toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    private fun handleSiteRequest(request: ParsedRequest, remoteIp: String, output: OutputStream, acceptsGzip: Boolean) {
        val rel = request.path.removePrefix("/site").trimStart('/')
        val targetPath = if (rel.isEmpty()) "index.html" else rel
        val file = runCatching {
            val candidate = storageManager.resolveSafePath(StorageRootMode.WORKSPACE, targetPath)
            if (candidate.isDirectory) File(candidate, "index.html") else candidate
        }.getOrNull()

        if (file == null || !file.exists() || !file.isFile) {
            writeResponse(output, 404, "text/plain; charset=utf-8", "404 File Tidak Ditemukan: /$targetPath".toByteArray(), acceptsGzip)
            return
        }

        val ext = file.extension.lowercase()
        when {
            ext == "php" -> {
                val res = scriptEngine.executePhpTemplate(
                    source = file.readText(Charsets.UTF_8),
                    queryParams = request.query,
                    remoteAddr = remoteIp,
                    requestMethod = request.method,
                    httpHost = request.headers["host"] ?: "localhost:$port"
                )
                onLog(LogCategory.PHP, "Executed /site/$targetPath (${res.durationMs}ms)")
                val body = if (res.success) res.output else (res.error ?: "PHP Error")
                writeResponse(output, res.statusCode, res.contentType, body.toByteArray(Charsets.UTF_8), acceptsGzip)
            }

            ext == "js" && (targetPath.startsWith("api/") || request.query["run"] == "1") -> {
                val res = scriptEngine.executeJavaScript(
                    code = file.readText(Charsets.UTF_8),
                    scriptName = file.name,
                    requestMethod = request.method,
                    requestPath = request.path,
                    queryParams = request.query,
                    requestBody = request.body
                )
                onLog(LogCategory.JS, "Executed /site/$targetPath (${res.durationMs}ms)")
                val body = if (res.success) res.output else (res.error ?: "JS Error")
                writeResponse(output, res.statusCode, res.contentType, body.toByteArray(Charsets.UTF_8), acceptsGzip)
            }

            else -> {
                val mime = guessMimeType(ext)
                val isCompressibleText = mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") || mime.contains("svg")
                if (isCompressibleText && file.length() <= 512 * 1024) {
                    writeResponse(output, 200, mime, file.readBytes(), acceptsGzip)
                } else {
                    streamFileResponse(output, mime, file)
                }
            }
        }
    }

    private fun streamFileResponse(output: OutputStream, contentType: String, file: File) {
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        file.inputStream().use { fis ->
            val buf = ByteArray(8192)
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
            }
        }
        output.flush()
    }

    private fun parseRootMode(raw: String?): StorageRootMode {
        return if (raw.equals("device", ignoreCase = true)) StorageRootMode.DEVICE else StorageRootMode.WORKSPACE
    }

    private fun guessMimeType(ext: String): String = when (ext) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js", "mjs" -> "application/javascript; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "txt", "md", "log", "sql" -> "text/plain; charset=utf-8"
        else -> "application/octet-stream"
    }

    private fun writeJson(output: OutputStream, status: Int, json: String, acceptsGzip: Boolean = false) {
        writeResponse(output, status, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8), acceptsGzip)
    }

    private fun writeResponse(
        output: OutputStream,
        status: Int,
        contentType: String,
        body: ByteArray,
        acceptsGzip: Boolean = false,
        alreadyGzipped: Boolean = false
    ) {
        val statusText = when (status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            500 -> "Internal Server Error"
            else -> "OK"
        }
        val shouldCompress = !alreadyGzipped && acceptsGzip && body.size >= 512
        val finalBody = if (shouldCompress) {
            val bos = ByteArrayOutputStream(body.size / 2)
            GZIPOutputStream(bos).use { it.write(body) }
            bos.toByteArray()
        } else {
            body
        }
        val isGzip = alreadyGzipped || shouldCompress

        val header = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            if (isGzip) {
                append("Content-Encoding: gzip\r\n")
                append("Vary: Accept-Encoding\r\n")
            }
            append("Content-Length: ${finalBody.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: Content-Type, X-Server-Pin\r\n")
            append("Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        if (finalBody.isNotEmpty()) output.write(finalBody)
        output.flush()
    }

    private data class ParsedRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    private fun parseHttpRequest(input: BufferedInputStream): ParsedRequest? {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            when {
                state == 0 && b == '\r'.code -> state = 1
                state == 1 && b == '\n'.code -> state = 2
                state == 2 && b == '\r'.code -> state = 3
                state == 3 && b == '\n'.code -> break
                else -> state = 0
            }
            if (headerBytes.size() > 64 * 1024) return null
        }

        val headerStr = headerBytes.toString("UTF-8")
        val lines = headerStr.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return null
        if (requestLine.size < 2) return null

        val method = requestLine[0].uppercase()
        val rawTarget = requestLine[1]
        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryStr = if (qIdx >= 0) rawTarget.substring(qIdx + 1) else ""
        val query = parseQueryString(queryStr)

        val headers = mutableMapOf<String, String>()
        for (line in lines.drop(1)) {
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 4 * 1024 * 1024) ?: 0
        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val n = input.read(buf, readTotal, contentLength - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            String(buf, 0, readTotal, Charsets.UTF_8)
        } else ""

        return ParsedRequest(method, path, query, headers, bodyBytes)
    }

    private fun parseQueryString(qs: String): Map<String, String> {
        if (qs.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in qs.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }
}
