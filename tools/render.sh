#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
mkdir -p out/check
sourceDir=app/src/main/java/studio/flow
mapfile -t MATCH_SRCS < <(find "$sourceDir/match" -type f -name '*.java' | sort)
SRCS=("$sourceDir"/{Spring,Studio,Library,Icons,Brush,Ncm,PlaylistLink}.java "${MATCH_SRCS[@]}" tools/Preview.java tests/*Test.java)
if [[ -n "${ECJ:-}" ]]; then
  java -jar "$ECJ" -17 -encoding UTF-8 -d out/check "${SRCS[@]}"
else
  java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d out/check "${SRCS[@]}"
fi
java -ea -Djava.awt.headless=true -cp out/check studio.flow.FlowTest
java -Djava.awt.headless=true -cp out/check studio.flow.Preview "$@"
