package dev.pcgame.runtime

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest
import java.util.Locale

/**
 * Installs immutable runtime assets into app-private storage.
 * Payload files are copied individually and validated relative symlinks are recreated.
 */
internal class RuntimeBootstrap(context: Context) {
    private val appContext = context.applicationContext
    private val assetManager = appContext.assets
    private val runtimeRoot = File(appContext.filesDir, "pcgame/runtime")
    private val activeDir = File(runtimeRoot, "active")
    private val stagingDir = File(runtimeRoot, "staging")
    private val backupDir = File(runtimeRoot, "previous")
    private val lockFile = File(runtimeRoot, "bootstrap.lock")

    sealed interface Result {
        data class Ready(val version: String, val installedBytes: Long) : Result
        data object PayloadMissing : Result
        data class Failed(val reason: String) : Result
    }

    private data class PayloadFile(
        val path: String,
        val type: String,
        val size: Long,
        val sha256: String,
        val executable: Boolean,
        val linkTarget: String?
    )
    private data class Manifest(
        val version: String,
        val profileId: String,
        val components: Set<String>,
        val files: List<PayloadFile>,
        val totalBytes: Long,
        val rawDigest: String
    )

    suspend fun ensureInstalled(): Result = withContext(Dispatchers.IO) {
        synchronized(processLock) {
            try {
                installLocked()
            } catch (error: Exception) {
                Result.Failed(error.message ?: error.javaClass.simpleName)
            }
        }
    }

    private fun installLocked(): Result {
        if (!assetExists("runtime/manifest.json")) return Result.PayloadMissing
        if (!runtimeRoot.exists() && !runtimeRoot.mkdirs()) {
            return Result.Failed("Cannot create private runtime directory")
        }

        RandomAccessFile(lockFile, "rw").use { lockHandle ->
            lockHandle.channel.lock().use {
                // Recover a process interruption between moving active -> previous
                // and promoting staging -> active.
                if (!activeDir.exists() && backupDir.exists() && !backupDir.renameTo(activeDir)) {
                    throw IllegalStateException("Cannot recover previous runtime")
                }
                val manifestBytes = assetManager.open("runtime/manifest.json").use { it.readBytes() }
                val manifest = parseManifest(manifestBytes)
                if (isInstalled(manifest)) return Result.Ready(manifest.version, manifest.totalBytes)

                val available = StatFs(runtimeRoot.absolutePath).availableBytes
                val required = Math.addExact(manifest.totalBytes, manifest.totalBytes / 20L + 16L * 1024L * 1024L)
                if (available < required) return Result.Failed("Insufficient storage: need about $required bytes")

                deleteTree(stagingDir)
                if (!stagingDir.mkdirs()) return Result.Failed("Cannot create staging directory")

                try {
                    manifest.files.filter { it.type == "file" }.forEach { copyAndVerify(it) }
                    createSymlinks(stagingDir, manifest.files.filter { it.type == "symlink" })
                    verifyInstalledFiles(stagingDir, manifest)
                    writeMarker(manifest)

                    deleteTree(backupDir)
                    if (activeDir.exists() && !activeDir.renameTo(backupDir)) {
                        throw IllegalStateException("Cannot move previous runtime aside")
                    }
                    if (!stagingDir.renameTo(activeDir)) {
                        if (backupDir.exists()) backupDir.renameTo(activeDir)
                        throw IllegalStateException("Cannot activate staged runtime")
                    }
                    deleteTree(backupDir)
                    Result.Ready(manifest.version, manifest.totalBytes)
                } catch (error: Exception) {
                    deleteTree(stagingDir)
                    if (!activeDir.exists() && backupDir.exists()) backupDir.renameTo(activeDir)
                    throw error
                }
            }
        }
    }

    private fun parseManifest(bytes: ByteArray): Manifest {
        require(bytes.isNotEmpty() && bytes.size <= MAX_MANIFEST_BYTES) { "Invalid runtime manifest size" }
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        require(json.optInt("schemaVersion", -1) == 1) { "Unsupported runtime manifest schema" }
        val version = json.getString("version").trim()
        val profileId = json.getString("profileId").trim()
        require(version.isNotEmpty() && version.length <= 96) { "Invalid runtime version" }
        require(profileId == "proton-box64-x86_64") { "Unexpected runtime profile" }

        val componentArray = json.getJSONArray("components")
        val components = buildSet {
            for (index in 0 until componentArray.length()) add(componentArray.getString(index))
        }
        require(components.containsAll(REQUIRED_COMPONENTS)) {
            "Runtime manifest is missing required components"
        }

        val array = json.getJSONArray("files")
        require(array.length() in 1..MAX_FILE_COUNT) { "Invalid runtime file count" }
        val files = ArrayList<PayloadFile>(array.length())
        val seen = HashSet<String>(array.length())
        var total = 0L

        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val path = item.getString("path")
            validateRelativePath(path)
            require(seen.add(path)) { "Duplicate runtime path: $path" }
            val type = item.optString("type", "file")
            require(type == "file" || type == "symlink") { "Unsupported payload entry type: $type" }
            if (type == "file") {
                val size = item.getLong("size")
                val digest = item.getString("sha256").lowercase(Locale.ROOT)
                require(size >= 0L) { "Negative file size: $path" }
                require(SHA256.matches(digest)) { "Invalid SHA-256 for $path" }
                total = Math.addExact(total, size)
                files += PayloadFile(path, type, size, digest, item.optBoolean("executable", false), null)
            } else {
                val target = item.getString("target")
                validateLinkTarget(path, target)
                files += PayloadFile(path, type, 0L, "", false, target)
            }
        }
        val linkPaths = files.filter { it.type == "symlink" }.map { it.path }.toSet()
        files.forEach { entry ->
            val parents = entry.path.split('/').dropLast(1)
            var prefix = ""
            parents.forEach { segment ->
                prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
                require(prefix !in linkPaths) { "Payload entry is nested under a symlink: ${entry.path}" }
            }
            require(files.none { it.path.startsWith(entry.path + "/") }) {
                "Payload file or symlink cannot be a parent of another entry: ${entry.path}"
            }
        }
        require(total > 0L && files.any { it.type == "file" }) { "Runtime payload has no regular files" }
        require(files.any { it.path == "arm64-v8a/box64" && it.type == "file" }) {
            "Box64 executable is missing from the runtime payload"
        }
        require(files.any { it.path == "proton/proton" && it.type == "file" }) {
            "Proton launcher is missing from the runtime payload"
        }
        require(files.any { it.path.startsWith("rootfs/") && it.path.substringAfterLast('/') == "ld-linux-x86-64.so.2" }) {
            "x86-64 glibc dynamic loader is missing from the runtime payload"
        }
        require(files.any { it.path.startsWith("rootfs/") && it.path.substringAfterLast('/') == "libc.so.6" }) {
            "x86-64 glibc libc is missing from the runtime payload"
        }
        return Manifest(version, profileId, components, files, total, sha256(bytes))
    }

    private fun copyAndVerify(entry: PayloadFile) {
        val output = safeChild(stagingDir, entry.path)
        val parent = output.parentFile ?: throw IllegalStateException("Missing parent directory")
        require(parent.mkdirs() || parent.isDirectory) { "Cannot create directory for ${entry.path}" }

        val digest = MessageDigest.getInstance("SHA-256")
        var copied = 0L
        assetManager.open("runtime/payload/${entry.path}").use { input ->
            FileOutputStream(output).use { sink ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    copied = Math.addExact(copied, count.toLong())
                    require(copied <= entry.size) { "Payload file exceeds manifest size: ${entry.path}" }
                    digest.update(buffer, 0, count)
                    sink.write(buffer, 0, count)
                }
                sink.fd.sync()
            }
        }
        require(copied == entry.size) { "Payload size mismatch: ${entry.path}" }
        require(digest.digest().toHex() == entry.sha256) { "Payload digest mismatch: ${entry.path}" }
        if (entry.executable && !output.setExecutable(true, true)) {
            throw IllegalStateException("Cannot set executable permission: ${entry.path}")
        }
    }

    private fun createSymlinks(root: File, links: List<PayloadFile>) {
        val rootPath = root.toPath().toAbsolutePath().normalize()
        links.forEach { entry ->
            val linkPath = safeLexicalChild(rootPath, entry.path)
            val parent = linkPath.parent.toFile()
            require(parent.mkdirs() || parent.isDirectory) { "Cannot create symlink parent: ${entry.path}" }
            val target = Paths.get(requireNotNull(entry.linkTarget))
            val resolvedTarget = linkPath.parent.resolve(target).normalize()
            require(resolvedTarget.startsWith(rootPath) && resolvedTarget != rootPath) {
                "Symlink target escapes runtime root: ${entry.path}"
            }
            Files.createSymbolicLink(linkPath, target)
        }
        links.forEach { entry ->
            val linkPath = safeLexicalChild(rootPath, entry.path)
            require(Files.isSymbolicLink(linkPath) && Files.exists(linkPath)) {
                "Broken or invalid runtime symlink: ${entry.path}"
            }
        }
    }

    private fun verifyInstalledFiles(root: File, manifest: Manifest) {
        manifest.files.forEach { entry ->
            if (entry.type == "symlink") {
                val linkPath = safeLexicalChild(root.toPath().toAbsolutePath().normalize(), entry.path)
                require(Files.isSymbolicLink(linkPath)) { "Installed symlink missing: ${entry.path}" }
                require(Files.readSymbolicLink(linkPath) == Paths.get(requireNotNull(entry.linkTarget))) {
                    "Installed symlink target mismatch: ${entry.path}"
                }
                require(Files.exists(linkPath)) { "Installed symlink is broken: ${entry.path}" }
            } else {
                val file = safeChild(root, entry.path)
                require(file.isFile && file.length() == entry.size) { "Installed file verification failed: ${entry.path}" }
                require(file.inputStream().use { sha256(it) } == entry.sha256) {
                    "Installed digest verification failed: ${entry.path}"
                }
                if (entry.executable) require(file.canExecute()) { "Executable permission missing: ${entry.path}" }
            }
        }
    }

    private fun isInstalled(manifest: Manifest): Boolean {
        val marker = File(activeDir, ".pcgame-runtime")
        if (!marker.isFile) return false
        val values = runCatching { marker.readLines() }.getOrNull() ?: return false
        if (values.size != 2 || values[0] != manifest.version || values[1] != manifest.rawDigest) return false
        return runCatching { verifyInstalledFiles(activeDir, manifest) }.isSuccess
    }

    private fun writeMarker(manifest: Manifest) {
        File(stagingDir, ".pcgame-runtime").writeText(
            manifest.version + "\n" + manifest.rawDigest + "\n",
            Charsets.UTF_8
        )
    }

    private fun safeChild(root: File, relativePath: String): File {
        validateRelativePath(relativePath)
        val canonicalRoot = root.canonicalFile
        val child = File(canonicalRoot, relativePath).canonicalFile
        require(child.path.startsWith(canonicalRoot.path + File.separator)) {
            "Runtime path escapes installation root"
        }
        return child
    }

    private fun safeLexicalChild(root: Path, relativePath: String): Path {
        validateRelativePath(relativePath)
        val child = root.resolve(relativePath).normalize()
        require(child.startsWith(root) && child != root) { "Runtime path escapes installation root" }
        return child
    }

    private fun validateLinkTarget(linkPath: String, target: String) {
        require(target.isNotBlank() && target.length <= MAX_PATH_LENGTH) { "Invalid symlink target" }
        require(!target.startsWith("/") && !target.startsWith("\\\\") && !target.contains('\\\\')) {
            "Absolute or platform-specific symlink target rejected"
        }
        val root = Paths.get("/pcgame-runtime-root")
        val namespace = linkPath.substringBefore('/')
        val componentRoot = root.resolve(namespace)
        val link = root.resolve(linkPath).normalize()
        val resolved = link.parent.resolve(target).normalize()
        require(resolved.startsWith(componentRoot) && resolved != componentRoot) {
            "Symlink target escapes its runtime component"
        }
    }

    private fun validateRelativePath(path: String) {
        require(path.isNotBlank() && path.length <= MAX_PATH_LENGTH) { "Invalid runtime path" }
        require(!path.startsWith("/") && !path.startsWith("\\") && !path.contains('\\')) {
            "Absolute or platform-specific runtime path rejected"
        }
        val segments = path.split('/')
        require(segments.all { it.isNotEmpty() && it != "." && it != ".." && !it.contains(':') }) {
            "Unsafe runtime path: $path"
        }
    }

    private fun assetExists(path: String): Boolean =
        runCatching { assetManager.open(path).close(); true }.getOrDefault(false)

    private fun deleteTree(file: File) {
        if (!Files.exists(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        if (!Files.isSymbolicLink(file.toPath()) && file.isDirectory) file.listFiles()?.forEach(::deleteTree)
        if (!file.delete()) throw IllegalStateException("Cannot remove ${file.absolutePath}")
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun sha256(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private companion object {
        val processLock = Any()
        const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
        const val MAX_FILE_COUNT = 100_000
        const val MAX_PATH_LENGTH = 1024
        val REQUIRED_COMPONENTS = setOf("box64", "proton-redist", "glibc-rootfs")
        val SHA256 = Regex("^[0-9a-f]{64}$")
    }
}
