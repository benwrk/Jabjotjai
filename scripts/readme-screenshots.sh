#!/bin/sh
# Takes the README's screenshots on an emulator, the app fed by the fake sensor the instrumented
# tests use (decision 0021), and writes them to docs/screenshots.
#
#   sh scripts/readme-screenshots.sh SERIAL RECORDINGS
#
# SERIAL is a running emulator's adb serial, on a userdebug image; RECORDINGS a folder holding the
# raw files named below, copied off the test phone. Run it from the root of a checkout of the
# version the README describes: it builds and installs that checkout's debug app and its tests,
# uninstalling the app from the emulator first, so it refuses anything that is not an emulator.
#
# The pictures show one night of real recordings, chosen by the owner on 2026-11-30, each copied
# with the sensor's identity replaced by the fake sensor's, so the real sensor's ID, serial number
# and address never leave the folder. Main lists them; one is viewed; and the long one, cut short
# at 05:30, is resumed live with the fake sensor a minute later on the emulator's clock, so its
# heart-rate and RR rows show the real night up to the break. The fake replays a 37-second
# reference recording, so live waveforms are real data, and the test times each picture to miss
# the second of silence between its passes. ReadmeScreenshots drives the app; ffmpeg turns its
# clips into GIFs.
#
# Only POSIX sh, sed, awk, grep and tr features, so it behaves the same under Git for Windows and
# Linux.

set -eu

# Git for Windows rewrites an argument that starts with / into a Windows path before running a
# program, which would turn device paths into folders under its own install directory.
export MSYS_NO_PATHCONV=1

serial=${1:?usage: sh scripts/readme-screenshots.sh SERIAL RECORDINGS}
recordings=${2:?usage: sh scripts/readme-screenshots.sh SERIAL RECORDINGS}
package=com.benwrk.jabjotjai
adb_tool=${ANDROID_HOME:+$ANDROID_HOME/platform-tools/}adb
screenshots=docs/screenshots

# The night of 28 November 2026, Bangkok time. 78b7 and 88ce are one recording, 03:38 to 04:02,
# resumed once after an update; cbb4 is a short one; 68c3 ran from 04:51 to 13:23.
listed="20261127T203614Z-cbb4 20261127T203806Z-78b7 20261127T204441Z-88ce 20261127T210259Z-3dd2"
viewed_start=03:38
night=20261127T215128Z-68c3
# 05:30:00 Bangkok, where the night is cut; the emulator's clock is set just after it.
night_cut_ms=1795818600000
resume_at_ms=1795818605000

# The fake sensor's identity (FakeSensor), and its system ID as the sensor would report it.
fake_id=0FA4E001
fake_address=02:00:00:00:00:01
fake_system_id=020000FFFE000001

adb() { "$adb_tool" -s "$serial" "$@"; }
die() { printf 'readme-screenshots: %s\n' "$*" >&2; exit 1; }
say() { printf 'readme-screenshots: %s\n' "$*"; }

case $serial in emulator-*) ;; *) die "$serial is not an emulator's serial" ;; esac
[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || die "$serial does not report itself as an emulator"
for segment in $listed $night; do
    [ -f "$recordings/$segment.jsonl" ] || die "no $segment.jsonl in $recordings"
done
ffmpeg=${FFMPEG:-ffmpeg}
"$ffmpeg" -version > /dev/null 2>&1 || die "ffmpeg is needed to make the GIFs; name it in FFMPEG if it is not on the path"
adb root > /dev/null
adb wait-for-device

# Relative, under the build folder: adb and ffmpeg may be Windows programs, which cannot open a
# /tmp path and are not handed a translated one, path conversion being off.
mkdir -p app/build
work=$(mktemp -d app/build/readme-screenshots.XXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/seed" "$work/out"

# Writes $1's files, the segment and any ending note, to the seed folder with the sensor's identity
# replaced, reading that identity from the segment's own header; fails if any of it is left.
anonymise() {
    header=$(head -n 1 "$recordings/$1.jsonl")
    id=$(printf '%s' "$header" | sed -n 's/.*"sensor":{"id":"\([^"]*\)".*/\1/p')
    address=$(printf '%s' "$header" | sed -n 's/.*"sensor":{[^}]*"address":"\([^"]*\)".*/\1/p')
    [ -n "$id" ] && [ -n "$address" ] || die "$1 names no sensor ID and address"
    bare=$(printf '%s' "$address" | tr -d ':')
    system_id=$(printf '%s' "$bare" | cut -c1-6)FFFE$(printf '%s' "$bare" | cut -c7-12)
    for file in "$recordings/$1.jsonl" "$recordings/$1.ending.json"; do
        [ -f "$file" ] || continue
        seeded=$work/seed/$(basename "$file")
        sed -e "s/$id/$fake_id/g" -e "s/$address/$fake_address/g" -e "s/$system_id/$fake_system_id/g" "$file" > "$seeded"
        # Fixed strings, each case spelled out: Git for Windows' grep 3.0 aborts on -i with more
        # than one pattern, and an abort must not pass for "not found".
        status=0
        grep -q -F -e "$id" -e "$address" -e "$system_id" -e "$bare" \
            -e "$(lower "$id")" -e "$(lower "$address")" -e "$(lower "$system_id")" -e "$(lower "$bare")" "$seeded" || status=$?
        case $status in
            0) die "$(basename "$file") still names the real sensor" ;;
            1) ;;
            *) die "could not check $(basename "$file") for the real sensor" ;;
        esac
    done
}
lower() { printf '%s' "$1" | tr 'A-F' 'a-f'; }

say "copying the night's recordings, the sensor's identity replaced"
for segment in $listed $night; do anonymise "$segment"; done
# The night, cut at night_cut_ms: its header, then every line until one was received later.
awk -v cut="$night_cut_ms" 'NR == 1 { print; next } { if (match($0, /"wall_ms":[0-9]+/) && substr($0, RSTART + 10, RLENGTH - 10) + 0 > cut) exit; print }' \
    "$work/seed/$night.jsonl" > "$work/night.jsonl"
mv "$work/night.jsonl" "$work/seed/$night.jsonl"
grep -q '"type":"end"' "$work/seed/$night.jsonl" && die "the cut night still ends properly"

say "building and installing the app and its tests"
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain > "$work/gradle.log" 2>&1 || die "the build failed; see its log"
adb uninstall "$package" > /dev/null 2>&1 || true
adb uninstall "$package.test" > /dev/null 2>&1 || true
adb install app/build/outputs/apk/debug/app-debug.apk > /dev/null
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk > /dev/null

say "seeding the recordings"
adb shell run-as "$package" mkdir -p files/raw
for file in "$work"/seed/*; do
    # One string: adb joins its arguments into a single command line for the device's shell, so
    # the redirection must reach run-as's own shell quoted.
    adb exec-in "run-as $package sh -c 'cat > files/raw/$(basename "$file")'" < "$file"
    [ "$(adb shell run-as "$package" stat -c %s "files/raw/$(basename "$file")" | tr -d '\r')" = "$(wc -c < "$file" | tr -d ' ')" ] ||
        die "$(basename "$file") was not copied whole"
done

say "setting the emulator up like the test phone, and its clock"
# Gesture navigation, dates written the British way, and the app let off battery optimisation, as
# on the test phone; without the last, the monitor shows its amber warning.
adb shell "cmd overlay enable com.android.internal.systemui.navbar.gestural"
adb shell cmd locale set-app-locales "$package" --locales en-GB
adb shell cmd deviceidle whitelist "+$package" > /dev/null
# Marks Android's one-time notice about full screen as seen; it would cover the locked monitor.
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Asia/Bangkok
adb shell settings put system time_12_24 24
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false > /dev/null
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e mobile hide > /dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null
adb shell rm -rf /sdcard/readme-screenshots
adb shell cmd alarm set-time "$resume_at_ms"

say "taking the screenshots, which takes about six minutes"
adb shell am instrument -w -e readmeScreenshots true -e night "$night" -e viewedStart "$viewed_start" \
    -e class com.benwrk.jabjotjai.ReadmeScreenshots "$package.test/com.benwrk.jabjotjai.JabjotjaiTestRunner" > "$work/instrument.log" 2>&1 || true
grep -q '^OK (1 test)' "$work/instrument.log" || { cat "$work/instrument.log" >&2; die "ReadmeScreenshots did not pass"; }
[ -n "$(adb shell run-as "$package" ls files/readme-screenshots 2> /dev/null | tr -d '\r')" ] ||
    die "ReadmeScreenshots passed without taking a picture: was it skipped?"

say "copying them off the emulator"
for name in $(adb shell run-as "$package" ls files/readme-screenshots | tr -d '\r'); do
    adb exec-out run-as "$package" cat "files/readme-screenshots/$name" > "$work/out/$name"
done
for name in $(adb shell ls /sdcard/readme-screenshots | tr -d '\r'); do
    adb exec-out cat "/sdcard/readme-screenshots/$name" > "$work/out/$name"
done

say "cropping the screens that end high up, and making the GIFs"
# Each to the height its content needs on the emulator's 1080 x 2400 screen, as seen on 2026-11-30.
for crop in strap-picker:1100 main:1400 recording-page:1700; do
    name=${crop%:*}
    "$ffmpeg" -loglevel error -y -i "$work/out/$name.png" -vf "crop=in_w:${crop#*:}:0:0" "$work/out/$name-cropped.png"
    mv "$work/out/$name-cropped.png" "$work/out/$name.png"
done
for clip in "$work"/out/*.mp4; do
    "$ffmpeg" -loglevel error -y -i "$clip" \
        -vf "fps=15,scale=900:-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer" \
        "$work/out/$(basename "$clip" .mp4).gif"
done

mkdir -p "$screenshots"
for file in "$work"/out/*.png "$work"/out/*.gif; do cp "$file" "$screenshots/"; done
say "wrote $(ls "$work"/out/*.png "$work"/out/*.gif | wc -l | tr -d ' ') files to $screenshots"
