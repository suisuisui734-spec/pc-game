package dev.pcgame.library

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal data class PcGame(
    val id: String,
    val title: String,
    val executablePath: String,
    val importedAt: Long,
    val prefixPath: String
)

internal class GameLibraryRepository(context: Context) {
    private val app = context.applicationContext
    private val resolver: ContentResolver = app.contentResolver
    private val root = File(app.filesDir, "pcgame")
    private val gamesDir = File(root, "games")
    private val containersDir = File(root, "containers")
    private val indexFile = File(root, "library.json")
    private val lock = Any()

    fun list(): List<PcGame> = synchronized(lock) {
        if (!indexFile.isFile) return emptyList()
        val json = runCatching { JSONArray(indexFile.readText(Charsets.UTF_8)) }.getOrElse {
            throw IllegalStateException("Library index tidak dapat dibaca", it)
        }
        buildList {
            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                val game = PcGame(
                    id = item.getString("id"),
                    title = item.getString("title"),
                    executablePath = item.getString("executablePath"),
                    importedAt = item.getLong("importedAt"),
                    prefixPath = item.getString("prefixPath")
                )
                if (File(game.executablePath).isFile) add(game)
            }
        }
    }

    fun importExecutable(uri: Uri): PcGame = synchronized(lock) {
        ensureDirectories()
        val displayName = queryDisplayName(uri)
        require(displayName.endsWith(".exe", ignoreCase = true)) {
            "Pilih file executable Windows (.exe)"
        }
        val id = UUID.randomUUID().toString()
        val safeName = displayName
            .substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .take(120)
            .ifBlank { "game.exe" }
        val destination = File(gamesDir, "$id-$safeName")
        val temporary = File(gamesDir, ".$id.importing")
        try {
            val available = StatFs(gamesDir.absolutePath).availableBytes
            require(available > 32L * 1024L * 1024L) { "Penyimpanan internal tidak cukup" }
            val input = resolver.openInputStream(uri)
                ?: throw IllegalStateException("File tidak dapat dibuka")
            input.use { source ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total = Math.addExact(total, count.toLong())
                        require(total <= MAX_EXECUTABLE_BYTES) { "File executable melebihi batas 20 GB" }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                    require(total > 0L) { "File executable kosong" }
                }
            }
            require(temporary.renameTo(destination)) { "Gagal menyimpan executable ke penyimpanan aplikasi" }
            val prefix = File(containersDir, id)
            val game = PcGame(
                id = id,
                title = displayName.removeSuffix(".exe").removeSuffix(".EXE"),
                executablePath = destination.absolutePath,
                importedAt = System.currentTimeMillis(),
                prefixPath = prefix.absolutePath
            )
            val updated = list().filterNot { it.id == id } + game
            writeIndex(updated)
            game
        } catch (error: Exception) {
            temporary.delete()
            destination.delete()
            throw error
        }
    }

    fun ensureContainer(game: PcGame): File = synchronized(lock) {
        val prefix = File(containersDir, game.id)
        require(prefix.canonicalFile.parentFile == containersDir.canonicalFile) {
            "Container path tidak valid"
        }
        require(prefix.mkdirs() || prefix.isDirectory) { "Gagal membuat direktori container" }
        prefix
    }

    private fun queryDisplayName(uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)?.takeIf { it.isNotBlank() }
                    ?: "game.exe"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "game.exe"
    }

    private fun ensureDirectories() {
        require(root.mkdirs() || root.isDirectory) { "Gagal membuat direktori aplikasi" }
        require(gamesDir.mkdirs() || gamesDir.isDirectory) { "Gagal membuat direktori game" }
        require(containersDir.mkdirs() || containersDir.isDirectory) { "Gagal membuat direktori container" }
    }

    private fun writeIndex(games: List<PcGame>) {
        val array = JSONArray()
        games.forEach { game ->
            array.put(JSONObject()
                .put("id", game.id)
                .put("title", game.title)
                .put("executablePath", game.executablePath)
                .put("importedAt", game.importedAt)
                .put("prefixPath", game.prefixPath))
        }
        val temporary = File(root, "library.json.tmp")
        FileOutputStream(temporary).use { output ->
            output.write(array.toString().toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        require(temporary.renameTo(indexFile) || run {
            indexFile.delete()
            temporary.renameTo(indexFile)
        }) { "Gagal menyimpan library" }
    }

    private companion object {
        const val MAX_EXECUTABLE_BYTES = 20L * 1024L * 1024L * 1024L
    }
}
