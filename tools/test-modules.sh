#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/studio/flow
mapfile -t sources < <(find "$src"/{provider,match} -name '*.java' | sort)
sources+=(tests/PlatformModuleTest.java)
if [[ -n "${ECJ:-}" ]]; then
    compiler=(java -jar "$ECJ" -1.8)
else
    compiler=(javac --release 8)
fi
"${compiler[@]}" -encoding UTF-8 -d "$tmp" "${sources[@]}"
java -ea -cp "$tmp" studio.flow.PlatformModuleTest
