#!/bin/bash
# Records the narrated tour of the web page again, and leaves it in target/tour. The README of this folder has the details.
# Usage: KOKORO=<folder of the voice> tools/tour/record.sh <folder with the games>
set -euo pipefail

games=$(realpath "$1")
cd "$(dirname "$0")/../.."
root=$PWD
tools=$root/tools/tour
work=$root/target/tour
python=${PYTHON:-python3}
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
java=$(realpath "$(command -v "$java")")

mvn -q --batch-mode -DskipTests package
mkdir -p "$work/classes" "$work/home/Documents"
rm -rf "$work/home/Games" "$work/settings.properties" "$work"/tour.*
mkdir "$work/home/Games"
find "$games" -maxdepth 1 -iname '*.nes' -exec cp {} "$work/home/Games" \;
"${java%java}javac" -d "$work/classes" -cp target/classes "$tools"/*.java

echo "The narrator is speaking"
"$python" "$tools/narrate.py" "$work"

echo "The file explorer is being recorded"
"$tools/explorer.sh" "$work" "$java" -jar "$(find "$root/target" -maxdepth 1 -name 'selfmat-nes-emulator-*.jar' -print -quit)"

"${CHROMIUM:-chromium}" --headless=new --allow-file-access-from-files --hide-scrollbars --window-size=1280,800 \
    --screenshot="$work/end.png" "file://$tools/end.html" 2> /dev/null

echo "The tour is being recorded, at its real speed. Leave the computer alone for three minutes"
SDL_VIDEODRIVER=offscreen SDL_AUDIODRIVER=dummy "$java" -Xmx1g --enable-native-access=ALL-UNNAMED \
    -cp "$work/classes:target/classes" dev.omatheusmesmo.selfmat.nes.emulator.ui.Tour "$work"

"$python" "$tools/mix.py" "$work"
ffmpeg -v error -y -i "$work/tour.mkv" -i "$work/mix.wav" -map 0:v -map 1:a -af alimiter=limit=0.8:level=false \
    -c:v libx264 -preset medium -crf 29 -pix_fmt yuv420p -threads 8 -c:a aac -b:a 128k -movflags +faststart "$work/tour.mp4"
poster=$(awk '$2 == "play" { print $1 + 6 }' "$work/chapters.txt")
ffmpeg -v error -y -ss "$poster" -i "$work/tour.mp4" -frames:v 1 -c:v libwebp -quality 82 "$work/tour.webp"
rm "$work/tour.mkv" "$work/tour.pcm" "$work/mix.wav"
echo "The tour is in $work/tour.mp4"
