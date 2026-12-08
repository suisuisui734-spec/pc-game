package dev.pcgame

internal object NativeBridge {
    private val loaded = runCatching { System.loadLibrary("pcgame_core") }.isSuccess

    fun buildInfo(): String =
        if (loaded) nativeBuildInfo() else "Native core gagal dimuat"

    fun hostAbi(): String =
        if (loaded) nativeHostAbi() else android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

    fun hasVulkanLoader(): Boolean = loaded && nativeHasVulkanLoader()

    fun vulkanDeviceSummary(): String =
        if (loaded) nativeVulkanDeviceSummary() else "Native core tidak tersedia"

    private external fun nativeBuildInfo(): String
    private external fun nativeHostAbi(): String
    private external fun nativeHasVulkanLoader(): Boolean
    private external fun nativeVulkanDeviceSummary(): String
}
