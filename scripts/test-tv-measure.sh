#!/usr/bin/env bash
# Tests for scripts/tv-measure.sh's offline parts: the gfxinfo summary, the median line, and the argument checks that
# must refuse before adb is ever called. Needs no TV: ADB points at a path that does not exist.
#
# Usage: scripts/test-tv-measure.sh

set -uo pipefail   # deliberately NOT -e: a case failing must not stop the rest

SCRIPT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/tv-measure.sh"
export ADB=/nonexistent/adb
FAILURES=0
fail() { echo "FAIL: $1" >&2; FAILURES=$((FAILURES + 1)); }
ok()   { echo "  ok — $1"; }
same() { if [ "$2" = "$3" ]; then ok "$1"; else fail "$1: expected '$3', got '$2'"; fi; }

TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT

# The shape `dumpsys gfxinfo <pkg>` prints, then a second block after "### framestats" that must be ignored.
cat > "$TMP/dump.txt" <<'EOF'
### gfxinfo
Stats since: 123ns
Total frames rendered: 143
Janky frames: 2 (1.40%)
50th percentile: 18ms
90th percentile: 26ms
95th percentile: 31ms
99th percentile: 35ms
HISTOGRAM: 5ms=0 16ms=60 17ms=40 20ms=30 34ms=5 40ms=3 53ms=2 150ms=1
### framestats
Total frames rendered: 999
Janky frames: 900 (90.00%)
50th percentile: 99ms
HISTOGRAM: 5ms=0 200ms=500
EOF

# Reading the framestats block's figures, or counting the 16 ms bucket as over 16.7, turns this red.
same "summary reads only the first block and counts buckets above each limit" \
    "$(sh "$SCRIPT" summarize "$TMP/dump.txt")" \
    "frames=143 janky=1.40 p50=18 p90=26 p95=31 p99=35 over16.7=81 over33=11 over50=3"

printf 'Total frames rendered: 10\n' > "$TMP/partial.txt"
# Printing zeros for a dump with no percentiles or histogram (the app was not in front) turns this red.
if sh "$SCRIPT" summarize "$TMP/partial.txt" >/dev/null 2>&1; then fail "a dump without a histogram is refused"; else ok "a dump without a histogram is refused"; fi

# Taking the middle row of an even count instead of the mean of the two middle rows turns this red.
same "even run count: mean of the two middle values, with the range" \
    "$(printf 'p50=16 p99=34\np50=28 p99=53\np50=17 p99=34\np50=27 p99=48\n' | sh "$SCRIPT" medians)" \
    "p50=22 (16-28) | p99=41 (34-53)"
# Printing a range when every run agrees turns this red.
same "odd run count: middle value, no range when runs agree" \
    "$(printf 'TotalTime=485 WaitTime=502\nTotalTime=470 WaitTime=502\nTotalTime=486 WaitTime=502\n' | sh "$SCRIPT" medians)" \
    "TotalTime=485 (470-486) | WaitTime=502"

# Any of these reaching adb (which does not exist here) instead of stopping on the argument turns them red.
refuses() {
    local name=$1; shift
    out=$(sh "$SCRIPT" "$@" 2>&1); st=$?
    if [ "$st" -ne 0 ] && ! printf '%s' "$out" | grep -q nonexistent; then ok "$name"; else fail "$name: exit $st, output: $out"; fi
}
refuses "unknown page" run settings
refuses "runs of zero" run home 0
refuses "runs over 20" run discover 21
refuses "runs not a number" cold 3x
refuses "tag with a slash" run home 3 ../x
refuses "unknown mode" press DPAD_CENTER

[ "$FAILURES" -eq 0 ] && echo "tv-measure: all cases passed" || { echo "tv-measure: $FAILURES failed" >&2; exit 1; }
