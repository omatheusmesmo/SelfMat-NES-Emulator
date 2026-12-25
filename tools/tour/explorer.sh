#!/bin/bash
# Records the real file explorer while it adds a folder to the library, for the start of the tour.
# It happens in a desktop of its own, without a screen, so nothing of yours appears in the video.
# Usage: tools/tour/explorer.sh <work folder> <command that opens the emulator>...
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
if [ "${1:-}" != --inside ]; then
    work=$(realpath "$1")
    shift
    wayland-scanner client-header "$here/virtual-pointer.xml" "$work/virtual-pointer.h"
    wayland-scanner private-code "$here/virtual-pointer.xml" "$work/virtual-pointer.c"
    gcc -O1 -I"$work" -o "$work/mouse" "$here/mouse.c" "$work/virtual-pointer.c" -lwayland-client
    run=$(mktemp -d)
    rm -rf "$work/home/.config" "$work/home/.cache" "$work/home/.local"
    cd "$work/home"
    status=0
    env -i PATH=/usr/bin:/bin HOME="$work/home" XDG_RUNTIME_DIR="$run" XDG_CONFIG_HOME="$work/home/.config" \
        LANG=en_US.UTF-8 GTK_THEME=Adwaita:dark SDL_AUDIODRIVER=dummy WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 \
        timeout 50 dbus-run-session -- "$here/explorer.sh" --inside "$work" "$@" > "$work/explorer.log" 2>&1 || status=$?
    rm -rf "$run" || true
    if [ "$status" -ne 0 ]; then
        tail -20 "$work/explorer.log" >&2
        echo "The file explorer could not be recorded" >&2
    fi
    exit "$status"
fi

work=$2
shift 2
cat > "$work/sway.conf" <<CONF
output HEADLESS-1 resolution 1280x800
default_border none
default_floating_border none
for_window [app_id="zenity"] floating enable, resize set 900 560, move position center
for_window [app_id="xdg-desktop-portal-gtk"] floating enable, resize set 900 560, move position center
CONF

windows() { swaymsg -t get_tree | grep -c '"pid": [1-9]' || true; }

wait_for_windows() {
    for _ in $(seq 100); do
        [ "$(windows)" = "$1" ] && return
        sleep .1
    done
    echo "There are $(windows) windows, not $1" >&2
    return 1
}

click() {
    echo "to $1 $2 600" >&7
    sleep .7
    echo click >&7
    sleep "$3"
}

film() {
    while [ ! -e "$work/stop" ]; do
        grim -c -t ppm -
    done | ffmpeg -v error -y -use_wallclock_as_timestamps 1 -f image2pipe -c:v ppm -i - \
        -vf fps=30 -c:v libx264rgb -preset ultrafast -qp 0 "$work/explorer.mkv"
}

seconds_since() { date +%s.%N | awk -v start="$1" '{ printf "%.3f", $1 - start }'; }

sway -c "$work/sway.conf" &
desktop=$!
trap 'touch "$work/stop"; kill $(jobs -p) 2> /dev/null || true' EXIT
for _ in $(seq 50); do
    socket=$(find "$XDG_RUNTIME_DIR" -maxdepth 1 -name 'wayland-*' ! -name '*.lock' -printf '%f' -quit)
    [ -n "$socket" ] && break
    sleep .1
done
export WAYLAND_DISPLAY=$socket SDL_VIDEODRIVER=wayland
SWAYSOCK=$(find "$XDG_RUNTIME_DIR" -maxdepth 1 -name 'sway-ipc*' -print -quit)
export SWAYSOCK
dbus-update-activation-environment WAYLAND_DISPLAY XDG_RUNTIME_DIR GTK_THEME
mkfifo "$XDG_RUNTIME_DIR/mouse"
"$work/mouse" 1280 800 < "$XDG_RUNTIME_DIR/mouse" &
exec 7> "$XDG_RUNTIME_DIR/mouse"
"$@" &
wait_for_windows 1
sleep 1.5

rm -f "$work/stop"
start=$(date +%s.%N)
film &
film=$!
sleep .8
from=$(seconds_since "$start")
sleep .4
wtype -k Shift_L -s 60 -k o
wait_for_windows 2
sleep .9
# Home, the folder of the games and the button that accepts, in the dialog of GTK 3.
click 248 227 .5
click 459 277 .6
click 1040 143 .05
wait_for_windows 1
chosen=$(seconds_since "$start")
sleep 2
touch "$work/stop"
wait "$film"
awk -v from="$from" -v chosen="$chosen" 'BEGIN { print from; print chosen; print chosen + 1 }' > "$work/explorer.txt"
exec 7>&-
kill "$desktop"
