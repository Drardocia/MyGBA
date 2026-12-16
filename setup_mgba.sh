#!/bin/sh
# Downloads the free, open-source mGBA core (MPL-2.0) into the native build folder.
set -e
cd "$(dirname "$0")/app/src/main/cpp"
if [ ! -d mgba ]; then
  git clone --depth 1 --branch 0.10.5 https://github.com/mgba-emu/mgba.git mgba
fi
echo "mGBA ready."
