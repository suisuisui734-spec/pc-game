#!/usr/bin/env bash
set -euo pipefail

ENGINE="${CONTAINER_ENGINE:-docker}"
OUTPUT=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --engine) ENGINE="$2"; shift 2 ;;
    --output) OUTPUT="$2"; shift 2 ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
done

if [[ -z "$OUTPUT" ]]; then
  echo "--output is required" >&2
  exit 2
fi
if ! command -v "$ENGINE" >/dev/null 2>&1; then
  echo "Container engine not found: $ENGINE" >&2
  exit 1
fi

OUTPUT="$(mkdir -p "$OUTPUT" && cd "$OUTPUT" && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$OUTPUT/rootfs"
rm -rf "$OUTPUT/rootfs"/* "$OUTPUT/rootfs"/.[!.]* "$OUTPUT/rootfs"/..?* 2>/dev/null || true

"$ENGINE" run --rm --platform linux/amd64 \
  -v "$OUTPUT:/pcgame-out" \
  ubuntu:22.04 \
  bash -euc '
    export DEBIAN_FRONTEND=noninteractive
    apt-get update
    apt-get install -y --no-install-recommends python3 ca-certificates libstdc++6 libgcc-s1
    rm -rf /var/lib/apt/lists/* /var/cache/apt/* /usr/share/doc/* /usr/share/man/* /usr/share/info/*
    tar --numeric-owner -C / -cpf /pcgame-out/rootfs.tar bin lib lib64 usr etc
  '

tar -C "$OUTPUT/rootfs" -xpf "$OUTPUT/rootfs.tar"
rm -f "$OUTPUT/rootfs.tar"
test -x "$OUTPUT/rootfs/usr/bin/python3"
test -e "$OUTPUT/rootfs/lib64/ld-linux-x86-64.so.2" || test -e "$OUTPUT/rootfs/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2"
test -e "$OUTPUT/rootfs/lib/x86_64-linux-gnu/libc.so.6" || test -e "$OUTPUT/rootfs/usr/lib/x86_64-linux-gnu/libc.so.6"
echo "x86-64 glibc rootfs prepared at $OUTPUT/rootfs"
du -sh "$OUTPUT/rootfs"
