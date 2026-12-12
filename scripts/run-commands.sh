#!/usr/bin/env bash
# Runs one command file in a Rehearsal client, from Git Bash.
#
#   scripts/run-commands.sh <run dir> <command file> [timeout in seconds, default 1500]
#
# Start the client first (scripts/fabric_pack.py or a dev run, in the
# background); this waits for its inbox, drops the file into it, then waits
# for the reply to `quit` in <run dir>/rehearsal/outbox.jsonl.
# REHEARSAL_FLIGHTS=<dir>: the .flight files there are copied into the run
# dir's rehearsal/flights first (a flight already there is left as it is).
#
# A crash or a mod loading failure leaves the game open on an error screen,
# so the client would never quit: on a crash report in the game log, or at
# the timeout, this closes the game JVMs started from the run dir since the
# script began, and exits non-zero.
#
# Exit codes: 0 quit answered, 2 the game crashed, 3 timeout.
set -u

RUN=$1
CMD=$2
TIMEOUT=${3:-1500}
LOG="$RUN/logs/latest.log"
INBOX="$RUN/rehearsal/inbox"
OUTBOX="$RUN/rehearsal/outbox.jsonl"
HERE=$(cd "$(dirname "$0")" && pwd)
start=$(date +%s)

# The game log of this run, not the one an earlier run left.
fresh_log() {
    [ -f "$LOG" ] && [ "$(stat -c %Y "$LOG")" -ge "$start" ]
}

crashed() {
    fresh_log && grep -aqE "Crash report saved to|---- Minecraft Crash Report ----" "$LOG"
}

# The run dir's Windows path from its name alone: a dev run creates the folder only when the game starts.
close_game() {
    powershell -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$HERE/close-game.ps1")" \
        -Root "$(cygpath -aw "$RUN")" -Since "$start"
}

stop_on_crash() {
    if crashed; then
        echo "game crashed after $(( $(date +%s) - start )) s"
        grep -a -m1 "Crash report saved to" "$LOG" | sed 's/.*Crash report saved to /crash report: /'
        report=$(ls -t "$RUN"/crash-reports/*.txt 2>/dev/null | head -1)
        [ -n "$report" ] && grep -a -m3 -E "Failure message:|^Description:" "$report"
        close_game
        exit 2
    fi
}

stop_on_timeout() {
    if [ $(( $(date +%s) - start )) -gt "$TIMEOUT" ]; then
        echo "$1 after $TIMEOUT s"
        close_game
        exit 3
    fi
}

if [ -n "${REHEARSAL_FLIGHTS:-}" ]; then
    mkdir -p "$RUN/rehearsal/flights"
    for flight in "$REHEARSAL_FLIGHTS"/*.flight; do
        [ -e "$flight" ] && [ ! -e "$RUN/rehearsal/flights/$(basename "$flight")" ] && cp "$flight" "$RUN/rehearsal/flights/"
    done
fi

# Opening the inbox deletes the files already there: drop ours only after it.
until fresh_log && grep -aq "Rehearsal inbox on" "$LOG"; do
    stop_on_crash
    stop_on_timeout "no Rehearsal inbox"
    sleep 2
done
echo "inbox on after $(( $(date +%s) - start )) s"
name=$(date +%Y%m%d-%H%M%S)
cp "$CMD" "$INBOX/$name.tmp" && mv "$INBOX/$name.tmp" "$INBOX/$name.cmd"

until grep -q '"cmd":"quit"' "$OUTBOX" 2>/dev/null; do
    stop_on_crash
    stop_on_timeout "no reply to quit"
    sleep 2
done
echo "quit answered after $(( $(date +%s) - start )) s"
