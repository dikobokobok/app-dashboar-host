package com.example.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

class SqlEngine(private val context: Context) {

    val dbDirectory: File = File(context.filesDir, "server_db").apply {
        if (!exists()) mkdirs()
    }

    @Volatile
    var activeDbName: String = "main.db"
        private set

    init {
        seedDefaultDatabase()
    }

    fun listDatabases(): List<String> {
        return dbDirectory.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".db") }
            ?.map { it.name }
            ?.sorted()
            ?: listOf("main.db")
    }

    fun createDatabase(name: String): Result<String> {
        return runCatching {
            val sanitized = name.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
            if (sanitized.isEmpty()) throw IllegalArgumentException("Nama database tidak valid")
            val finalName = if (sanitized.endsWith(".db")) sanitized else "$sanitized.db"
            val dbFile = File(dbDirectory, finalName)
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
                db.execSQL("PRAGMA user_version = 1;")
            }
            activeDbName = finalName
            finalName
        }
    }

    fun useDatabase(name: String): Result<String> {
        return runCatching {
            val finalName = if (name.endsWith(".db")) name else "$name.db"
            val dbFile = File(dbDirectory, finalName)
            if (!dbFile.exists()) throw IllegalArgumentException("Database '$finalName' tidak ditemukan")
            activeDbName = finalName
            finalName
        }
    }

    fun getTables(dbName: String = activeDbName): List<TableInfo> {
        val dbFile = File(dbDirectory, dbName)
        if (!dbFile.exists()) return emptyList()
        val result = mutableListOf<TableInfo>()
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val tableNames = mutableListOf<String>()
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' ORDER BY name",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tableNames.add(cursor.getString(0))
                }
            }
            for (table in tableNames) {
                var count = 0L
                db.rawQuery("SELECT COUNT(*) FROM \"$table\"", null).use { c ->
                    if (c.moveToFirst()) count = c.getLong(0)
                }
                val columns = mutableListOf<ColumnInfo>()
                db.rawQuery("PRAGMA table_info(\"$table\")", null).use { colCursor ->
                    while (colCursor.moveToNext()) {
                        columns.add(
                            ColumnInfo(
                                cid = colCursor.getInt(0),
                                name = colCursor.getString(1),
                                type = colCursor.getString(2).ifBlank { "TEXT" },
                                notNull = colCursor.getInt(3) == 1,
                                primaryKey = colCursor.getInt(5) > 0
                            )
                        )
                    }
                }
                result.add(TableInfo(name = table, rowCount = count, columns = columns))
            }
        }
        return result
    }

    fun executeQuery(rawSql: String, dbName: String = activeDbName): SqlQueryResult {
        val start = System.currentTimeMillis()
        val trimmed = rawSql.trim().trimEnd(';').trim()
        if (trimmed.isEmpty()) {
            return SqlQueryResult(success = false, error = "Kueri SQL kosong")
        }

        val upper = trimmed.uppercase()

        // MySQL-compatible command translations
        if (upper == "SHOW DATABASES") {
            val dbs = listDatabases()
            return SqlQueryResult(
                success = true,
                columns = listOf("Database"),
                rows = dbs.map { listOf(it) },
                executionTimeMs = System.currentTimeMillis() - start,
                message = "${dbs.size} database tersedia"
            )
        }

        if (upper.startsWith("USE ")) {
            val target = trimmed.substring(4).trim().removeSurrounding("`").removeSurrounding("\"")
            return useDatabase(target).fold(
                onSuccess = {
                    SqlQueryResult(
                        success = true,
                        executionTimeMs = System.currentTimeMillis() - start,
                        message = "Database aktif diubah ke $it"
                    )
                },
                onFailure = {
                    SqlQueryResult(
                        success = false,
                        executionTimeMs = System.currentTimeMillis() - start,
                        error = it.message ?: "Gagal mengganti database"
                    )
                }
            )
        }

        val effectiveSql = when {
            upper == "SHOW TABLES" ->
                "SELECT name AS Tables_in_${dbName.removeSuffix(".db")}, type FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY name"
            upper.startsWith("DESCRIBE ") -> {
                val tbl = trimmed.substring(9).trim().removeSurrounding("`").removeSurrounding("\"")
                "PRAGMA table_info(\"$tbl\")"
            }
            upper.startsWith("DESC ") -> {
                val tbl = trimmed.substring(5).trim().removeSurrounding("`").removeSurrounding("\"")
                "PRAGMA table_info(\"$tbl\")"
            }
            upper.startsWith("SHOW COLUMNS FROM ") -> {
                val tbl = trimmed.substring(18).trim().removeSurrounding("`").removeSurrounding("\"")
                "PRAGMA table_info(\"$tbl\")"
            }
            else -> trimmed
        }

        val dbFile = File(dbDirectory, dbName)
        return try {
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
                runCatching {
                    db.execSQL("PRAGMA synchronous = NORMAL;")
                    db.execSQL("PRAGMA temp_store = MEMORY;")
                    db.execSQL("PRAGMA cache_size = -1024;")
                }
                val effUpper = effectiveSql.trim().uppercase()
                val returnsRows = effUpper.startsWith("SELECT") ||
                    effUpper.startsWith("PRAGMA") ||
                    effUpper.startsWith("WITH") ||
                    effUpper.startsWith("EXPLAIN")

                if (returnsRows) {
                    db.rawQuery(effectiveSql, null).use { cursor ->
                        val cols = cursor.columnNames.toList()
                        val rows = mutableListOf<List<String>>()
                        while (cursor.moveToNext() && rows.size < 500) {
                            val row = MutableList(cols.size) { idx ->
                                when (cursor.getType(idx)) {
                                    Cursor.FIELD_TYPE_NULL -> "NULL"
                                    Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(idx).toString()
                                    Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(idx).toString()
                                    Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(idx).size}B>"
                                    else -> cursor.getString(idx) ?: ""
                                }
                            }
                            rows.add(row)
                        }
                        SqlQueryResult(
                            success = true,
                            columns = cols,
                            rows = rows,
                            executionTimeMs = System.currentTimeMillis() - start,
                            message = "${rows.size} baris dikembalikan"
                        )
                    }
                } else {
                    db.execSQL(effectiveSql)
                    var changed = 0
                    db.rawQuery("SELECT changes()", null).use { c ->
                        if (c.moveToFirst()) changed = c.getInt(0)
                    }
                    SqlQueryResult(
                        success = true,
                        affectedRows = changed,
                        executionTimeMs = System.currentTimeMillis() - start,
                        message = "Eksekusi berhasil ($changed baris terdampak)"
                    )
                }
            }
        } catch (e: Exception) {
            SqlQueryResult(
                success = false,
                executionTimeMs = System.currentTimeMillis() - start,
                error = e.message ?: "Kesalahan SQL"
            )
        }
    }

    fun queryToMaps(rawSql: String, dbName: String = activeDbName): List<Map<String, String>> {
        val result = executeQuery(rawSql, dbName)
        if (!result.success) return emptyList()
        return result.rows.map { row ->
            result.columns.mapIndexed { idx, col -> col to (row.getOrNull(idx) ?: "") }.toMap()
        }
    }

    private fun seedDefaultDatabase() {
        val mainDb = File(dbDirectory, "main.db")
        if (mainDb.exists()) return
        SQLiteDatabase.openOrCreateDatabase(mainDb, null).use { db ->
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS projects (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    stack TEXT NOT NULL,
                    port INTEGER DEFAULT 8080,
                    status TEXT DEFAULT 'active',
                    created_at TEXT DEFAULT CURRENT_TIMESTAMP
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS request_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    method TEXT NOT NULL,
                    path TEXT NOT NULL,
                    status_code INTEGER NOT NULL,
                    client_ip TEXT,
                    logged_at TEXT DEFAULT CURRENT_TIMESTAMP
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO projects (name, stack, port, status) VALUES
                ('Portfolio Web', 'HTML/CSS/JS', 8080, 'active'),
                ('Mobile API Node', 'Rhino JS + SQLite', 8080, 'active'),
                ('Catatan PHP Lite', 'PHP-Lite + SQL', 8080, 'ready');
                """.trimIndent()
            )
        }
    }
}
