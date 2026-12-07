# Runtime subsystem

Wine/Proton binaries are not embedded in the APK. The runtime manager must provide:
1. Versioned runtime manifests.
2. HTTPS download to a temporary .part file.
3. SHA-256 verification before extraction.
4. Archive path validation (reject absolute paths, parent traversal, and unsafe links).
5. Free-space checks and extraction into a staging directory.
6. Atomic activation with rollback on failure.

This branch does not yet include runtime archives or the installer implementation.
