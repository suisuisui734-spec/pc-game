package dev.pcgame.runtime

import android.content.Context
import dev.pcgame.library.PcGame
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Starts a Proton x86-64 process through the bundled ARM64 Box64 executable.
 * Process creation alone does not prove that the game or graphics initialized.
 */
internal class ProtonGameLauncher(context: Context) {
    private val app = context.applicationContext
    private val runtimeRoot = File(app.filesDir, "pcgame/runtime/active")
    private val gamesRoot = File(app.filesDir, "pcgame/games")
    private val containersRoot = File(app.filesDir, "pcgame/containers")
    private val clientCompatRoot = File(app.filesDir, "pcgame/steam-client-compat")

    data class Session(
        val gameId: String,
        val pid: Int,
        val logFile: File,
        val prefixDirectory: File
    )

    private val running = ConcurrentHashMap<String, Process>()
    private val lock = Any()

    fun start(game: PcGame): Session = synchronized(lock) {
        require(GAME_ID.matches(game.id)) { "ID game tidak valid" }
        require(game.executablePath.endsWith(".exe", ignoreCase = true)) {
            "File yang dipilih bukan executable Windows"
        }

        val executable = File(game.executablePath).canonicalFile
        val gameDirectory = File(game.gameDirectory).canonicalFile
        val canonicalGamesRoot = gamesRoot.canonicalFile
        require(gameDirectory.isDirectory &&
            gameDirectory.path.startsWith(canonicalGamesRoot.path + File.separator)) {
            "Folder game tidak ditemukan di penyimpanan PC Game"
        }
        require(executable.isFile &&
            executable.path.startsWith(gameDirectory.path + File.separator)) {
            "Executable game berada di luar folder instalasi"
        }

        val expectedPrefix = File(containersRoot, game.id).canonicalFile
        val requestedPrefix = File(game.prefixPath).canonicalFile
        require(requestedPrefix == expectedPrefix) { "Lokasi prefix game tidak valid" }
        require(expectedPrefix.mkdirs() || expectedPrefix.isDirectory) {
            "Tidak dapat membuat direktori prefix game"
        }

        val box64 = File(runtimeRoot, "arm64-v8a/box64")
        val protonScript = File(runtimeRoot, "proton/proton")
        val protonDirectory = File(runtimeRoot, "proton")
        val rootfs = File(runtimeRoot, "rootfs")
        val python = listOf(
            File(rootfs, "usr/bin/python3"),
            File(rootfs, "usr/bin/python3.11"),
            File(rootfs, "usr/bin/python3.10"),
            File(rootfs, "bin/python3")
        ).firstOrNull { it.isFile && it.canExecute() }
            ?: throw IllegalStateException("Python x86-64 tidak ditemukan di glibc rootfs")

        require(box64.isFile && box64.canExecute()) { "Box64 ARM64 belum terpasang" }
        require(protonScript.isFile) { "Proton launcher belum terpasang" }
        require(File(rootfs, "lib64/ld-linux-x86-64.so.2").isFile ||
            File(rootfs, "lib/x86_64-linux-gnu/ld-linux-x86-64.so.2").isFile ||
            File(rootfs, "usr/lib64/ld-linux-x86-64.so.2").isFile
        ) { "Dynamic loader glibc x86-64 tidak ditemukan" }
        require(File(rootfs, "lib/x86_64-linux-gnu/libc.so.6").isFile ||
            File(rootfs, "usr/lib/x86_64-linux-gnu/libc.so.6").isFile ||
            File(rootfs, "usr/lib64/libc.so.6").isFile
        ) { "glibc libc.so.6 tidak ditemukan" }

        val logDirectory = File(expectedPrefix, "logs")
        val homeDirectory = File(expectedPrefix, "home")
        val tempDirectory = File(expectedPrefix, "tmp")
        listOf(logDirectory, homeDirectory, tempDirectory).forEach { directory ->
            require(directory.mkdirs() || directory.isDirectory) {
                "Tidak dapat membuat direktori ${directory.name}"
            }
        }
        require(clientCompatRoot.mkdirs() || clientCompatRoot.isDirectory) {
            "Tidak dapat membuat direktori kompatibilitas Proton"
        }

        val logFile = File(logDirectory, "proton-${System.currentTimeMillis()}.log")
        val libraryPaths = listOf(
            File(rootfs, "lib/x86_64-linux-gnu"),
            File(rootfs, "usr/lib/x86_64-linux-gnu"),
            File(rootfs, "lib64"),
            File(rootfs, "usr/lib64"),
            File(rootfs, "usr/lib"),
            File(protonDirectory, "files/lib"),
            File(protonDirectory, "files/lib64"),
            File(protonDirectory, "files/lib/wine"),
            File(protonDirectory, "files/lib64/wine")
        ).filter { it.isDirectory }.joinToString(File.pathSeparator) { it.absolutePath }

        val searchPaths = listOf(File(rootfs, "usr/bin"), File(rootfs, "bin"))
            .filter { it.isDirectory }.joinToString(File.pathSeparator) { it.absolutePath }

        val command = listOf(
            box64.absolutePath,
            python.absolutePath,
            protonScript.absolutePath,
            "run",
            executable.absolutePath
        )
        val builder = ProcessBuilder(command)
            .directory(gameDirectory)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile))

        builder.environment().apply {
            put("HOME", homeDirectory.absolutePath)
            put("TMPDIR", tempDirectory.absolutePath)
            put("PATH", searchPaths)
            put("BOX64_PATH", searchPaths)
            if (libraryPaths.isNotBlank()) put("BOX64_LD_LIBRARY_PATH", libraryPaths)
            put("STEAM_COMPAT_DATA_PATH", expectedPrefix.absolutePath)
            put("STEAM_COMPAT_CLIENT_INSTALL_PATH", clientCompatRoot.absolutePath)
            put("STEAM_COMPAT_TOOL_PATHS", protonDirectory.absolutePath)
            put("WINEPREFIX", File(expectedPrefix, "pfx").absolutePath)
            put("PROTON_LOG", "1")
            put("PROTON_LOG_DIR", logDirectory.absolutePath)
            put("WINEDEBUG", "-all")
            put("SteamAppId", "0")
            put("SteamGameId", "0")
        }

        require(!running.containsKey(game.id)) { "Game ini sudah berjalan" }
        val process = builder.start()
        running[game.id] = process
        waiter.execute {
            try {
                process.waitFor()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } finally {
                running.remove(game.id, process)
            }
        }
        Session(game.id, process.pid().toInt(), logFile, expectedPrefix)
    }

    fun isRunning(gameId: String): Boolean = running[gameId]?.isAlive == true

    fun stop(gameId: String): Boolean {
        val process = running[gameId] ?: return false
        process.destroy()
        return true
    }

    private companion object {
        val GAME_ID = Regex("^[0-9a-fA-F-]{36}$")
        val waiter = Executors.newCachedThreadPool { task ->
            Thread(task, "pcgame-process-waiter").apply { isDaemon = true }
        }
    }
}
