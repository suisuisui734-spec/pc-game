# Container subsystem

Each container represents one game-specific Wine prefix and launch profile. Persist a stable container ID, display name, runtime ID, prefix path, architecture, environment overrides, and graphics backend choice.

Validate all paths under app-owned storage. Do not share mutable Wine prefixes between simultaneous launches.
