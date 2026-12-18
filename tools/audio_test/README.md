# Audio self-test (developer tool, runs on a normal computer)

Builds a tiny synthetic GBA ROM that plays a 440 Hz tone and runs it through the real emulator core code
(`app/src/main/cpp/emu_core.cpp`). It checks, at 1x/2x/4x/8x/16x and in both fast-forward sound modes:
- the pitch stays 440 Hz and the sound is not silent,
- exactly ~803 audio frames come out of every tick (steady frame pacing, no bursts),
- the speed switch doesn't click, muted mode is silent, a still picture is reported as unchanged,
- a separate test proves the "natural" mode keeps the original tempo while "smooth" speeds it up.

```
python3 mkrom.py                 # creates tone.gba
# build mGBA once (see app/src/main/cpp/CMakeLists.txt for the options), then:
g++ -O2 -std=c++17 -I../../app/src/main/cpp -I<mgba>/include -I<mgba>/src -I<mgba-build>/include \
    test.cpp ../../app/src/main/cpp/emu_core.cpp <mgba-build>/libmgba.a -lz -lpthread -o audio_test
./audio_test
```
