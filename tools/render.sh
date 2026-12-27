#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
mkdir -p out/check
sourceDir=app/src/main/java/studio/flow
if [[ -n "${ECJ:-}" ]]; then
  java -jar "$ECJ" -17 -encoding UTF-8 -d out/check "$sourceDir"/{Studio,Library,Icons,Brush,Ncm,PlaylistLink}.java tools/Preview.java tests/*Test.java
else
  java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d out/check "$sourceDir"/{Studio,Library,Icons,Brush,Ncm,PlaylistLink}.java tools/Preview.java tests/*Test.java
fi
java -ea -Djava.awt.headless=true -cp out/check studio.flow.FlowTest
java -Djava.awt.headless=true -cp out/check studio.flow.Preview "$@"
