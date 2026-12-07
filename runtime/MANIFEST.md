# Runtime payload manifest contract

The bootstrap reads `assets/runtime/manifest.json`. Each regular payload file must exist at
`assets/runtime/payload/<path>`. Symlinks are represented in the manifest and recreated
only after all regular files have been copied.

## Required top-level fields

- `schemaVersion`: exactly `1`.
- `version`: immutable payload version string.
- `profileId`: exactly `proton-box64-x86_64`.
- `components`: must include `box64`, `proton-redist`, and `glibc-rootfs`.
- `files`: complete inventory of regular files and symlinks.

The bootstrap also requires these structural entries:
- `arm64-v8a/box64` as a regular executable file.
- `proton/proton` as the Proton launcher.
- An x86-64 `ld-linux-x86-64.so.2` entry below `rootfs/`.
- An x86-64 `libc.so.6` entry below `rootfs/`.

A manifest that omits any required component or structural entry is rejected. Do not generate
a manifest until the complete Proton redistributable and its matching x86-64 userspace are
present. A Box64-only manifest is intentionally invalid.

## Entry formats

Regular file:

```json
{
  "path": "arm64-v8a/box64",
  "type": "file",
  "size": 123456,
  "sha256": "64 lowercase hexadecimal characters",
  "executable": true
}
```

Relative symlink:

```json
{
  "path": "proton/example-link",
  "type": "symlink",
  "target": "../files/example-target"
}
```

Symlink targets must be relative and resolve inside the runtime root. Absolute paths,
backslash paths, cycles, broken links, duplicate entries, and entries nested below a symlink
are rejected. Symlink entries have no file digest; their exact relative target is checked.

## Example top-level shape

This is a schema illustration, not a distributable payload manifest:

```json
{
  "schemaVersion": 1,
  "version": "proton-11.0-3-pcgame-build",
  "profileId": "proton-box64-x86_64",
  "components": ["box64", "proton-redist", "glibc-rootfs"],
  "files": []
}
```

The example intentionally has an empty file list and will fail bootstrap validation.
