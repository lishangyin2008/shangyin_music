#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
mkdir -p out/check
sourceDir=app/src/main/java/studio/flow
mapfile -t EXTRA_SRCS < <(find "$sourceDir/match" "$sourceDir/provider" -type f -name '*.java' | sort)
SRCS=("$sourceDir"/{CalendarMonth,MediaProgress,SmartMix,ListenMeter,RecordingIndex,CoverMist,CoverLight,PerceptualPalette,AudioDsp,PlaybackResolver,SegmentCache,PlaybackMetrics,AudioWindow,MotionStyle,PlaylistMix,Bookmarks,NetworkGate,PageWindow,Spring,Theme,Lyrics,Listening,Navigation,LibraryMenus,ProfilePage,SettingsPage,DailyMix,HomeDeckPage,PlaylistSheet,SearchPage,SearchController,ExternalPlaylistSync,MainRouter,TogetherAlignment,TogetherPcm,CompletionEvidence,Diagnostics,ShelfPage,CollectionView,Overlap,QualityPlan,SoundProfile,NowPlayingPage,PlayerScene,WidePlayer,SoundPanel,LyricStage,DownloadQueue,PlatformDeck,InteractionKit,DownloadsPage,Studio,ExportPlan,ExportBatch,ShuffleHistory,Library,Icons,Brush,MediaKind,PlaylistLink,DownloadOptions,Mp3Encoder}.java "${EXTRA_SRCS[@]}" tools/Preview.java tools/CoverFixtures.java tests/*Test.java)
if [[ -n "${ECJ:-}" ]]; then
  java -jar "$ECJ" -17 -encoding UTF-8 -cp app/libs/jump3r-1.0.5.jar -d out/check "${SRCS[@]}"
else
  java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp app/libs/jump3r-1.0.5.jar -d out/check "${SRCS[@]}"
fi
java -ea -Djava.awt.headless=true -cp "out/check:app/libs/jump3r-1.0.5.jar" studio.flow.FlowTest
java -ea -cp out/check studio.flow.PlatformModuleTest
java -ea -cp out/check studio.flow.provider.kugou.KugouProtocolParserTest
java -ea -cp out/check studio.flow.provider.qishui.QishuiProtocolParserTest
for suite in KugouModule QishuiModule SettingsPage SoundPanel DownloadsPage; do
    java -ea -Djava.awt.headless=true -cp "out/check:app/libs/jump3r-1.0.5.jar" "studio.flow.${suite}Test"
done
java -ea -cp out/check studio.flow.InteractionKitTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.PlatformDeckTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.SearchMotionTest
java -ea -cp out/check studio.flow.RecordingIndexTest
java -ea -cp out/check studio.flow.ListenMeterTest
java -ea -cp out/check studio.flow.MediaProgressTest
java -ea -cp out/check studio.flow.CalendarMonthTest
java -ea -cp out/check studio.flow.SmartMixTest
java -ea -cp out/check studio.flow.PlaybackMetricsTest
java -ea -cp out/check studio.flow.OverlapTest
java -ea -cp out/check studio.flow.SegmentCacheTest
java -ea -cp out/check studio.flow.ResolverTest
java -ea -cp out/check studio.flow.V120Test
java -ea -cp out/check studio.flow.CoverLightTest
java -ea -cp out/check studio.flow.CoverMistTest
java -ea -cp out/check studio.flow.ShuffleTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.AlbumEntryTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.ExportPlanTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.DockTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.ShelfSeekTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.DailyMixTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.SearchTest
java -ea -cp out/check studio.flow.SearchControllerTest
java -ea -cp out/check studio.flow.ExternalPlaylistSyncTest
java -ea -cp out/check studio.flow.MainRouterTest
java -ea -cp out/check studio.flow.CompletionTest
java -ea -cp out/check studio.flow.TogetherPcmTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.NowPlayingTest
java -ea -cp out/check studio.flow.DiagnosticsTest
java -ea -cp out/check studio.flow.SearchRaceTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.PlayerReturnTest
java -ea -cp "out/check:app/libs/jump3r-1.0.5.jar" studio.flow.ExportBatchTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.ArchitectureBaselineTest
java -ea -Djava.awt.headless=true -cp out/check studio.flow.PlaylistSheetTest
if [[ "${1:-}" != --test-only ]]; then
    java -Djava.awt.headless=true -cp "out/check:app/libs/jump3r-1.0.5.jar" studio.flow.Preview "$@"
fi
