package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScriptRuntimeEngine(
    private val storageManager: DeviceStorageManager,
    private val sqlEngine: SqlEngine
) {
    companion object {
        private val PHP_BLOCK_REGEX = Regex(
            "<\\?(?:php|=)(.*?)\\?>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val PHP_ARRAY_ACCESS_REGEX = Regex(
            "^\\$([a-zA-Z_][a-zA-Z0-9_]*)\\[[\"']?([^\"'\\]]+)[\"']?\\]$"
        )
        private val PHP_FN_CALL_REGEX = Regex(
            "^([a-zA-Z_][a-zA-Z0-9_]*)\\((.*)\\)$",
            RegexOption.DOT_MATCHES_ALL
        )
    }

    fun executeJavaScript(
        code: String,
        scriptName: String = "script.js",
        requestMethod: String = "CLI",
        requestPath: String = "/",
        queryParams: Map<String, String> = emptyMap(),
        requestBody: String = ""
    ): ScriptExecutionResult {
        val start = System.currentTimeMillis()
        val stdout = StringBuilder()
        var responseStatus = 200
        var responseContentType = "text/plain; charset=utf-8"
        var explicitResponseBody: String? = null

        val rhino = Context.enter()
        return try {
            rhino.optimizationLevel = -1 // Required on Android JVM (no bytecode generation)
            rhino.languageVersion = Context.VERSION_ES6
            val scope = rhino.initStandardObjects()

            val consoleBridge = ConsoleBridge(stdout)
            val fsBridge = FsBridge(storageManager)
            val dbBridge = DbBridge(sqlEngine)
            val processBridge = ProcessBridge(storageManager.workspaceRoot.absolutePath)

            val queryJson = JSONObject(queryParams).toString()
            val reqJson = JSONObject().apply {
                put("method", requestMethod)
                put("path", requestPath)
                put("body", requestBody)
            }.toString()

            val resBridge = ResponseBridge(
                onSend = { body, status, mime ->
                    explicitResponseBody = body
                    responseStatus = status
                    responseContentType = mime
                }
            )

            ScriptableObject.putProperty(scope, "_consoleBridge", Context.javaToJS(consoleBridge, scope))
            ScriptableObject.putProperty(scope, "_fsBridge", Context.javaToJS(fsBridge, scope))
            ScriptableObject.putProperty(scope, "_dbBridge", Context.javaToJS(dbBridge, scope))
            ScriptableObject.putProperty(scope, "_processBridge", Context.javaToJS(processBridge, scope))
            ScriptableObject.putProperty(scope, "_resBridge", Context.javaToJS(resBridge, scope))

            val prelude = """
                var console = {
                  log: function() { _consoleBridge.log(Array.prototype.slice.call(arguments).map(function(a){ return typeof a === 'object' ? JSON.stringify(a) : String(a); }).join(' ')); },
                  info: function() { _consoleBridge.log(Array.prototype.slice.call(arguments).map(function(a){ return typeof a === 'object' ? JSON.stringify(a) : String(a); }).join(' ')); },
                  warn: function() { _consoleBridge.log('[WARN] ' + Array.prototype.slice.call(arguments).join(' ')); },
                  error: function() { _consoleBridge.log('[ERR] ' + Array.prototype.slice.call(arguments).join(' ')); }
                };
                var fs = {
                  readFileSync: function(p) { return String(_fsBridge.readFileSync(String(p))); },
                  writeFileSync: function(p, c) { _fsBridge.writeFileSync(String(p), String(c)); },
                  existsSync: function(p) { return Boolean(_fsBridge.existsSync(String(p))); },
                  readdirSync: function(p) { return JSON.parse(String(_fsBridge.readdirSync(p ? String(p) : ''))); }
                };
                var db = {
                  query: function(sql) { return JSON.parse(String(_dbBridge.queryJson(String(sql)))); },
                  execute: function(sql) { return JSON.parse(String(_dbBridge.executeJson(String(sql)))); }
                };
                var process = {
                  platform: 'android',
                  arch: 'arm64',
                  version: 'v20-rhino-embedded',
                  cwd: function() { return String(_processBridge.cwd()); },
                  env: { NODE_ENV: 'production', HOST: '0.0.0.0' }
                };
                var req = JSON.parse(${JSONObject.quote(reqJson)});
                req.query = JSON.parse(${JSONObject.quote(queryJson)});
                var res = {
                  status: function(code) { _resBridge.setStatus(Number(code)); return res; },
                  send: function(text) { _resBridge.sendText(typeof text === 'object' ? JSON.stringify(text, null, 2) : String(text)); },
                  json: function(obj) { _resBridge.sendJson(JSON.stringify(obj, null, 2)); },
                  html: function(markup) { _resBridge.sendHtml(String(markup)); }
                };
                var require = function(modName) {
                  var m = String(modName || '').trim();
                  if (m === 'fs') return fs;
                  if (m === 'db' || m === 'sqlite3' || m === 'mysql') return db;
                  if (m === 'process') return process;
                  if (m === 'os') return { platform: function(){ return 'android'; }, arch: function(){ return 'arm64'; } };
                  if (m === 'path') return { join: function(){ return Array.prototype.slice.call(arguments).join('/').replace(/\/+/g, '/'); } };
                  var candidates = ['node_modules/' + m + '/index.js', m, m + '.js'];
                  for (var i = 0; i < candidates.length; i++) {
                    if (fs.existsSync(candidates[i])) {
                      var src = fs.readFileSync(candidates[i]);
                      var module = { exports: {} };
                      var exports = module.exports;
                      (new Function('module', 'exports', 'require', 'fs', 'db', 'console', src))(module, exports, require, fs, db, console);
                      return module.exports;
                    }
                  }
                  throw new Error("Cannot find module '" + m + "' (run 'npm install " + m + "' in terminal)");
                };
            """.trimIndent()

            rhino.evaluateString(scope, prelude, "prelude.js", 1, null)
            val evaluated = rhino.evaluateString(scope, code, scriptName, 1, null)

            val output = when {
                explicitResponseBody != null -> explicitResponseBody!!
                stdout.isNotEmpty() -> stdout.toString().trimEnd()
                evaluated != null && evaluated != Context.getUndefinedValue() -> Context.toString(evaluated)
                else -> "(skrip selesai tanpa output)"
            }

            ScriptExecutionResult(
                success = true,
                output = output,
                durationMs = System.currentTimeMillis() - start,
                statusCode = responseStatus,
                contentType = responseContentType
            )
        } catch (e: Exception) {
            ScriptExecutionResult(
                success = false,
                output = stdout.toString(),
                error = e.message ?: "JS Runtime Error",
                durationMs = System.currentTimeMillis() - start,
                statusCode = 500,
                contentType = "text/plain; charset=utf-8"
            )
        } finally {
            Context.exit()
        }
    }

    fun executePhpTemplate(
        source: String,
        queryParams: Map<String, String> = emptyMap(),
        postParams: Map<String, String> = emptyMap(),
        remoteAddr: String = "127.0.0.1",
        requestMethod: String = "GET",
        httpHost: String = "localhost"
    ): ScriptExecutionResult {
        val start = System.currentTimeMillis()
        val vars = mutableMapOf<String, Any?>()
        vars["_GET"] = queryParams
        vars["_POST"] = postParams
        vars["_SERVER"] = mapOf(
            "REMOTE_ADDR" to remoteAddr,
            "REQUEST_METHOD" to requestMethod,
            "HTTP_HOST" to httpHost,
            "SERVER_SOFTWARE" to "PocketServer/1.0 (Android)"
        )

        return try {
            val rendered = StringBuilder()
            var lastIndex = 0
            for (match in PHP_BLOCK_REGEX.findAll(source)) {
                rendered.append(source.substring(lastIndex, match.range.first))
                val isShortEcho = source.substring(match.range.first, match.range.first + 3) == "<?="
                val block = match.groupValues[1].trim()
                if (isShortEcho) {
                    rendered.append(stringifyPhpValue(evalPhpExpr(block, vars)))
                } else {
                    rendered.append(evalPhpStatements(block, vars))
                }
                lastIndex = match.range.last + 1
            }
            rendered.append(source.substring(lastIndex))

            ScriptExecutionResult(
                success = true,
                output = rendered.toString(),
                durationMs = System.currentTimeMillis() - start,
                statusCode = 200,
                contentType = "text/html; charset=utf-8"
            )
        } catch (e: Exception) {
            ScriptExecutionResult(
                success = false,
                output = "",
                error = "PHP Parse/Runtime Error: ${e.message}",
                durationMs = System.currentTimeMillis() - start,
                statusCode = 500,
                contentType = "text/plain; charset=utf-8"
            )
        }
    }

    private fun evalPhpStatements(block: String, vars: MutableMap<String, Any?>): String {
        val out = StringBuilder()
        val statements = splitPhpStatements(block)
        for (rawStmt in statements) {
            val stmt = rawStmt.trim()
            if (stmt.isEmpty() || stmt.startsWith("//") || stmt.startsWith("#")) continue
            when {
                stmt.startsWith("echo ", ignoreCase = true) -> {
                    val expr = stmt.substring(5).trim()
                    out.append(stringifyPhpValue(evalPhpExpr(expr, vars)))
                }
                stmt.startsWith("print ", ignoreCase = true) -> {
                    val expr = stmt.substring(6).trim()
                    out.append(stringifyPhpValue(evalPhpExpr(expr, vars)))
                }
                stmt.startsWith("$") && stmt.contains("=") -> {
                    val eqIdx = stmt.indexOf('=')
                    val varName = stmt.substring(1, eqIdx).trim()
                    val expr = stmt.substring(eqIdx + 1).trim()
                    vars[varName] = evalPhpExpr(expr, vars)
                }
            }
        }
        return out.toString()
    }

    private fun splitPhpStatements(block: String): List<String> {
        val list = mutableListOf<String>()
        val cur = StringBuilder()
        var inSingle = false
        var inDouble = false
        var prev = '\u0000'
        for (ch in block) {
            if (ch == '\'' && !inDouble && prev != '\\') inSingle = !inSingle
            else if (ch == '"' && !inSingle && prev != '\\') inDouble = !inDouble

            if (ch == ';' && !inSingle && !inDouble) {
                list.add(cur.toString())
                cur.clear()
            } else {
                cur.append(ch)
            }
            prev = ch
        }
        if (cur.isNotBlank()) list.add(cur.toString())
        return list
    }

    private fun evalPhpExpr(expr: String, vars: MutableMap<String, Any?>): Any? {
        val parts = splitConcatParts(expr.trim())
        if (parts.size > 1) {
            return parts.joinToString("") { stringifyPhpValue(evalSinglePhpToken(it.trim(), vars)) }
        }
        return evalSinglePhpToken(expr.trim(), vars)
    }

    private fun splitConcatParts(expr: String): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var inSingle = false
        var inDouble = false
        var parenDepth = 0
        var prev = '\u0000'
        for (ch in expr) {
            if (ch == '\'' && !inDouble && prev != '\\') inSingle = !inSingle
            else if (ch == '"' && !inSingle && prev != '\\') inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (ch == '(') parenDepth++
                else if (ch == ')' && parenDepth > 0) parenDepth--
            }
            if (ch == '.' && !inSingle && !inDouble && parenDepth == 0) {
                parts.add(cur.toString())
                cur.clear()
            } else {
                cur.append(ch)
            }
            prev = ch
        }
        parts.add(cur.toString())
        return parts
    }

    private fun evalSinglePhpToken(token: String, vars: MutableMap<String, Any?>): Any? {
        if ((token.startsWith("\"") && token.endsWith("\"")) ||
            (token.startsWith("'") && token.endsWith("'"))
        ) {
            return token.substring(1, token.length - 1)
        }
        token.toDoubleOrNull()?.let { return if (token.contains('.')) it else it.toLong() }
        if (token.equals("true", true)) return true
        if (token.equals("false", true)) return false
        if (token.equals("null", true)) return null

        // Array access like $_SERVER["REMOTE_ADDR"]
        val arrMatch = PHP_ARRAY_ACCESS_REGEX.matchEntire(token)
        if (arrMatch != null) {
            val map = vars[arrMatch.groupValues[1]] as? Map<*, *>
            return map?.get(arrMatch.groupValues[2]) ?: ""
        }

        if (token.startsWith("$")) {
            return vars[token.substring(1)] ?: ""
        }

        // Function calls
        val fnMatch = PHP_FN_CALL_REGEX.matchEntire(token)
        if (fnMatch != null) {
            val fnName = fnMatch.groupValues[1].lowercase()
            val argRaw = fnMatch.groupValues[2].trim()
            return when (fnName) {
                "phpversion" -> "8.2-pocket-lite"
                "date" -> {
                    val fmt = stringifyPhpValue(evalPhpExpr(argRaw, vars))
                        .replace("Y", "yyyy")
                        .replace("m", "MM")
                        .replace("d", "dd")
                        .replace("H", "HH")
                        .replace("i", "mm")
                        .replace("s", "ss")
                    SimpleDateFormat(fmt.ifBlank { "yyyy-MM-dd HH:mm:ss" }, Locale.getDefault()).format(Date())
                }
                "strlen" -> stringifyPhpValue(evalPhpExpr(argRaw, vars)).length
                "strtoupper" -> stringifyPhpValue(evalPhpExpr(argRaw, vars)).uppercase()
                "strtolower" -> stringifyPhpValue(evalPhpExpr(argRaw, vars)).lowercase()
                "count" -> {
                    val v = evalPhpExpr(argRaw, vars)
                    when (v) {
                        is Collection<*> -> v.size
                        is Map<*, *> -> v.size
                        else -> 0
                    }
                }
                "mysqli_query", "db_query" -> {
                    val sql = stringifyPhpValue(evalPhpExpr(argRaw, vars))
                    sqlEngine.queryToMaps(sql)
                }
                "json_encode" -> {
                    val v = evalPhpExpr(argRaw, vars)
                    toJsonValue(v).toString()
                }
                else -> "[$fnName()]"
            }
        }
        return token
    }

    private fun toJsonValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is List<*> -> JSONArray().apply { value.forEach { put(toJsonValue(it)) } }
            is Map<*, *> -> JSONObject().apply { value.forEach { (k, v) -> put(k.toString(), toJsonValue(v)) } }
            else -> value
        }
    }

    private fun stringifyPhpValue(v: Any?): String {
        return when (v) {
            null -> ""
            is List<*>, is Map<*, *> -> toJsonValue(v).toString()
            else -> v.toString()
        }
    }

    class ConsoleBridge(private val out: StringBuilder) {
        fun log(msg: String) {
            out.appendLine(msg)
        }
    }

    class ProcessBridge(private val cwdPath: String) {
        fun cwd(): String = cwdPath
    }

    class FsBridge(private val storage: DeviceStorageManager) {
        fun readFileSync(path: String): String =
            storage.readTextFile(StorageRootMode.WORKSPACE, path).getOrThrow()

        fun writeFileSync(path: String, content: String) {
            storage.writeTextFile(StorageRootMode.WORKSPACE, path, content).getOrThrow()
        }

        fun existsSync(path: String): Boolean {
            return runCatching {
                storage.resolveSafePath(StorageRootMode.WORKSPACE, path).exists()
            }.getOrDefault(false)
        }

        fun readdirSync(path: String): String {
            val nodes = storage.listFiles(StorageRootMode.WORKSPACE, path).getOrThrow().second
            val arr = JSONArray()
            nodes.forEach { arr.put(it.name) }
            return arr.toString()
        }
    }

    class DbBridge(private val sqlEngine: SqlEngine) {
        fun queryJson(sql: String): String {
            val maps = sqlEngine.queryToMaps(sql)
            val arr = JSONArray()
            maps.forEach { map ->
                val obj = JSONObject()
                map.forEach { (k, v) -> obj.put(k, v) }
                arr.put(obj)
            }
            return arr.toString()
        }

        fun executeJson(sql: String): String {
            val res = sqlEngine.executeQuery(sql)
            return JSONObject().apply {
                put("success", res.success)
                put("affectedRows", res.affectedRows)
                put("message", res.message)
                put("error", res.error ?: JSONObject.NULL)
            }.toString()
        }
    }

    class ResponseBridge(
        private val onSend: (String, Int, String) -> Unit
    ) {
        private var statusCode = 200

        fun setStatus(code: Int) {
            statusCode = code
        }

        fun sendText(body: String) {
            onSend(body, statusCode, "text/plain; charset=utf-8")
        }

        fun sendJson(body: String) {
            onSend(body, statusCode, "application/json; charset=utf-8")
        }

        fun sendHtml(body: String) {
            onSend(body, statusCode, "text/html; charset=utf-8")
        }
    }
}
