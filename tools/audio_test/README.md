# Audio self-test (developer tool, runs on a normal computer)

Builds a tiny synthetic GBA ROM that plays a 440 Hz tone, runs it through the real emulator core code
(`app/src/main/cpp/emu_core.cpp`), and checks the sound at 1x, 2x, 4x, 8x and 16x:
it must be non-silent and stay at 440 Hz (pitch preserved).

```
python3 mkrom.py                 # creates tone.gba
# build mGBA once (see app/src/main/cpp/CMakeLists.txt for the options), then:
g++ -O2 -std=c++17 -I../../app/src/main/cpp -I<mgba>/include -I<mgba>/src -I<mgba-build>/include \
    test.cpp ../../app/src/main/cpp/emu_core.cpp <mgba-build>/libmgba.a -lz -lpthread -o audio_test
./audio_test
```
