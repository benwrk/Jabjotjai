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
# Give it an emulator of its own, not the one Gradle manages for the tests: the settings it makes,
# such as a 24-hour clock and Bangkok time, outlast it, and on 2026-11-30 they reached that emulator
# and failed a test that needs a 12-hour clock.
#
# The pictures show real recordings from the test phone, every one from 27 November 2026 to the
# night of 30 November (decision 0029), each copied with the sensor's identity replaced by the fake
# sensor's, so the real sensor's ID, serial number and address never leave the folder. Main lists
# them, enough days for its fast scroller; a treadmill run is viewed; and the night of 30 November,
# cut short at 06:30, is resumed live with the fake sensor on the emulator's clock, so its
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

# Bangkok time. The night of 30 November ran from 02:16 to 16:20 and is cut at 06:30:00, the
# emulator's clock set just after it; every segment that started before it is listed. The viewed
# one is the treadmill run of 28 November, which started at 22:11.
night=20261129T191645Z-e9b0
night_cut_ms=1795995000000
resume_at_ms=1795995005000
viewed_start=22:11
# Segment names start with their UTC start time, so they sort in time; every one before the night.
listed=$(ls "$recordings" | sed -n 's/\.jsonl$//p' | awk -v night="$night" '$0 < night')

# The fake sensor's identity (FakeSensor), and its system ID as the sensor would report it.
fake_id=0FA4E001
fake_address=02:00:00:00:00:01
fake_system_id=020000FFFE000001

adb() { "$adb_tool" -s "$serial" "$@"; }
die() { printf 'readme-screenshots: %s\n' "$*" >&2; exit 1; }
say() { printf 'readme-screenshots: %s\n' "$*"; }

case $serial in emulator-*) ;; *) die "$serial is not an emulator's serial" ;; esac
[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || die "$serial does not report itself as an emulator"
[ -f "$recordings/$night.jsonl" ] || die "no $night.jsonl in $recordings"
[ -n "$listed" ] || die "no recording before $night in $recordings"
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

# The real sensor's identity, from the night's header: schema 1.0 headers name no address, so each
# segment's own header cannot always give it. Every recording here is of that one sensor, which
# anonymise checks.
header=$(head -n 1 "$recordings/$night.jsonl")
id=$(printf '%s' "$header" | sed -n 's/.*"sensor":{"id":"\([^"]*\)".*/\1/p')
address=$(printf '%s' "$header" | sed -n 's/.*"sensor":{[^}]*"address":"\([^"]*\)".*/\1/p')
[ -n "$id" ] && [ -n "$address" ] || die "$night names no sensor ID and address"
bare=$(printf '%s' "$address" | tr -d ':')
system_id=$(printf '%s' "$bare" | cut -c1-6)FFFE$(printf '%s' "$bare" | cut -c7-12)

# Writes $1's files, the segment and any ending note, to the seed folder with the sensor's identity
# replaced; fails if any of it is left, or if the segment names another sensor.
anonymise() {
    head -n 1 "$recordings/$1.jsonl" | grep -q -F "\"sensor\":{\"id\":\"$id\"" || die "$1 names another sensor than $id"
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

# The copies, made once into one archive and kept for the next run while the recordings, the cut
# and the fake's identity stay the same: rewriting a gigabyte took minutes of every run. The
# manifest lists each file's name and size, to check what arrives on the emulator.
seed_tar=app/build/readme-screenshots-seed.tar
seed_manifest=app/build/readme-screenshots-seed.manifest
seed_stamp=app/build/readme-screenshots-seed.stamp
stamp=$( (ls -ln "$recordings"; echo "$night $night_cut_ms $fake_id $fake_address $fake_system_id") | cksum)
if [ -f "$seed_tar" ] && [ -f "$seed_manifest" ] && [ "$(cat "$seed_stamp" 2> /dev/null)" = "$stamp" ]; then
    say "reusing the copies of the recordings made before"
else
    rm -f "$seed_tar" "$seed_manifest" "$seed_stamp"
    say "copying $(printf '%s\n' $listed | wc -l | tr -d ' ') recordings and the night, the sensor's identity replaced"
    for segment in $listed $night; do anonymise "$segment"; done
    # The night, cut at night_cut_ms: its header, then every line until one was received later.
    awk -v cut="$night_cut_ms" 'NR == 1 { print; next } { if (match($0, /"wall_ms":[0-9]+/) && substr($0, RSTART + 10, RLENGTH - 10) + 0 > cut) exit; print }' \
        "$work/seed/$night.jsonl" > "$work/night.jsonl"
    mv "$work/night.jsonl" "$work/seed/$night.jsonl"
    grep -q '"type":"end"' "$work/seed/$night.jsonl" && die "the cut night still ends properly"
    # Relative paths only: Git for Windows' tar takes a path with a drive letter for a remote host.
    tar -C "$work/seed" -cf "$seed_tar" .
    (cd "$work/seed" && stat -c %n:%s -- *) | sort > "$seed_manifest"
    printf '%s\n' "$stamp" > "$seed_stamp"
fi

say "building and installing the app and its tests"
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain > "$work/gradle.log" 2>&1 || die "the build failed; see its log"
adb uninstall "$package" > /dev/null 2>&1 || true
adb uninstall "$package.test" > /dev/null 2>&1 || true
adb install app/build/outputs/apk/debug/app-debug.apk > /dev/null
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk > /dev/null

say "seeding the recordings"
# One push and one unpack, as the app: the app's own files are reachable only through run-as, and
# run-as could read an archive pushed to /data/local/tmp on the API 37 emulator on 2026-11-30.
# Copying each file through run-as one at a time took minutes.
on_device=/data/local/tmp/readme-screenshots-seed.tar
adb push "$seed_tar" "$on_device" > /dev/null
adb shell run-as "$package" mkdir -p files/raw
adb shell run-as "$package" tar -xf "$on_device" -C files/raw
adb shell rm -f "$on_device"
# One string: adb joins its arguments into a single command line for the device's shell.
adb shell "run-as $package sh -c 'cd files/raw && stat -c %n:%s *'" | tr -d '\r' | sort > "$work/seeded.manifest"
cmp -s "$seed_manifest" "$work/seeded.manifest" || die "the recordings did not arrive whole; compare $seed_manifest with what files/raw holds"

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

say "making the GIFs"
for clip in "$work"/out/*.mp4; do
    name=$(basename "$clip" .mp4)
    # The fast scroller is a portrait clip, shown narrow beside Main; the rest are landscape.
    case $name in fast-scroller) width=360 ;; *) width=900 ;; esac
    "$ffmpeg" -loglevel error -y -i "$clip" \
        -vf "fps=15,scale=$width:-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer" \
        "$work/out/$name.gif"
done

mkdir -p "$screenshots"
for file in "$work"/out/*.png "$work"/out/*.gif; do cp "$file" "$screenshots/"; done
say "wrote $(ls "$work"/out/*.png "$work"/out/*.gif | wc -l | tr -d ' ') files to $screenshots"
