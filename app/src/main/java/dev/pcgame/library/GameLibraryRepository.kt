package dev.pcgame.library

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
    val gameDirectory: String,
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
        val json = runCatching { JSONArray(indexFile.readText(Charsets.UTF_8)) }
            .getOrElse { throw IllegalStateException("Library index tidak dapat dibaca", it) }
        buildList {
            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                val executable = File(item.getString("executablePath")).canonicalFile
                val directory = if (item.has("gameDirectory")) {
                    File(item.getString("gameDirectory")).canonicalFile
                } else executable.parentFile?.canonicalFile ?: continue
                val game = PcGame(
                    id = item.getString("id"),
                    title = item.getString("title"),
                    executablePath = executable.absolutePath,
                    gameDirectory = directory.absolutePath,
                    importedAt = item.getLong("importedAt"),
                    prefixPath = item.getString("prefixPath")
                )
                if (directory.isDirectory && executable.isFile &&
                    executable.path.startsWith(directory.path + File.separator) &&
                    directory.path.startsWith(gamesDir.canonicalPath + File.separator)
                ) add(game)
            }
        }
    }

    fun importGameFolder(treeUri: Uri): PcGame = synchronized(lock) {
        ensureDirectories()
        val id = UUID.randomUUID().toString()
        val staging = File(gamesDir, ".$id.importing")
        val destination = File(gamesDir, id)
        try {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
            val rootName = queryName(rootUri).safeName()
            require(DocumentsContract.isTreeUri(treeUri)) { "Folder sumber tidak valid" }
            val available = StatFs(gamesDir.absolutePath).availableBytes
            require(available > MIN_FREE_BYTES) { "Penyimpanan internal hampir penuh" }
            require(staging.mkdirs()) { "Gagal menyiapkan folder sementara" }
            val copied = CopyStats()
            copyDocumentTree(treeUri, treeId, staging, copied, 0)
            require(copied.files > 0) { "Folder tidak berisi file game" }

            val executables = staging.walkTopDown().filter { it.isFile && it.extension.equals("exe", true) }.toList()
            require(executables.isNotEmpty()) { "Tidak ditemukan file .exe di folder game" }
            val rootExecutables = executables.filter { it.parentFile == staging }
            val selected = when {
                rootExecutables.size == 1 -> rootExecutables.single()
                rootExecutables.size > 1 -> {
                    val matching = rootExecutables.firstOrNull {
                        it.nameWithoutExtension.equals(rootName, true)
                    }
                    matching ?: throw IllegalArgumentException(
                        "Ada beberapa file .exe utama. Sisakan satu executable utama di folder teratas, lalu impor ulang."
                    )
                }
                executables.size == 1 -> executables.single()
                else -> throw IllegalArgumentException(
                    "Ada beberapa file .exe dan tidak ada executable utama di folder teratas. Pindahkan executable utama ke folder teratas."
                )
            }
            require(staging.renameTo(destination)) { "Gagal mengaktifkan folder game hasil impor" }
            val relativeExecutable = selected.relativeTo(staging).path
            val finalExecutable = File(destination, relativeExecutable).canonicalFile
            require(finalExecutable.path.startsWith(destination.canonicalPath + File.separator) && finalExecutable.isFile) {
                "Path executable hasil impor tidak valid"
            }
            val prefix = File(containersDir, id)
            val game = PcGame(
                id = id,
                title = rootName.ifBlank { selected.nameWithoutExtension },
                executablePath = finalExecutable.absolutePath,
                gameDirectory = destination.canonicalPath,
                importedAt = System.currentTimeMillis(),
                prefixPath = prefix.absolutePath
            )
            writeIndex(list() + game)
            game
        } catch (error: Exception) {
            staging.deleteRecursively()
            destination.deleteRecursively()
            throw error
        }
    }

    private data class CopyStats(var files: Int = 0, var bytes: Long = 0L)

    private fun copyDocumentTree(
        treeUri: Uri,
        parentDocumentId: String,
        destination: File,
        stats: CopyStats,
        depth: Int
    ) {
        require(depth <= MAX_DEPTH) { "Struktur folder terlalu dalam" }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(idColumn)
                val name = (cursor.getString(nameColumn) ?: "").safeName()
                val mime = cursor.getString(mimeColumn)
                val output = File(destination, name)
                require(output.canonicalFile.parentFile == destination.canonicalFile) {
                    "Nama file dari penyedia dokumen tidak aman"
                }
                require(!output.exists()) { "Nama file duplikat ditemukan: $name" }
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    require(output.mkdirs() || output.isDirectory) { "Gagal membuat folder $name" }
                    copyDocumentTree(treeUri, documentId, output, stats, depth + 1)
                } else {
                    require(++stats.files <= MAX_FILES) { "Folder memiliki terlalu banyak file" }
                    val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                    val input = resolver.openInputStream(documentUri)
                        ?: throw IllegalStateException("Tidak dapat membaca $name")
                    input.use { source ->
                        FileOutputStream(output).use { sink ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = source.read(buffer)
                                if (count < 0) break
                                stats.bytes = Math.addExact(stats.bytes, count.toLong())
                                require(stats.bytes <= MAX_IMPORT_BYTES) { "Ukuran folder game melebihi batas 40 GB" }
                                sink.write(buffer, 0, count)
                            }
                            sink.fd.sync()
                        }
                    }
                }
            }
        } ?: throw IllegalStateException("Tidak dapat membaca isi folder game")
    }

    private fun String.safeName(): String {
        val cleaned = trim()
        require(cleaned.isNotEmpty() && cleaned != "." && cleaned != ".." &&
            !cleaned.contains('/') && !cleaned.contains('\\') && !cleaned.contains('\u0000')
        ) { "Nama file/folder tidak aman" }
        return cleaned
    }

    private fun queryName(uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)?.takeIf { it.isNotBlank() } ?: "Game"
            }
        }
        return "Game"
    }

    fun ensureContainer(game: PcGame): File = synchronized(lock) {
        val prefix = File(containersDir, game.id)
        require(prefix.canonicalFile.parentFile == containersDir.canonicalFile) {
            "Container path tidak valid"
        }
        require(prefix.mkdirs() || prefix.isDirectory) { "Gagal membuat direktori container" }
        prefix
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
                .put("gameDirectory", game.gameDirectory)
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
        const val MAX_IMPORT_BYTES = 40L * 1024L * 1024L * 1024L
        const val MIN_FREE_BYTES = 64L * 1024L * 1024L
        const val MAX_FILES = 250_000
        const val MAX_DEPTH = 64
    }
}
