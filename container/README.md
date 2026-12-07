# Container subsystem

A container represents one game-specific Wine prefix and launch profile.

## Minimal container data

Persist:
- stable container ID and display name;
- runtime ID and runtime version;
- prefix path under app-owned storage;
- target architecture (initially x86-64 only);
- validated environment overrides;
- graphics backend selection (system Vulkan by default);
- creation/update metadata.

Create Wine prefixes on demand from the selected verified Wine runtime. Do not ship pre-created prefixes or duplicate root filesystems inside each container. Multiple containers may reference one immutable runtime installation, but must never share a mutable Wine prefix during simultaneous launches.

Validate every resolved path remains inside the app-owned container directory. Use a per-prefix lock to prevent concurrent mutation. Container lookup should be keyed by stable ID (expected O(1)); listing/serialization is O(n).
