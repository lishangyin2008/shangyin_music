#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/motion-classes
mapfile -t EXTRA_SRCS < <(find app/src/main/java/studio/flow/match app/src/main/java/studio/flow/provider -type f -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d out/motion-classes app/src/main/java/studio/flow/{CoverMist,CoverLight,PerceptualPalette,AudioDsp,MotionStyle,PlaylistMix,Bookmarks,Spring,Theme,Lyrics,Listening,Navigation,LibraryMenus,ProfilePage,SettingsPage,RecordingIndex,SmartMix,DailyMix,HomeDeckPage,PlaylistSheet,SearchPage,ShelfPage,CollectionView,Overlap,QualityPlan,SoundProfile,NowPlayingPage,PlayerScene,WidePlayer,SoundPanel,LyricStage,DownloadQueue,PlatformDeck,InteractionKit,DownloadsPage,Studio,ExportPlan,ShuffleHistory,Library,Brush,Icons,DownloadOptions}.java "${EXTRA_SRCS[@]}" tools/{Preview,Walkthrough}.java
java -Djava.awt.headless=true -Xmx768m -cp out/motion-classes studio.flow.Walkthrough | ffmpeg -hide_banner -loglevel error -y -f rawvideo -pix_fmt bgr24 -video_size 824x1784 -framerate 60 -i pipe:0 -an -pix_fmt yuv420p -c:v libx264 -threads 3 -preset veryfast -crf 17 -movflags +faststart out/Flow-Motion.mp4
