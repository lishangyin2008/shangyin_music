#!/usr/bin/env bash
# Only run against a disposable API 28 CI emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
source tools/emulator-jdk.sh
pkg=studio.flow.music
version=$(sed -nE "s/^[[:space:]]*versionName '([^']+)'.*/\1/p" app/build.gradle)
baseline=downloads/Flow-0.14.6.apk
verify=(python3 tools/verify-0146.py --candidate "$baseline")
candidate=""
published=false
release=""
latest=""
next_release=""
system_release=""
ui_release=""
patch_release=""
desktop_release=""
shortcut=""
if [[ $# == 0 && ( "$version" == 0.21.0 || "$version" == 0.21.1 ) ]]; then
    if [[ "$version" == 0.21.1 ]]; then shortcut=downloads/Flow-0.21.1.apk; fi
    desktop_release=downloads/Flow-0.21.0.apk
    patch_release=downloads/Flow-0.20.1.apk
    ui_release=downloads/Flow-0.20.0.apk
elif [[ $# == 2 && "$1" == --upgrade-0201 && -n "$2" ]] || [[ $# == 0 && "$version" == 0.20.1 ]]; then
    patch_release=$(realpath -m "${2:-downloads/Flow-0.20.1.apk}")
    ui_release=downloads/Flow-0.20.0.apk
elif [[ $# == 2 && "$1" == --upgrade-0200 && -n "$2" ]] || [[ $# == 0 && "$version" == 0.20.0 ]]; then
    ui_release=$(realpath -m "${2:-downloads/Flow-0.20.0.apk}")
fi
if [[ -n "$ui_release" ]]; then
    system_release=downloads/Flow-0.18.1.apk
elif [[ $# == 2 && "$1" == --upgrade-0181 && -n "$2" ]] || [[ $# == 0 && "$version" == 0.18.1 ]]; then
    system_release=$(realpath -m "${2:-downloads/Flow-0.18.1.apk}")
fi
if [[ -n "$system_release" ]]; then
    next_release=downloads/Flow-0.18.0.apk
    latest=downloads/Flow-0.17.0.apk
    release=downloads/Flow-0.16.0.apk
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ $# == 2 && "$1" == --upgrade-0180 && -n "$2" ]] || [[ $# == 0 && "$version" == 0.18.0 ]]; then
    next_release=$(realpath -m "${2:-downloads/Flow-0.18.0.apk}")
    latest=downloads/Flow-0.17.0.apk
    release=downloads/Flow-0.16.0.apk
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ $# == 2 && "$1" == --upgrade-0170 && -n "$2" ]] || [[ $# == 0 && "$version" == 0.17.0 ]]; then
    latest=$(realpath -m "${2:-downloads/Flow-0.17.0.apk}")
    release=downloads/Flow-0.16.0.apk
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ $# == 2 && "$1" == --upgrade-0160 && -n "$2" ]]; then
    release=$(realpath -m "$2")
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ $# == 2 && "$1" == --upgrade-0147 && -n "$2" ]]; then
    candidate=$(realpath -m "$2")
elif [[ $# != 0 ]]; then
    echo "usage: bash tools/smoke-api28.sh [--upgrade-0147 signed.apk | --upgrade-0160 signed.apk | --upgrade-0170 signed.apk | --upgrade-0180 signed.apk | --upgrade-0181 signed.apk | --upgrade-0200 signed.apk | --upgrade-0201 signed.apk]" >&2
    exit 2
elif [[ "$version" == 0.16.0 ]]; then
    release=downloads/Flow-0.16.0.apk
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ "$version" == 0.14.7 ]]; then
    candidate=downloads/Flow-0.14.7.apk
    published=true
elif [[ "$version" != 0.14.6 ]]; then
    echo "Update the signed upgrade path for $version" >&2
    exit 2
fi
unsigned=out/Flow-0.14.7-unsigned.apk
"${verify[@]}"
if [[ -n "$candidate" ]]; then
    "${verify[@]}" --successor "$candidate"
    test ! "$candidate" -ef "$unsigned"
    if [[ "$published" == true ]]; then
        # Historical release: pin the entire signed file, not the new development DEX.
        comparison=(--published-0147)
    else
        # Explicit candidates must still match a fresh build of the supplied source.
        python3 tools/prepare-0147.py --unsigned
        comparison=(--against "$unsigned")
    fi
    "${verify[@]}" --successor "$candidate" "${comparison[@]}"
fi
if [[ -n "$release" ]]; then
    # Reject the old release, previews and missing signatures before any install.
    rc=(--successor "$candidate" --release-0160 "$release")
    if [[ $# == 0 || -n "$latest" ]]; then
        rc+=(--published-0160)
    else
        python3 tools/prepare-0147.py --rc-0160 --unsigned
        rc+=(--against out/Flow-0.16.0-unsigned.apk)
    fi
    "${verify[@]}" "${rc[@]}"
fi
if [[ -n "$latest" ]]; then
    test ! "$latest" -ef out/Flow-0.17.0-unsigned.apk
    final=(--successor "$candidate" --release-0160 "$release" --release-0170 "$latest")
    if [[ -n "$next_release" ]]; then
        final+=(--published-0170)
        next_args=(--successor "$candidate" --release-0160 "$release" --release-0170 "$latest" --release-0180 "$next_release")
        if [[ -n "$system_release" || ( $# == 0 && "${GITHUB_REF_NAME:-}" == feat/android-0181-system-media ) ]]; then
            next_args+=(--published-0180)
            if [[ -z "$ui_release" ]]; then
                bash tools/rebuild-0160.sh --rc-0181
            fi
            if [[ -n "$system_release" ]]; then
                system_args=(--successor "$candidate" --release-0160 "$release" --release-0170 "$latest"
                    --release-0180 "$next_release" --release-0181 "$system_release")
                if [[ -n "$ui_release" ]]; then
                    mkdir -p out
                    curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.37.0/ecj-3.37.0.jar -o out/ecj-3.37.0.jar
                    FLOW_ECJ_0200="$PWD/out/ecj-3.37.0.jar" bash tools/build.sh --unsigned
                    ui_args=("${system_args[@]}" --release-0200 "$ui_release")
                    if [[ -n "$patch_release" ]]; then
                        patch_args=("${ui_args[@]}" --release-0201 "$patch_release" --against out/android/unsigned.apk)
                        if [[ -n "$desktop_release" ]]; then
                            desktop_args=("${patch_args[@]}" --release-0210 "$desktop_release")
                            if [[ -n "$shortcut" ]]; then
                                shortcut_args=("${desktop_args[@]}" --release-0211 "$shortcut")
                                "${verify[@]}" "${shortcut_args[@]}"
                                desktop_args=("${ui_args[@]}" --release-0201 "$patch_release" --release-0210 "$desktop_release" --published-0210)
                            fi
                            "${verify[@]}" "${desktop_args[@]}"
                            patch_args=("${ui_args[@]}" --release-0201 "$patch_release" --published-0201)
                        fi
                        "${verify[@]}" "${patch_args[@]}"
                        ui_args+=(--published-0200)
                    else
                        ui_args+=(--against out/android/unsigned.apk)
                    fi
                    "${verify[@]}" "${ui_args[@]}"
                    system_args+=(--published-0181)
                else
                    system_args+=(--against out/Flow-0.18.1-unsigned.apk)
                fi
                "${verify[@]}" "${system_args[@]}"
            else
                mkdir -p out/api28
                cp out/Flow-0.18.1-unsigned.apk out/api28/
                echo "SKIP 39 -> 40: independent preview only, no signed 0.18.1."
            fi
        else
            bash tools/rebuild-0160.sh --rc-0180
            next_args+=(--against out/Flow-0.18.0-unsigned.apk)
        fi
        "${verify[@]}" "${next_args[@]}"
    elif [[ $# == 0 && "${GITHUB_REF_NAME:-}" == feat/android-018-recordings ]]; then
        final+=(--published-0170)
        # Never install the unsigned 0.18.0 build as an upgrade.
        python3 tools/prepare-0147.py --rc-0180 --unsigned
        mkdir -p out/api28
        cp out/Flow-0.18.0-unsigned.apk out/api28/
        echo "SKIP 38 -> 39: independent preview only, no signed 0.18.0."
    else
        python3 tools/prepare-0147.py --rc-0170 --unsigned
        final+=(--against out/Flow-0.17.0-unsigned.apk)
    fi
    "${verify[@]}" "${final[@]}"
fi
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 28
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
if adb shell pm list packages | tr -d '\r' | grep -Fx "package:$pkg"; then
    echo "Use a fresh emulator. Refusing to replace an existing installation." >&2
    exit 1
fi
mkdir -p out/api28
adb shell wm size 412x892
adb shell wm density 160
adb shell input keyevent 82
adb logcat -c
launch(){
    adb shell am start -W -n "$pkg/studio.flow.Main"
    sleep 3
    adb shell pidof "$pkg"
}
capture(){
    adb exec-out screencap -p >"out/api28/$1.png"
    test -s "out/api28/$1.png"
}
identity(){
    adb shell dumpsys package "$pkg" | grep -E 'firstInstallTime=|userId=' | tr -d '\r'
}
# An unsigned artifact proves the build only. It is never installed or used for an upgrade.
if [[ -z "$candidate" && "${GITHUB_REF_NAME:-}" == "feat/android-0147-fixed-shuffle" ]]; then
    python3 tools/prepare-0147.py --unsigned
fi
# Exercise this branch in its own sandbox before the historical release checks.
if [[ $# == 0 && ( "${GITHUB_REF_NAME:-}" == feat/android-0181-system-media || "${GITHUB_REF_NAME:-}" == "feat/android-017-motion" || "${GITHUB_REF_NAME:-}" == feat/android-018-recordings ) ]] ||
   [[ -z "$candidate" && ( "${GITHUB_REF_NAME:-}" == "feat/android-0147-fixed-shuffle" ||
       "${GITHUB_REF_NAME:-}" == "feat/android-0145-architecture" ||
       "${GITHUB_REF_NAME:-}" == "feat/android-p0-1229-history-export" ) ]]; then
    source tools/preview-version.sh
    bash tools/build.sh
    bash tools/check-apk.sh
    if [[ "${GITHUB_REF_NAME:-}" == "feat/android-017-motion" ]]; then
        # Ensure an unsigned-only rebuild matches the actual input to preview signing.
        sha256sum out/android/preview-unsigned.apk >out/api28/preview.sha256
        bash tools/build.sh --preview-unsigned
        sha256sum -c out/api28/preview.sha256
        python3 tools/prepare-0147.py --rc-0170 --unsigned
        cp out/Flow-0.17.0-unsigned.apk out/api28/
        bash tools/test-0170-gate.sh
    fi
    if [[ "${GITHUB_REF_NAME:-}" == "feat/android-0147-fixed-shuffle" ]]; then
        bash tools/test-0147-gate.sh
    fi
    adb install out/android/Flow.apk
    if [[ "$preview_package" == studio.flow.music.preview01811 ]]; then bash tools/probe-playback.sh --calendar28; bash tools/probe-playback.sh --system28; fi
    bash tools/probe-playback.sh
    if [[ "$preview_package" == studio.flow.music.preview01811 ]]; then
        bash tools/probe-playback.sh --dock28
        bash tools/probe-playback.sh --seek28
        bash tools/probe-playback.sh --recordings28
        bash tools/probe-playback.sh --together28
    fi
    adb shell am force-stop "$preview_package"
fi
adb install downloads/Flow-0.8.0.apk
launch
before=$(identity)
grep -q "firstInstallTime=" <<<"$before"
grep -q "userId=" <<<"$before"
# Toggle the first demo's favorite on the old build, then restart after update.
capture initial
adb shell input tap 282 733
sleep 3
capture baseline
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.8.2.apk
test "$before" = "$(identity)"
launch
capture prior
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.8.3.apk
test "$before" = "$(identity)"
launch
capture previous
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.0.apk
test "$before" = "$(identity)"
launch
capture v090
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.2.apk
test "$before" = "$(identity)"
launch
capture v092
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.6.apk
test "$before" = "$(identity)"
launch
capture v096
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.6.1.apk
test "$before" = "$(identity)"
launch
capture v0961
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.7.apk
test "$before" = "$(identity)"
launch
capture v097
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.8.apk
test "$before" = "$(identity)"
launch
capture v098
adb shell am force-stop "$pkg"
for prior in 0.12.0 0.13.0 0.13.1 0.14.3; do
  adb install -r "downloads/Flow-$prior.apk"
  test "$before" = "$(identity)"
  launch
  adb shell am force-stop "$pkg"
done
# Always prove the exact previous signed APK and an actual write by 0.14.5.
adb install -r downloads/Flow-0.14.5.apk
test "$before" = "$(identity)"
python3 tools/verify-0146.py --installed
launch
capture v0145
adb shell input tap 282 733
sleep 3
capture v0145Off
adb shell input tap 282 733
sleep 3
adb shell am force-stop "$pkg"
launch
capture v0145Restart
java -Djava.awt.headless=true tools/CheckFavorite.java out/api28 --seed-0145

adb shell am force-stop "$pkg"
adb install -r "$baseline"
test "$before" = "$(identity)"
"${verify[@]}" --installed
launch
capture v0146
adb shell am force-stop "$pkg"
launch
test "$before" = "$(identity)"
capture v0146Restart
java -Djava.awt.headless=true tools/CheckFavorite.java out/api28 --after-0146
if [[ -n "$candidate" ]]; then
    adb shell am force-stop "$pkg"
    adb install -r "$candidate"
    test "$before" = "$(identity)"
    "${verify[@]}" --successor "$candidate" "${comparison[@]}" --installed
    launch
    capture v0147
    adb shell am force-stop "$pkg"
    launch
    test "$before" = "$(identity)"
    capture v0147Restart
    java -Djava.awt.headless=true tools/CheckFavorite.java out/api28 --after-0147
else
    echo "SKIP 0.14.6 -> 0.14.7: no signed 0.14.7 supplied."
fi
upgrade_release(){
    local from=$1 to=$2 file=$3
    shift 3
    # Write on the previous version. Check bytes and identity before first launch.
    adb shell input tap 282 733
    sleep 3
    capture "v${from}Off"
    adb shell input tap 282 733
    sleep 3
    adb shell am force-stop "$pkg"
    launch
    capture "v${from}Seed"
    java -Djava.awt.headless=true tools/CheckFavorite.java out/api28 "--seed-$from"
    adb shell am force-stop "$pkg"
    adb install -r "$file"
    test "$before" = "$(identity)"
    "${verify[@]}" "$@" --installed
    launch
    capture "v$to"
    adb shell am force-stop "$pkg"
    launch
    test "$before" = "$(identity)"
    capture "v${to}Restart"
    java -Djava.awt.headless=true tools/CheckFavorite.java out/api28 "--after-$to"
}
if [[ -n "$release" ]]; then
    upgrade_release 0147 0160 "$release" "${rc[@]}"
fi
if [[ -n "$latest" ]]; then
    upgrade_release 0160 0170 "$latest" "${final[@]}"
else
    echo "SKIP 37 -> 38: no signed 0.17.0 supplied. Preview is isolated."
fi
if [[ -n "$next_release" ]]; then
    upgrade_release 0170 0180 "$next_release" "${next_args[@]}"
fi
if [[ -n "$system_release" ]]; then
    upgrade_release 0180 0181 "$system_release" "${system_args[@]}"
fi
if [[ -n "$ui_release" ]]; then
    upgrade_release 0181 0200 "$ui_release" "${ui_args[@]}"
fi
if [[ -n "$patch_release" ]]; then
    upgrade_release 0200 0201 "$patch_release" "${patch_args[@]}"
fi
if [[ -n "$desktop_release" ]]; then
    upgrade_release 0201 0210 "$desktop_release" "${desktop_args[@]}"
    echo "PASS signed 0.20.1 -> 0.21.0 upgrade and restart"
fi
if [[ -n "$shortcut" ]]; then upgrade_release 0210 0211 "$shortcut" "${shortcut_args[@]}"; fi
capture upgraded
java -Djava.awt.headless=true tools/CheckFavorite.java out/api28
adb shell input tap 180 245
sleep 3
capture player
adb shell dumpsys media_session >out/api28/session.txt
grep -F "$pkg" out/api28/session.txt
awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
    ours && /state=PlaybackState .*state=3,/ {print; playing=1}
    END {exit !playing}' out/api28/session.txt
adb shell input tap 373 52
sleep 3
capture menu
# Save the demo album, pull out its sleeve, then play its second track.
# Verified by AlbumEntryTest. The old y=737 toggles skip-unavailable.
adb shell input tap 202 801
sleep 3
capture records
adb shell input tap 194 270
sleep 3
capture sleeve
adb shell input tap 122 647
sleep 3
capture second
adb shell dumpsys media_session >out/api28/second.txt
grep -F '红色时差' out/api28/second.txt
awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
    ours && /state=PlaybackState .*state=3,/ {playing=1}
    END {exit !playing}' out/api28/second.txt
echo "PASS album second track playing"
adb shell input keyevent 4
sleep 3
adb shell input tap 374 54
sleep 3
capture settings
adb shell input tap 155 241
sleep 2
capture motionEditor
adb shell input keyevent 4
sleep 1
adb shell input keyevent 4
sleep 1
adb shell input tap 252 805
sleep 2
adb shell input tap 206 112
sleep 2
adb shell input tap 301 175
sleep 3
capture calendar
adb shell pidof "$pkg"
adb logcat -b crash -d >out/api28/crash.txt
if grep -F "$pkg" out/api28/crash.txt; then exit 1; fi
if [[ -n "$patch_release" ]]; then
    echo "PASS signed 0.20.0 / 41 -> 0.20.1 / 42, same identity, favorite after restart and second track playing"
elif [[ -n "$ui_release" ]]; then
    echo "PASS signed 0.18.1 / 40 -> 0.20.0 / 41, same identity, favorite after restart and second track playing"
elif [[ -n "$system_release" ]]; then
    echo "PASS signed 0.18.0 / 39 -> 0.18.1 / 40, same identity, favorite after restart and second track playing"
elif [[ -n "$next_release" ]]; then
    echo "PASS signed 0.17.0 / 38 -> 0.18.0 / 39, same identity, favorite after restart and second track playing"
elif [[ -n "$latest" ]]; then
    echo "PASS signed 0.16.0 / 37 -> 0.17.0 / 38, same identity, favorite after restart and second track playing"
elif [[ -n "$release" ]]; then
    echo "PASS signed 0.14.7 / 36 -> 0.16.0 / 37, same identity, favorite after restart and second track playing"
elif [[ -n "$candidate" ]]; then
    echo "PASS signed 0.14.6 / 35 -> 0.14.7 / 36, same identity, favorite after restart and second track playing"
else
    echo "PASS historical chain through 0.14.6 / 35 only, stable identity, favorite and playback"
fi
# A preview is isolated from the release. Exercise its decoder and new rack too.
if [[ -z "$candidate" && "${FLOW_TEST_PREVIEW:-0}" == "1" ]]; then
    adb shell am force-stop "$pkg"
    source tools/preview-version.sh
    pkg=$preview_package
    bash tools/build.sh
    bash tools/check-apk.sh
    adb install out/android/Flow.apk
    launch
    adb shell input tap 180 245
    sleep 3
    capture previewPlaying
    adb shell input tap 373 52
    sleep 3
    capture previewMenu
    # Verified by AlbumEntryTest. The old y=737 toggles skip-unavailable.
    adb shell input tap 202 801
    sleep 3
    capture previewRack
    adb shell input tap 194 270
    sleep 3
    capture previewDisc
    adb shell input tap 122 647
    sleep 3
    capture previewSecond
    adb shell dumpsys media_session >out/api28/previewSession.txt
    awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
        ours && /state=PlaybackState .*state=3,/ {playing=1}
        ours && /红色时差/ {second=1}
        END {exit !(playing && second)}' out/api28/previewSession.txt
    adb shell pidof "$pkg"
    echo "PASS preview playback, record sleeve and second track"
fi
if [[ -n "$shortcut" ]]; then bash tools/smoke-overlay.sh; fi
