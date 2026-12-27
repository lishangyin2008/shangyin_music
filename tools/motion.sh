#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/check
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d out/check app/src/main/java/studio/flow/{Studio,Library,Brush,Icons}.java tools/{Preview,Walkthrough}.java
java -Djava.awt.headless=true -Xmx768m -cp out/check studio.flow.Walkthrough | ffmpeg -hide_banner -loglevel error -y -f rawvideo -pix_fmt bgr24 -video_size 824x1784 -framerate 30 -i pipe:0 -an -pix_fmt yuv420p -c:v libx264 -threads 3 -preset veryfast -crf 16 -movflags +faststart out/Flow-Motion.mp4
