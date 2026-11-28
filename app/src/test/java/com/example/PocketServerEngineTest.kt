package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceStorageManager
import com.example.data.ScriptRuntimeEngine
import com.example.data.ServerRuntimeSnapshot
import com.example.data.SqlEngine
import com.example.data.StorageRootMode
import com.example.data.SystemTelemetryProvider
import com.example.data.TerminalEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PocketServerEngineTest {

    @Test
    fun `app name matches PocketServer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("PocketServer", context.getString(R.string.app_name))
    }

    @Test
    fun `sql engine seeds tables and supports MySQL aliases`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sqlEngine = SqlEngine(context)

        val showTables = sqlEngine.executeQuery("SHOW TABLES;")
        assertTrue(showTables.success)
        assertTrue(showTables.rows.flatten().contains("projects"))

        val describe = sqlEngine.executeQuery("DESCRIBE projects;")
        assertTrue(describe.success)
        assertTrue(describe.rows.flatten().contains("stack"))

        val insert = sqlEngine.executeQuery("INSERT INTO projects (name, stack, port) VALUES ('Demo', 'JS', 8080);")
        assertTrue(insert.success)

        val select = sqlEngine.executeQuery("SELECT name FROM projects WHERE name = 'Demo';")
        assertTrue(select.success)
        assertEquals(1, select.rows.size)
        assertEquals("Demo", select.rows.first().first())
    }

    @Test
    fun `rhino js and php lite execute with sql bridge`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = DeviceStorageManager(context)
        val sqlEngine = SqlEngine(context)
        val scriptEngine = ScriptRuntimeEngine(storage, sqlEngine)

        val jsResult = scriptEngine.executeJavaScript(
            code = """
                const rows = db.query("SELECT name FROM projects LIMIT 1");
                res.json({ count: rows.length, first: rows[0].name });
            """.trimIndent(),
            scriptName = "test.js"
        )
        assertTrue(jsResult.error ?: "", jsResult.success)
        assertTrue(jsResult.output.contains("Portfolio Web"))

        val phpResult = scriptEngine.executePhpTemplate(
            source = """<?php ${'$'}v = phpversion(); echo "Ver:" . ${'$'}v; ?>"""
        )
        assertTrue(phpResult.error ?: "", phpResult.success)
        assertTrue(phpResult.output.contains("Ver:8.2-pocket-lite"))
    }

    @Test
    fun `storage manager enforces workspace boundary and manages files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = DeviceStorageManager(context)

        val listRes = storage.listFiles(StorageRootMode.WORKSPACE, "")
        assertTrue(listRes.isSuccess)
        val names = listRes.getOrThrow().second.map { it.name }
        assertTrue(names.contains("index.html"))
        assertTrue(names.contains("info.php"))

        val writeRes = storage.writeTextFile(StorageRootMode.WORKSPACE, "notes/test.txt", "hello")
        assertTrue(writeRes.isSuccess)
        val readRes = storage.readTextFile(StorageRootMode.WORKSPACE, "notes/test.txt")
        assertEquals("hello", readRes.getOrThrow())

        val traversal = storage.readTextFile(StorageRootMode.WORKSPACE, "../../etc/hosts")
        assertFalse(traversal.isSuccess)
    }

    @Test
    fun `terminal engine executes built-in cli commands`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = DeviceStorageManager(context)
        val sqlEngine = SqlEngine(context)
        val scriptEngine = ScriptRuntimeEngine(storage, sqlEngine)
        val telemetry = SystemTelemetryProvider(context)
        val terminal = TerminalEngine(storage, sqlEngine, scriptEngine, telemetry)

        val helpOut = terminal.execute("help", ServerRuntimeSnapshot())
        assertTrue(helpOut.output.contains("node <file.js>"))

        val nodeOut = terminal.execute("node api/hello.js", ServerRuntimeSnapshot())
        assertTrue(nodeOut.output.contains("PocketServer Embedded JS Runtime"))

        val sqlOut = terminal.execute("sql SHOW TABLES", ServerRuntimeSnapshot())
        assertTrue(sqlOut.output.contains("projects"))
    }
}
