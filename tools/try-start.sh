#!/bin/bash
# Checks that the emulator opens and keeps running, without a screen or a sound card.
# Usage: tools/try-start.sh <command>...
set -u

log=$(mktemp)
SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy "$@" > "$log" 2>&1 &
process=$!
sleep "${SECONDS_TO_WAIT:-15}"
kill "$process" 2> /dev/null
alive=$?
wait "$process" 2> /dev/null
cat "$log"
if [ "$alive" -ne 0 ] || grep -q 'Exception\|Error' "$log"; then
    echo "It did not start: $*" >&2
    exit 1
fi
echo "It started: $*"
