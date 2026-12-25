#!/bin/bash
# Puts the web page together in target/site: the files of site and the shaders of the emulator, which it runs too.
# To look at it: python3 -m http.server -d target/site
set -euo pipefail

cd "$(dirname "$0")/.."
rm -rf target/site
mkdir -p target/site/shaders
cp -r site/. target/site
cp tools/shaders/*.frag tools/shaders/*.glsl target/site/shaders
echo "The page is in target/site"
