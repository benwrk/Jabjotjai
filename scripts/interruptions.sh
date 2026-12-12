#!/bin/sh
# Drives a recording on an emulator through the interruptions that end the app's process, which a
# test running inside the app cannot survive, then has the app's own decoders check the files it
# left (decision 0021).
#
#   sh scripts/interruptions.sh SERIAL APK
#
# SERIAL is a running emulator's adb serial, such as emulator-5554, on a userdebug image; APK the APK
# to test, the release build's as users install it, or the debug build's. It uninstalls the app from
# that emulator first, so it refuses anything that is not an emulator: on a phone that would delete
# every recording. Run it from the repository's root.
#
# One recording, started with the app's own start intent for a sensor that does not exist (an
# emulator has none, and only the lifecycle is under test), is in turn updated, force-stopped,
# resumed from the offer, killed, swiped away from recent apps, and interrupted by restarting the
# device, then stopped, which puts it in the bin because no sensor sent it anything. Its files are
# copied from the bin to app/build/interruptions with what each segment should show, and
# InterruptedRecordingFilesTest reads them. What keeps a night's recording going, its wake lock and
# the watchdog's alarm, is looked for in what the operating system says it holds.
#
# Only POSIX sh, grep, sed and tr features, and date's +%s and timeout from GNU coreutils, which Git
# for Windows has as Linux does, so it behaves the same under both.
# The checks rely on `adb shell` exiting with the status of the command it ran, as platform-tools
# 37.0.3 did on 2026-11-29 (`adb shell false` gave 1, `adb shell exit 3` gave 3).

set -eu

# Git for Windows rewrites an argument that starts with / into a Windows path before running a
# program, which would turn the device's /sdcard into a folder under its own install directory.
export MSYS_NO_PATHCONV=1

serial=${1:?usage: sh scripts/interruptions.sh SERIAL APK}
apk=${2:?usage: sh scripts/interruptions.sh SERIAL APK}
package=com.benwrk.jabjotjai
# The app's own storage, read as root: run-as reads it only for a debuggable build.
files=/data/data/$package/files
out=app/build/interruptions
adb_tool=${ANDROID_HOME:+$ANDROID_HOME/platform-tools/}adb

# Each adb command is given at most two minutes. After `adb reboot`, an emulator that adb still listed
# as a device left `adb shell` waiting without end, and stayed offline after `adb reconnect` (API 37,
# on console port 5588, which its log warned is outside adb's usual range, 2026-12-05; mechanism
# unconfirmed). That would have held the run until something outside it ended it, where a command
# cut short fails like any other, and the wait it is part of runs out.
adb() { timeout 120 "$adb_tool" -s "$serial" "$@"; }
die() { explained=1; printf 'interruptions: %s\n' "$*" >&2; exit 1; }
say() { step=$*; printf 'interruptions: %s\n' "$*"; }
step='checking the emulator'
explained=
# Names the step a failed command stopped, when nothing has said why.
trap 'status=$?; [ "$status" = 0 ] || [ -n "$explained" ] || printf "interruptions: stopped while %s, status %s\n" "$step" "$status" >&2' EXIT
# Runs a command on the device and gives its output with Unix line endings. Fails when the command
# does, or when adb cannot reach the device, so a command adb never delivered stops the run where it
# was lost rather than passing for one that ran: adb's local server can stop answering for a moment.
shell() {
    output=$(adb shell "$@") || return
    [ -z "$output" ] || printf '%s\n' "$output" | tr -d '\r'
}

# Waits up to $1 seconds for the command after it to succeed, by the clock rather than by counting
# tries, so a command that is slow to answer, or cut short by adb's timeout, cannot stretch the wait.
# The function's body runs in a subshell, so a wait inside the command, as bounds_of has, keeps its
# deadline to itself however the command is called; today every such call is already in a command
# substitution, which does the same.
wait_for() (
    deadline=$(($(date +%s) + $1))
    shift
    until "$@"; do
        [ "$(date +%s)" -lt "$deadline" ] || return 1
        sleep 1
    done
)

segments() { shell ls -t "$files/raw" 2> /dev/null | grep '\.jsonl$' | sed 's/\.jsonl$//' || true; }
newest_segment() { segments | head -n 1; }
segment_count() { segments | grep -c . || true; }
has_segment() { [ -n "$(newest_segment)" ]; }
has_ending_note() { adb shell ls "$files/raw/$1.ending.json" > /dev/null 2>&1; }
is_root() { [ "$(shell whoami)" = root ]; }
newer_segment_than() { [ -n "$(newest_segment)" ] && [ "$(newest_segment)" != "$1" ]; }
running() { [ -n "$(shell pidof "$package")" ]; }
not_running() { ! running; }
# The app's uid, as the package manager lists it: "package:NAME uid:UID".
app_uid() { shell cmd package list packages -U "$package" | sed -n "s/^package:$package uid:\([0-9]*\)$/\1/p"; }
# Whether the operating system no longer counts uid $1 as at the top: whether the state it gives the
# uid comes after TOP's, 2. It gave "2 (TOP)" with the app's activity in front, and "4
# (FOREGROUND_SERVICE)" once that had stopped (API 36, 2026-12-12); the command prints a state so in
# AOSP android16-release and android17-release.
off_top() { state=$(shell cmd activity get-uid-state "$1") && [ "${state%% *}" -gt 2 ] 2> /dev/null; }
# Whether the bin holds recording $1 down to its segment $2: segments go there oldest first.
in_bin() { adb shell ls "$files/bin/$1/$2.jsonl" > /dev/null 2>&1; }
# Whether a task of the app's own is in recent apps, told by its component, package/activity. The
# package name alone also matches the test APK's, com.benwrk.jabjotjai.test, whose task stays there
# after the instrumented tests, which leave that APK installed (gradle.properties): the app's card
# could then never be seen to go (CI's API 36 emulator and a local one of the same image,
# 2026-12-08). grep reads to the end, where -q stops at the first match and closes the pipe on the
# tr writing into it: on GitHub's runner that tr printed "write error: Broken pipe" rather than
# ending quietly (mechanism unconfirmed).
in_recents() { shell dumpsys activity recents | grep "cmp=$package/" > /dev/null; }
not_in_recents() { ! in_recents; }

# When the watchdog's alarm is due, in ms since the device started up; nothing while none is set. The
# line before the one naming a pending alarm's receiver says when it is due; an alarm already
# removed is named in the middle of a line (API 36 and 37, 2026-12-05).
watchdog_due() {
    alarms=$(shell dumpsys alarm) || return
    printf '%s\n' "$alarms" | sed -n \
        -e '/Alarm{.* whenElapsed [0-9]/h' \
        -e "/^ *tag=\*walarm\*:$package\/\.capture\.WatchdogReceiver/{x;s/.* whenElapsed \([0-9]*\) .*/\1/p;}"
}
# The wake lock a recording holds, as the operating system lists those held now; nothing when it holds none.
wake_lock() {
    power=$(shell dumpsys power) || return
    printf '%s\n' "$power" | grep "^ *PARTIAL_WAKE_LOCK *'Jabjotjai:capture'" || true
}
# Neither is true when either could not be read.
kept_going() { due=$(watchdog_due) && lock=$(wake_lock) && [ -n "$due" ] && [ -n "$lock" ]; }
let_go() { due=$(watchdog_due) && lock=$(wake_lock) && [ -z "$due" ] && [ -z "$lock" ]; }
watchdog_moved_from() { due=$(watchdog_due) && [ -n "$due" ] && [ "$due" != "$1" ]; }
# Whether a notice that a recording stopped is showing.
says_it_stopped() {
    notices=$(shell dumpsys notification) && printf '%s\n' "$notices" | grep "NotificationRecord(.* pkg=$package .*(channel=notices " > /dev/null
}
# Whether the device runs a later start-up than $1, as the kernel names each.
restarted_since() { boot=$(shell cat /proc/sys/kernel/random/boot_id 2> /dev/null) && [ -n "$boot" ] && [ "$boot" != "$1" ]; }
as_root() { adb root > /dev/null 2>&1 && is_root 2> /dev/null; }
bluetooth_on() { [ "$(shell settings get global bluetooth_on)" = 1 ]; }

# UI Automator can fail to dump a screen that is changing ("null root node returned by
# UiTestAutomationBridge", API 36 and 37, 2026-12-05), and then leaves the last dump in place, so that
# one is removed first.
dump_screen() {
    shell "rm -f /sdcard/interruptions.xml; uiautomator dump /sdcard/interruptions.xml; ls /sdcard/interruptions.xml" > /dev/null 2>&1
}

# The bounds, "left top right bottom", of the first element on screen whose attribute $1 is $2, as
# UI Automator's dump of the screen places it; nothing when there is none.
bounds_of() {
    wait_for 30 dump_screen || return
    shell cat /sdcard/interruptions.xml | tr '>' '\n' |
        sed -n "s/.* $1=\"$2\".* bounds=\"\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]\".*/\1 \2 \3 \4/p" | head -n 1
}

tap_text() {
    bounds=$(bounds_of text "$1")
    [ -n "$bounds" ] || die "no \"$1\" on screen"
    set -- $bounds
    shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}

offers_to_resume() { [ -n "$(bounds_of text Resume)" ]; }

# Recent apps labels the app's card with the app's name.
shows_card() { [ -n "$(bounds_of content-desc Jabjotjai)" ]; }

# Swipes the app's card up over $1 ms, from two thirds down it to its top, from where recent apps
# places it once it shows it. From the card's centre it never dismissed the card (API 37, 0 in 5).
swipe_card_up() {
    duration=$1
    wait_for 30 shows_card || die "recent apps does not show the app's card"
    sleep 1
    card=$(bounds_of content-desc Jabjotjai)
    [ -n "$card" ] || die "the app's card left recent apps before the swipe"
    set -- $card
    shell input swipe $((($1 + $3) / 2)) $(($2 + ($4 - $2) * 2 / 3)) $((($1 + $3) / 2)) "$2" "$duration"
}

# Drags the app's card up from just inside its bottom edge to the top of the screen, one touch event
# at a time. A swipe's last move falls short of where it ends, which only its lift reaches, and each
# move waits for the launcher to handle the one before (InputShellCommand.sendSwipe, AOSP
# android-16.0.0_r1), so on a slow emulator a swipe covers less of its way than it was given. Here
# each move is given outright, the last at the top, so the drag goes far enough to dismiss the card
# whether or not the launcher takes it for a fling: released without one, Launcher3 dismisses a card
# dragged its whole height, or half the distance from its bottom edge to the top of the screen, in
# its two ways of doing it (TaskViewTouchControllerDeprecated and TaskViewDismissTouchController,
# AOSP android-16.0.0_r1; which one an image runs was not checked).
drag_card_up() {
    wait_for 30 shows_card || die "recent apps does not show the app's card"
    sleep 1
    card=$(bounds_of content-desc Jabjotjai)
    [ -n "$card" ] || die "the app's card left recent apps before the drag"
    set -- $card
    x=$((($1 + $3) / 2))
    from=$(($4 - 10))
    shell "input motionevent DOWN $x $from; input motionevent MOVE $x $((from * 2 / 3)); \
input motionevent MOVE $x $((from / 3)); input motionevent MOVE $x 0; input motionevent UP $x 0"
}

# How Clear all is labelled on screen, when it shows: UI Automator read "CLEAR ALL" on the API 36
# emulator and "Clear all" on the API 37 one (2026-12-05).
clear_all_label() {
    for label in "CLEAR ALL" "Clear all"; do
        if [ -n "$(bounds_of text "$label")" ]; then
            printf '%s\n' "$label"
            return
        fi
    done
}

# Taps Clear all, which ends the list of recent apps to the left of its oldest card. Until it is in
# view, drags the list right, about a card at a time: every older task's card stands between it and
# the app's, such as the test APK's after the instrumented tests (CI's API 36 emulator, 2026-12-08).
tap_clear_all() {
    # The last line is the size in use: wm size gives the physical size, then any override (API 36,
    # 2026-12-08).
    size=$(shell wm size | sed -n 's/^.*: *\([0-9]*\)x\([0-9]*\)$/\1 \2/p' | tail -n 1)
    [ -n "$size" ] || die "wm size gave no size of the screen"
    set -- $size
    width=$1
    middle=$(($2 / 2))
    drags=0
    label=$(clear_all_label)
    while [ -z "$label" ] && [ "$drags" -lt 10 ]; do
        shell input swipe $((width / 5)) "$middle" $((width * 4 / 5)) "$middle" 300
        drags=$((drags + 1))
        sleep 2
        label=$(clear_all_label)
    done
    [ -n "$label" ] || die "no Clear all on screen after dragging recent apps $drags times"
    tap_text "$label"
}

start_intent="am start-foreground-service -n $package/.capture.CaptureService -a $package.action.START_CAPTURE \
--es sensor_id 0FA4E001 --es sensor_name 'Polar H10 0FA4E001' --es sensor_address 02:00:00:00:00:01"
stop_intent="am startservice -n $package/.capture.CaptureService -a $package.action.STOP_CAPTURE"

case $serial in emulator-*) ;; *) die "$serial is not an emulator's serial" ;; esac
[ "$(shell getprop ro.kernel.qemu)" = 1 ] || die "$serial does not report itself as an emulator"
[ -f "$apk" ] || die "no APK at $apk"
adb root > /dev/null
adb wait-for-device
wait_for 30 is_root || die "adb could not run as root on $serial"

rm -rf "$out"
# Stands for the device's raw directory, which the stop at the end leaves empty; the app's reader
# of the bin takes one.
mkdir -p "$out/raw"
expected=$out/expected.part

say "installing afresh"
adb uninstall "$package" > /dev/null 2>&1 || true
adb install "$apk" > /dev/null
for permission in BLUETOOTH_CONNECT BLUETOOTH_SCAN POST_NOTIFICATIONS; do
    shell pm grant "$package" "android.permission.$permission"
done
# Resume on Main asks for Bluetooth to be turned on where it is off (decision 0061), and the operating
# system's question then stands in place of the start: with it off, the run stopped at "Resume did not
# start a segment", "Jabjotjai wants to turn on Bluetooth" on screen (API 36, 2026-12-12). The
# instrumented tests switch it off and on again, and one cut short leaves it off.
shell cmd bluetooth_manager enable > /dev/null
wait_for 20 bluetooth_on || die "Bluetooth did not turn on"

say "starting a recording"
shell "$start_intent" > /dev/null
wait_for 20 has_segment || die "no segment started"
first=$(newest_segment)
wait_for 10 kept_going || die "the recording holds no wake lock, or has no watchdog alarm set"

say "updating it, with the app off screen"
shell input keyevent KEYCODE_HOME
adb install -r "$apk" > /dev/null
wait_for 60 newer_segment_than "$first" || die "the update did not resume $first"
wait_for 10 has_ending_note "$first" || die "no ending note for $first"
printf '%s PACKAGE_UPDATED\n' "$first" > "$expected"
second=$(newest_segment)

say "force-stopping it"
shell am force-stop "$package"
wait_for 10 not_running || die "the app still runs after Force stop"
sleep 5
running && die "something restarted the app after Force stop"
[ "$(newest_segment)" = "$second" ] || die "a segment started after Force stop"
# Force stop cancels the watchdog's alarm, so it is sent by hand, as to a recording that stopped with
# nothing of the app left to notice.
say "sending the watchdog's alarm, which says that it stopped"
shell am broadcast --include-stopped-packages -n "$package/.capture.WatchdogReceiver" > /dev/null
wait_for 10 says_it_stopped || die "the watchdog did not say that $second stopped"
has_ending_note "$second" || die "the watchdog wrote no ending note for $second"
say "opening the app, which offers to resume"
shell am start -n "$package/.MainActivity" > /dev/null
wait_for 60 offers_to_resume || die "opening the app did not offer to resume $second"
tap_text Resume
wait_for 20 newer_segment_than "$second" || die "Resume did not start a segment"
printf '%s USER_REQUESTED\n' "$second" >> "$expected"
third=$(newest_segment)

say "killing its process"
shell input keyevent KEYCODE_HOME
# Killed only once the operating system no longer counts the app as at the top, and a second after,
# as a memory kill finds an app that was left. The app's leaving the top has the operating system look
# over the apps with a foreground service, and take the service of one whose process has gone out of
# the foreground, which takes back its right to start there (ActiveServices.updateForegroundApps,
# AOSP android16-release, read 2026-12-12). Killed a fixed second after Home, on CI's API 36 emulator
# on 2026-12-12, the app died 11 ms after its activity's stop, 1.3 s after Home, and that look came
# 64 ms after the death: the service the operating system created again was refused the foreground,
# and the app offered the recording rather than resuming it, as it does wherever that start is refused
# (docs/spec.md resumes-by-itself). See
# docs/observations/the-capture-service-created-again-after-a-kill-on-an-api-36-emulator.md.
uid=$(app_uid)
[ -n "$uid" ] || die "the package manager gave no uid for $package"
wait_for 30 off_top "$uid" || die "the operating system still counts the app as at the top 30 s after Home"
sleep 1
process=$(shell pidof "$package") || die "the app is not running to kill"
shell kill -9 "$process"
wait_for 90 newer_segment_than "$third" || die "nothing restarted the recording after the kill"
wait_for 10 has_ending_note "$third" || die "no ending note for $third"
printf '%s SIGNALED\n' "$third" >> "$expected"
fourth=$(newest_segment)
wait_for 10 kept_going || die "the resumed recording holds no wake lock, or has no watchdog alarm set"
watched=$(watchdog_due)

say "swiping the app away from recent apps"
shell am start -n "$package/.MainActivity" > /dev/null
sleep 3
process=$(shell pidof "$package") || die "the app is not running to swipe away"
wait_for 10 in_recents || die "the app is not in recent apps to swipe away"
shell input keyevent KEYCODE_APP_SWITCH
# The card is swiped up over 300 ms, as a user flicks it, and if it is still there, dragged the
# whole way up. How fast a swipe has to be differs between releases: on the API 37 emulator, 600 ms
# dismissed it 12 times in 12 and 150 ms 7 in 10 (2026-11-29), and 300 ms 4 in 5 (2026-12-01). On
# the API 36 emulator, 200 and 300 ms dismissed it 6 times in 6, and 400 to 1000 ms never (0 in 8,
# 2026-12-01; 600 ms 0 in 4, 2026-12-08). The drag dismissed it 14 times in 14 on the API 36
# emulator, 10 of them with its processors kept busy, where 300 ms did 9 in 10, and 6 in 6 on API 37
# (2026-12-08).
swipe_card_up 300
if ! wait_for 10 not_in_recents; then
    printf 'interruptions: the card stayed; dragging it the whole way up instead\n'
    drag_card_up
    # On GitHub's runner neither swipe dismissed the card, the second over 600 ms (API 36, 2026-12-01
    # and 2026-12-08), where on a local emulator of the same image the first one did. On 2026-12-08
    # the launcher's log has each swipe begin a dismissal and drop it, LAUNCHER_OVERVIEW_TASK_DISMISS
    # (Cuj 121, AOSP android-16.0.0_r1) begun and cancelled, and as recent apps opened the launcher
    # took over a second to draw a frame ("Davey! duration=1148ms"); mechanism unconfirmed. Clear
    # all removes the app's task too, as a user can, so the checks below still apply; the log says
    # when it is used.
    if ! wait_for 10 not_in_recents; then
        printf 'interruptions: the card stayed again; removing it with Clear all instead\n'
        tap_clear_all
        wait_for 10 not_in_recents || die "neither a swipe, a drag nor Clear all removed the app from recent apps"
    fi
fi
sleep 5
[ "$(shell pidof "$package")" = "$process" ] || die "swiping the app away ended its process"
[ "$(newest_segment)" = "$fourth" ] || die "swiping the app away started a segment"
has_ending_note "$fourth" && die "swiping the app away ended $fourth"
# Moved on every minute while the recording runs; left where it was, it would go off during it, and
# never again.
say "waiting for it to move its watchdog's alarm on"
wait_for 90 watchdog_moved_from "$watched" || die "the recording does not move its watchdog's alarm on"

say "restarting the device"
# Kept because the restart empties it.
adb logcat -d -b all > "$out/logcat-before-restart.txt"
boot_before=$(shell cat /proc/sys/kernel/random/boot_id)
adb reboot
wait_for 180 restarted_since "$boot_before" || die "the device did not restart"
wait_for 60 as_root || die "adb could not run as root after the restart"
# The app hears of the start-up after the rest of it: 39 s after the device said it had booted on an
# API 36 emulator (2026-12-05).
wait_for 240 newer_segment_than "$fourth" || die "nothing resumed the recording after the restart"
has_ending_note "$fourth" || die "no ending note for $fourth"
# The operating system kept no record of the process the restart ended (API 36 and 37, 2026-12-05).
printf '%s NO_EXIT_RECORD\n' "$fourth" >> "$expected"
fifth=$(newest_segment)

# No sensor sent a frame, so stopping puts the recording in the bin (docs/spec.md nothing-recorded-to-bin).
say "stopping it, which puts it in the bin"
shell "$stop_intent" > /dev/null
wait_for 20 in_bin "$first" "$fifth" || die "stopping did not put the recording in the bin"
printf '%s user_stop\n' "$fifth" >> "$expected"
[ "$(segment_count)" = 0 ] || die "stopping left $(segment_count) segments out of the bin"
wait_for 10 let_go || die "stopping left its wake lock held, or its watchdog's alarm set"

say "copying the files"
mkdir -p "$out/bin/$first"
for file in $(shell ls "$files/bin/$first"); do
    adb exec-out cat "$files/bin/$first/$file" > "$out/bin/$first/$file"
done
mv "$expected" "$out/expected"

say "checking them with the app's decoders"
result=app/build/test-results/testDebugUnitTest/TEST-com.benwrk.jabjotjai.capture.InterruptedRecordingFilesTest.xml
# Removed first, so only a result this run wrote can pass.
rm -f "$result"
./gradlew :app:testDebugUnitTest --tests com.benwrk.jabjotjai.capture.InterruptedRecordingFilesTest --console=plain > "$out/gradle.log" 2>&1 ||
    die "InterruptedRecordingFilesTest failed; see $out/gradle.log"
[ -f "$result" ] || die "InterruptedRecordingFilesTest did not run; see $out/gradle.log"
grep -q 'tests="[1-9][0-9]*" skipped="0" failures="0" errors="0"' "$result" ||
    die "InterruptedRecordingFilesTest did not run and pass; see $result"
say "every interruption left the recording as decided"
