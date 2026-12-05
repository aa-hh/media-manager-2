#!/bin/sh
# Frame times and cold start of the TV app on the Google TV Streamer, over adb.
#
# Usage:
#   sh scripts/tv-measure.sh run <home|discover> [runs=3] [tag]
#   sh scripts/tv-measure.sh cold [runs=3]
#   sh scripts/tv-measure.sh state
#   sh scripts/tv-measure.sh summarize <gfxinfo-dump-file>
#   sh scripts/tv-measure.sh medians < summarize-lines
#
# run: fixed key sequences, presses 0.35 s apart. Before each one the app's
#   frame counters are reset (dumpsys gfxinfo <pkg> reset); after it, gfxinfo
#   and framestats are saved to $TV_MEASURE_OUT (default: a new temp folder).
#   Prints one line per run, then each sequence's median and range.
#   home: 12 RIGHT, 12 LEFT along the first row; 6 DOWN, 6 UP; side menu
#   LEFT/RIGHT x10. Start with focus on the first card of Home's first row.
#   discover: opens Discover from the side menu, then 12 RIGHT, 12 LEFT,
#   4 DOWN, 4 UP, then BACK to Home. Start where home starts.
# cold: force-stop, then am start -W, per run; prints the launch times and medians.
# state: the package's compile status, version name and code.
# summarize: reads one saved dump; medians: median and range of summarize lines. No TV needed.
#
# Key rules, fixed here with no override:
# - Only DPAD_LEFT/RIGHT/UP/DOWN and BACK are sent. The one exception is a
#   single OK that opens Discover, sent only when a screen dump taken just
#   before shows the focused item's label is exactly "Discover".
# - Before every sequence the script stops if the app is not in front, if
#   "Later" or "A new version is ready" is on screen, or if the side menu has
#   focus. It never guesses where focus is.
# - cold closes the "new version is ready" notice only with BACK, and only
#   when focus is on "Later".
#
# Settings: ADB (adb path; default from ANDROID_HOME), ANDROID_TV_DEVICE (adb serial, as android-tv.sh), TV_PKG (package name).
# Over 16.7/33/50 ms counts come from the gfxinfo histogram, which covers every
# frame since the reset; framestats keeps only the last 120 frames.
set -eu

ADB=${ADB:-${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb}
TV_SERIAL=${ANDROID_TV_DEVICE:-192.168.4.100:5555}
TV_PKG=${TV_PKG:-io.github.aahh.mediamanager2.tv}
GAP=0.35
MENU_GAP=0.45

die() { echo "tv-measure: $*" >&2; exit 1; }
tv() { "$ADB" -s "$TV_SERIAL" shell "$@"; }

# Reads a gfxinfo dump on stdin; prints frames, janky %, percentiles and the
# histogram's counts over 16.7, 33 and 50 ms. Only the first block counts.
summarize() {
    awk '
    /^### framestats/ { exit }
    /Total frames rendered:/ && tot == "" { tot = $4 }
    /^Janky frames:/ && jp == "" { jp = $4; gsub(/[()%]/, "", jp) }
    /^50th percentile:/ && p50 == "" { p50 = $3 + 0 }
    /^90th percentile:/ && p90 == "" { p90 = $3 + 0 }
    /^95th percentile:/ && p95 == "" { p95 = $3 + 0 }
    /^99th percentile:/ && p99 == "" { p99 = $3 + 0 }
    /^HISTOGRAM:/ && !hd {
        hd = 1
        for (i = 2; i <= NF; i++) {
            split($i, kv, "="); b = kv[1] + 0
            if (b > 16) h16 += kv[2]; if (b > 33) h33 += kv[2]; if (b > 50) h50 += kv[2]
        }
    }
    END {
        if (tot == "" || !hd) { print "no gfxinfo summary found" > "/dev/stderr"; exit 1 }
        printf "frames=%d janky=%s p50=%d p90=%d p95=%d p99=%d over16.7=%d over33=%d over50=%d\n",
            tot, jp, p50, p90, p95, p99, h16, h33, h50
    }'
}

# Reads summarize lines on stdin; prints the median and, when runs differ, the range.
medians() {
    awk '
    {
        n++
        for (i = 1; i <= NF; i++) { split($i, kv, "="); k[i] = kv[1]; v[i, n] = kv[2] + 0 }
        nf = NF
    }
    END {
        out = ""
        for (i = 1; i <= nf; i++) {
            for (a = 1; a <= n; a++) s[a] = v[i, a]
            for (a = 2; a <= n; a++) { x = s[a]; for (b = a - 1; b >= 1 && s[b] > x; b--) s[b + 1] = s[b]; s[b + 1] = x }
            med = (n % 2) ? s[(n + 1) / 2] : (s[n / 2] + s[n / 2 + 1]) / 2
            cell = sprintf("%s=%g", k[i], med)
            if (s[1] != s[n]) cell = cell sprintf(" (%g-%g)", s[1], s[n])
            out = out (i > 1 ? " | " : "") cell
        }
        print out
    }'
}

# The screen as uiautomator sees it, as XML on stdout.
ui_dump() {
    tv 'uiautomator dump /sdcard/Download/ui.xml >/dev/null 2>&1; cat /sdcard/Download/ui.xml; rm -f /sdcard/Download/ui.xml'
}

# Reads a uiautomator dump on stdin. argv[1]: "label" prints the focused
# item's label; "dialog" exits 0 when the update notice is on screen.
# The focused node's label is its text or description; when it has none,
# the labels of the nodes inside its bounds, joined with " / ".
UI_PY='
import sys, xml.etree.ElementTree as ET
data = sys.stdin.read()
start = data.find("<?xml")
nodes = list(ET.fromstring(data[start:].encode()).iter("node")) if start >= 0 else []
def lab(n): return n.get("text") or n.get("content-desc") or ""
def box(n):
    b = n.get("bounds", "").replace("][", ",").strip("[]").split(",")
    return tuple(int(x) for x in b) if len(b) == 4 else None
if sys.argv[1] == "dialog":
    sys.exit(0 if any(n.get("text") == "Later" or n.get("text", "").startswith("A new version is ready") for n in nodes) else 1)
foc = [n for n in nodes if n.get("focused") == "true"]
if not foc: sys.exit(2)
f = foc[-1]; label = lab(f); fb = box(f)
if not label and fb:
    inside = [lab(n) for n in nodes if lab(n) and box(n) and fb[0] <= box(n)[0] and fb[1] <= box(n)[1] and box(n)[2] <= fb[2] and box(n)[3] <= fb[3]]
    label = " / ".join(dict.fromkeys(inside))
print(label)
'
ui() { python3 -I -c "$UI_PY" "$@"; }

app_in_front() { tv dumpsys window | grep mCurrentFocus | grep -q "$TV_PKG/"; }

# Stops the run unless the app is in front, no update notice shows and
# focus is on the page's content, not the side menu.
check_ready() {
    app_in_front || die "the app is not in front; stopped before '$1'"
    xml=$(ui_dump)
    if printf '%s' "$xml" | ui dialog; then
        die "the update notice (\"Later\" / \"A new version is ready\") is on screen; stopped before '$1'"
    fi
    label=$(printf '%s' "$xml" | ui label) || die "nothing has focus; stopped before '$1'"
    # A menu item's label may carry its icon's text too, as "4 / Calendar".
    case " / $label / " in
        *" / Home / "* | *" / Discover / "* | *" / Search / "* | *" / Films / "* | *" / TV / "* | \
        *" / Calendar / "* | *" / Library / "* | *" / Downloads / "* | *" / Settings / "*)
            die "the side menu has focus ('$label'); put focus on the first card of Home's first row and run again" ;;
    esac
}

key() {
    case "$1" in
        DPAD_LEFT | DPAD_RIGHT | DPAD_UP | DPAD_DOWN | BACK) ;;
        *) die "refused key $1: only DPAD_LEFT/RIGHT/UP/DOWN and BACK" ;;
    esac
    tv input keyevent "$1"
}

# Sends the one OK this script ever sends, only on the "Discover" menu item.
open_discover() {
    app_in_front || die "the app is not in front; Discover not opened"
    label=$(ui_dump | ui label) || die "nothing has focus; Discover not opened (side menu may be open)"
    [ "$label" = "Discover" ] || die "focus is on '$label', not 'Discover'; OK not sent (side menu may be open)"
    tv input keyevent DPAD_CENTER
}

# measure NAME KEYS COUNT: one run; KEYS is a comma list pressed in turn, COUNT presses in all.
measure() {
    check_ready "$1"
    file="$OUT/$TAG-$1.txt"
    tv dumpsys gfxinfo "$TV_PKG" reset >/dev/null
    i=0
    while [ "$i" -lt "$3" ]; do
        for k in $(echo "$2" | tr , ' '); do
            [ "$i" -lt "$3" ] || break
            key "$k"; sleep "$GAP"; i=$((i + 1))
        done
    done
    sleep 1
    { echo "### gfxinfo"; tv dumpsys gfxinfo "$TV_PKG"; echo "### framestats"; tv dumpsys gfxinfo "$TV_PKG" framestats; } > "$file"
    line=$(summarize < "$file")
    echo "$1: $line"
    echo "$line" >> "$OUT/$TAG-${1%-r*}.runs"
}

report() {
    for s in "$@"; do
        echo "$s median of $RUNS: $(medians < "$OUT/$TAG-$s.runs")"
    done
}

check_runs() {
    case "$1" in '' | *[!0-9]*) die "runs must be a whole number" ;; esac
    [ "$1" -ge 1 ] && [ "$1" -le 20 ] || die "runs must be 1 to 20"
}

cmd=${1:-}
[ $# -gt 0 ] && shift
case "$cmd" in
summarize)
    [ $# -eq 1 ] && [ -f "$1" ] || die "usage: summarize <gfxinfo-dump-file>"
    summarize < "$1"
    ;;
medians)
    medians
    ;;
run)
    page=${1:-}; RUNS=${2:-3}; TAG=${3:-$(date +%Y%m%d-%H%M%S)}
    case "$page" in home | discover) ;; *) die "usage: run <home|discover> [runs] [tag]" ;; esac
    check_runs "$RUNS"
    case "$TAG" in *[!A-Za-z0-9._-]*) die "tag may use letters, digits, dot, dash, underscore" ;; esac
    OUT=${TV_MEASURE_OUT:-$(mktemp -d "${TMPDIR:-/tmp}/tv-measure.XXXXXX")}
    mkdir -p "$OUT"
    for f in "$OUT/$TAG"-*.runs; do
        [ -e "$f" ] && die "tag '$TAG' was already used in $OUT; pick another"
    done
    echo "raw dumps: $OUT"
    if [ "$page" = home ]; then
        r=1; while [ "$r" -le "$RUNS" ]; do measure "home-right-r$r" DPAD_RIGHT 12; measure "home-left-r$r" DPAD_LEFT 12; r=$((r + 1)); done
        r=1; while [ "$r" -le "$RUNS" ]; do measure "home-down-r$r" DPAD_DOWN 6; measure "home-up-r$r" DPAD_UP 6; r=$((r + 1)); done
        r=1; while [ "$r" -le "$RUNS" ]; do measure "home-menu-r$r" DPAD_LEFT,DPAD_RIGHT 10; r=$((r + 1)); done
        report home-right home-left home-down home-up home-menu
    else
        check_ready "opening Discover"
        key DPAD_LEFT; sleep "$MENU_GAP"; key DPAD_UP; sleep "$MENU_GAP"
        open_discover
        sleep 6
        r=1; while [ "$r" -le "$RUNS" ]; do measure "disc-right-r$r" DPAD_RIGHT 12; measure "disc-left-r$r" DPAD_LEFT 12; r=$((r + 1)); done
        r=1; while [ "$r" -le "$RUNS" ]; do measure "disc-down-r$r" DPAD_DOWN 4; measure "disc-up-r$r" DPAD_UP 4; r=$((r + 1)); done
        key BACK; sleep 2
        report disc-right disc-left disc-down disc-up
    fi
    ;;
cold)
    RUNS=${1:-3}; check_runs "$RUNS"
    times=""
    r=1
    while [ "$r" -le "$RUNS" ]; do
        tv am force-stop "$TV_PKG"; sleep 2
        res=$(tv am start -W -n "$TV_PKG/.MainActivity" | tr -d '\r' | grep -E 'LaunchState|TotalTime|WaitTime')
        echo "run $r: $(echo "$res" | tr '\n' ' ')"
        times="$times$(echo "$res" | awk -F': ' '/TotalTime/ { t = $2 } /WaitTime/ { w = $2 } END { print "TotalTime=" t " WaitTime=" w }')
"
        sleep 6
        if app_in_front && [ "$(ui_dump | ui label || true)" = "Later" ]; then key BACK; fi
        sleep 2
        r=$((r + 1))
    done
    echo "median of $RUNS: $(printf '%s' "$times" | medians)"
    ;;
state)
    tv dumpsys package dexopt | tr -d '\r' | awk -v p="[$TV_PKG]" '
        index($0, p) { on = 1; print; next }
        on && /^  \[/ { exit }
        on { print }'
    tv dumpsys package "$TV_PKG" | tr -d '\r' | grep -E 'versionName=|versionCode=' | sed 's/^ *//' | sort -u
    ;;
*)
    sed -n '2,9p' "$0" >&2
    exit 2
    ;;
esac
