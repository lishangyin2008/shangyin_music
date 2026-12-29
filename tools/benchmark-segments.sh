#!/usr/bin/env bash
# Read the previous implementation from the named release or an explicit source tree.
set -euo pipefail
cd "$(dirname "$0")/.."
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
src=app/src/main/java/studio/flow
for version in base candidate; do
    d="$dir/$version"; mkdir "$d"
    if [[ "$version" == base ]]; then
        for file in AudioWindow NetworkGate; do
            if [[ -n "${1:-}" ]]; then cp "$1/$src/$file.java" "$d/"
            else git show "ba9a8868dbce3e20691d5e8fe326f52ad310f1bb:$src/$file.java" >"$d/$file.java"; fi
        done
        cp tools/ByteBench.java.in "$d/ByteBench.java"
    else
        cp "$src"/{AudioWindow,NetworkGate,SegmentCache}.java "$d/"
        sed 's@/\*TAG\*/@,"same-path","\\"versionA\\"",true@;s@/\*ROOT\*/@,root,track,"user"@' tools/ByteBench.java.in > "$d/ByteBench.java"
    fi
    java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$d" "$d"/*.java
    echo "$version · synthetic 256 KiB · open 3 ms · read 4 ms"
    java -Xms64m -Xmx64m -cp "$d" studio.flow.ByteBench
done
