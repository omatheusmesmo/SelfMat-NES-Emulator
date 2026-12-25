#!/bin/bash
# Builds target/selfmat-nes with profile-guided optimization.
# Usage: tools/build-native-pgo.sh <rom>...
# Give it a few games that use different mappers. Needs Oracle GraalVM 25 in JAVA_HOME.
set -euo pipefail

if [ $# -eq 0 ]; then
    echo "Usage: $0 <rom>..." >&2
    exit 1
fi
for tool in native-image javac jar; do
    if [ ! -x "${JAVA_HOME:-}/bin/$tool" ]; then
        echo "JAVA_HOME must point to Oracle GraalVM 25 ($tool was not found)." >&2
        exit 1
    fi
done

roms=()
for rom in "$@"; do
    roms+=("$(realpath "$rom")")
done
cd "$(dirname "$0")/.."

mvn -q clean package
work="$PWD/target/pgo"
mkdir -p "$work/classes"

# Only the core is profiled: instrumenting the callback of the folder picker crashes the compiler of GraalVM 25.0.5.
"$JAVA_HOME/bin/jar" --create --file "$work/core.jar" \
    -C target/classes dev/omatheusmesmo/selfmat/nes/emulator/core -C target/classes META-INF/services
"$JAVA_HOME/bin/javac" -cp "$work/core.jar" -d "$work/classes" tools/NativeProfile.java
"$JAVA_HOME/bin/native-image" -cp "$work/core.jar:$work/classes" -O3 --pgo-instrument -o "$work/instrumented" NativeProfile
"$work/instrumented" "-XX:ProfilesDumpFile=$work/selfmat.iprof" "${roms[@]}" > /dev/null

mvn -q -Pnative package -DskipTests "-Dnative.profile=$work/selfmat.iprof"
echo "Built target/selfmat-nes"
