package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import java.io.File

class DeviceStorageManager(private val context: Context) {

    val workspaceRoot: File = File(context.filesDir, "server_root").apply {
        if (!exists()) mkdirs()
    }

    val deviceStorageRoot: File
        get() = Environment.getExternalStorageDirectory()

    init {
        seedStarterWorkspace()
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val write = ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            read && write
        }
    }

    fun getRootDirectory(mode: StorageRootMode): File {
        return when (mode) {
            StorageRootMode.WORKSPACE -> workspaceRoot
            StorageRootMode.DEVICE -> deviceStorageRoot
        }
    }

    fun resolveSafePath(mode: StorageRootMode, relativeOrAbsolute: String): File {
        val root = getRootDirectory(mode).canonicalFile
        val trimmed = relativeOrAbsolute.trim().trimStart('/')
        val candidate = if (mode == StorageRootMode.DEVICE && relativeOrAbsolute.startsWith("/")) {
            val requested = File(relativeOrAbsolute).canonicalFile
            // Allow browsing anywhere readable on device when in DEVICE mode,
            // defaulting back to external storage root if empty.
            requested
        } else if (trimmed.isEmpty()) {
            root
        } else {
            File(root, trimmed).canonicalFile
        }

        if (mode == StorageRootMode.WORKSPACE) {
            if (!candidate.path.startsWith(root.path)) {
                throw SecurityException("Akses path di luar workspace ditolak")
            }
        }
        return candidate
    }

    fun listFiles(mode: StorageRootMode, currentPath: String): Result<Pair<String, List<FileNode>>> {
        return runCatching {
            val dir = resolveSafePath(mode, currentPath)
            if (!dir.exists() || !dir.isDirectory) {
                throw IllegalArgumentException("Direktori tidak ditemukan: ${dir.path}")
            }
            val root = getRootDirectory(mode).canonicalFile
            val children = dir.listFiles()?.toList().orEmpty()
                .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                .map { file ->
                    val rel = if (mode == StorageRootMode.WORKSPACE) {
                        file.canonicalPath.removePrefix(root.path).trimStart('/')
                    } else {
                        file.canonicalPath
                    }
                    FileNode(
                        name = file.name,
                        relativePath = rel,
                        absolutePath = file.canonicalPath,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) (file.list()?.size?.toLong() ?: 0L) else file.length(),
                        lastModifiedMillis = file.lastModified(),
                        canRead = file.canRead(),
                        canWrite = file.canWrite(),
                        extension = file.extension.lowercase()
                    )
                }
            val displayPath = if (mode == StorageRootMode.WORKSPACE) {
                dir.canonicalPath.removePrefix(root.path).trimStart('/')
            } else {
                dir.canonicalPath
            }
            displayPath to children
        }
    }

    fun readTextFile(mode: StorageRootMode, path: String, maxBytes: Int = 512 * 1024): Result<String> {
        return runCatching {
            val file = resolveSafePath(mode, path)
            if (!file.exists() || file.isDirectory) {
                throw IllegalArgumentException("File tidak ditemukan: $path")
            }
            if (!file.canRead()) {
                throw SecurityException("Izin baca ditolak untuk ${file.name}")
            }
            if (file.length() > maxBytes) {
                throw IllegalStateException("File terlalu besar untuk editor teks (${file.length() / 1024} KB, batas ${maxBytes / 1024} KB)")
            }
            file.readText(Charsets.UTF_8)
        }
    }

    fun writeTextFile(mode: StorageRootMode, path: String, content: String): Result<FileNode> {
        return runCatching {
            val file = resolveSafePath(mode, path)
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            file.writeText(content, Charsets.UTF_8)
            val root = getRootDirectory(mode).canonicalFile
            val rel = if (mode == StorageRootMode.WORKSPACE) {
                file.canonicalPath.removePrefix(root.path).trimStart('/')
            } else {
                file.canonicalPath
            }
            FileNode(
                name = file.name,
                relativePath = rel,
                absolutePath = file.canonicalPath,
                isDirectory = false,
                sizeBytes = file.length(),
                lastModifiedMillis = file.lastModified(),
                canRead = file.canRead(),
                canWrite = file.canWrite(),
                extension = file.extension.lowercase()
            )
        }
    }

    fun createDirectory(mode: StorageRootMode, path: String): Result<Unit> {
        return runCatching {
            val dir = resolveSafePath(mode, path)
            if (dir.exists()) throw IllegalStateException("Folder sudah ada")
            if (!dir.mkdirs()) throw IllegalStateException("Gagal membuat folder ${dir.name}")
        }
    }

    fun renameItem(mode: StorageRootMode, path: String, newName: String): Result<Unit> {
        return runCatching {
            val cleanName = newName.trim().replace("/", "")
            if (cleanName.isEmpty()) throw IllegalArgumentException("Nama baru tidak valid")
            val target = resolveSafePath(mode, path)
            val dest = File(target.parentFile, cleanName)
            if (dest.exists()) throw IllegalStateException("Nama tujuan sudah dipakai")
            if (!target.renameTo(dest)) throw IllegalStateException("Gagal mengganti nama")
        }
    }

    fun deleteItem(mode: StorageRootMode, path: String): Result<Unit> {
        return runCatching {
            val target = resolveSafePath(mode, path)
            val root = getRootDirectory(mode).canonicalFile
            if (target.canonicalPath == root.path) {
                throw SecurityException("Tidak dapat menghapus direktori root")
            }
            val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
            if (!deleted) throw IllegalStateException("Gagal menghapus ${target.name}")
        }
    }

    fun importFromUri(mode: StorageRootMode, targetDirPath: String, uri: Uri, displayName: String): Result<String> {
        return runCatching {
            val dir = resolveSafePath(mode, targetDirPath)
            if (!dir.exists()) dir.mkdirs()
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(dir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Tidak dapat membaca file sumber")
            dest.name
        }
    }

    private fun seedStarterWorkspace() {
        val indexFile = File(workspaceRoot, "index.html")
        if (!indexFile.exists()) {
            indexFile.writeText(
                """
                <!DOCTYPE html>
                <html lang="id">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>PocketServer Hosted Site</title>
                  <link rel="stylesheet" href="/site/styles.css" />
                </head>
                <body>
                  <main class="card">
                    <span class="badge">ANDROID MINI SERVER ONLINE</span>
                    <h1>Selamat Datang di PocketServer</h1>
                    <p>Halaman ini disajikan langsung dari penyimpanan HP Android Anda melalui server HTTP lokal.</p>
                    <div class="actions">
                      <a class="btn" href="/site/api/hello.js">Uji Endpoint Node/JS</a>
                      <a class="btn secondary" href="/site/info.php">Uji Skrip PHP Lokal</a>
                      <a class="btn ghost" href="/">Buka Web Dashboard</a>
                    </div>
                  </main>
                </body>
                </html>
                """.trimIndent(),
                Charsets.UTF_8
            )
        }

        val cssFile = File(workspaceRoot, "styles.css")
        if (!cssFile.exists()) {
            cssFile.writeText(
                """
                * { box-sizing: border-box; }
                body {
                  margin: 0; min-height: 100vh; display: grid; place-items: center;
                  background: #0b0f14; color: #f1f5f9; font-family: system-ui, -apple-system, sans-serif;
                  padding: 24px;
                }
                .card {
                  max-width: 620px; width: 100%; background: #131a22; border: 1px solid #263241;
                  border-radius: 16px; padding: 32px; box-shadow: 0 24px 60px rgba(0,0,0,0.45);
                }
                .badge {
                  display: inline-block; padding: 6px 12px; border-radius: 999px;
                  background: #0b3829; color: #10b981; font-size: 12px; font-weight: 700; letter-spacing: 0.08em;
                }
                h1 { margin: 16px 0 8px; font-size: 28px; }
                p { color: #94a3b8; line-height: 1.6; }
                .actions { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 24px; }
                .btn {
                  text-decoration: none; padding: 11px 16px; border-radius: 10px; font-weight: 600; font-size: 14px;
                  background: #22d3ee; color: #0b0f14;
                }
                .btn.secondary { background: #1a232e; color: #f1f5f9; border: 1px solid #263241; }
                .btn.ghost { background: transparent; color: #22d3ee; border: 1px solid #0e3a47; }
                """.trimIndent(),
                Charsets.UTF_8
            )
        }

        val apiDir = File(workspaceRoot, "api").apply { if (!exists()) mkdirs() }
        val helloJs = File(apiDir, "hello.js")
        if (!helloJs.exists()) {
            helloJs.writeText(
                """
                // Contoh script JavaScript lokal (Node-style API pada PocketServer)
                const rows = db.query("SELECT id, name, stack, status FROM projects LIMIT 10");
                console.log("Menjalankan api/hello.js, jumlah proyek:", rows.length);

                res.json({
                  server: "PocketServer Embedded JS Runtime",
                  platform: process.platform,
                  timestamp: new Date().toISOString(),
                  queryMethod: req.method,
                  projects: rows
                });
                """.trimIndent(),
                Charsets.UTF_8
            )
        }

        val infoPhp = File(workspaceRoot, "info.php")
        if (!infoPhp.exists()) {
            infoPhp.writeText(
                """
                <!DOCTYPE html>
                <html lang="id">
                <head>
                  <meta charset="UTF-8" />
                  <title>PocketServer PHP Runner</title>
                  <style>
                    body { background:#0b0f14; color:#f1f5f9; font-family:monospace; padding:32px; }
                    .box { background:#131a22; border:1px solid #263241; border-radius:12px; padding:24px; max-width:680px; }
                    h2 { color:#22d3ee; margin-top:0; }
                    pre { background:#0b0f14; padding:14px; border-radius:8px; overflow:auto; }
                  </style>
                </head>
                <body>
                  <div class="box">
                    <h2>PocketServer Embedded PHP Evaluator</h2>
                    <?php
                      ${'$'}engine = "PocketServer PHP-Lite " . phpversion();
                      ${'$'}waktu = date("Y-m-d H:i:s");
                      ${'$'}hasil = mysqli_query("SELECT name, stack, status FROM projects");
                      echo "<p>Engine: <b>" . ${'$'}engine . "</b></p>";
                      echo "<p>Waktu Server: " . ${'$'}waktu . "</p>";
                      echo "<p>Client IP: " . ${'$'}_SERVER["REMOTE_ADDR"] . "</p>";
                      echo "<pre>" . json_encode(${'$'}hasil) . "</pre>";
                    ?>
                  </div>
                </body>
                </html>
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
    }
}
