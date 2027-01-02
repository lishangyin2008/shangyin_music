#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
src=${1:-app/src/main/java/studio/flow}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mapfile -t deps < <(find "$src"/{provider,match} -name '*.java' | sort)
for name in DailyMix HomeDeckPage PlaylistSheet SearchPage ExportPlan ShuffleHistory CoverMist CoverLight PerceptualPalette AudioDsp Overlap MotionStyle PlaylistMix Bookmarks QualityPlan SoundProfile LyricStage SoundPanel WidePlayer NowPlayingPage PlayerScene; do
    if [[ -f "$src/$name.java" ]]; then deps+=("$src/$name.java"); fi
done
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$tmp" "$src"/{Spring,Theme,Lyrics,Listening,Navigation,LibraryMenus,ProfilePage,SettingsPage,ShelfPage,CollectionView,DownloadQueue,PlatformDeck,InteractionKit,DownloadsPage,Studio,Library,Brush,Icons,DownloadOptions}.java "${deps[@]}" tools/Bench.java
java -Xms256m -Xmx512m -cp "$tmp" studio.flow.Bench

if [[ -f "$src/PageWindow.java" ]]; then
    java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$tmp" "$src"/{PageWindow,NetworkGate}.java tools/PageMeasurement.java
    java -cp "$tmp" studio.flow.PageMeasurement
fi
