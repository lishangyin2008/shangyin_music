#!/usr/bin/env bash
# Compare the working candidate with a second build using only committed files.
set -euo pipefail
cd "$(dirname "$0")/.."
source tools/emulator-jdk.sh
sha=$(git rev-parse --verify HEAD)
rc=${1:---rc-0160}
case "$rc" in
    --rc-0181) apk=out/Flow-0.18.1-unsigned.apk ;;
    --rc-0180) apk=out/Flow-0.18.0-unsigned.apk ;;
    --rc-0170) apk=out/Flow-0.17.0-unsigned.apk ;;
    --rc-0160) apk=out/Flow-0.16.0-unsigned.apk ;;
    *) exit 2 ;;
esac
python3 tools/prepare-0147.py "$rc" --unsigned
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git archive "$sha" app/src/main app/libs app/build.gradle tools/build.sh tools/prepare-0147.py | tar -x -C "$work"
(
    cd "$work"
    python3 tools/prepare-0147.py "$rc" --unsigned
)
cmp "$apk" "$work/$apk"
echo "PASS clean archive $sha matches working candidate"
sha256sum "$apk"
