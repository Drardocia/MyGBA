// Emulator core wrapper (no JNI) so it can be unit-tested on a normal computer.
#pragma once
#include <cstdint>
#include <string>

namespace emu {
constexpr int W = 240, H = 160;
constexpr int OUT_RATE = 48000;
enum AudioMode { STRETCH = 0, MUTE_FF = 1, RAW = 2 };

bool load(const char* romPath, const char* savePath, int idleMode);
void unload();
bool loaded();
void reset();
void setVolume(int percent);

// Runs `frames` frames and writes ~1/60 s of stereo int16 audio to `out`.
// Returns stereo frames written (0..capFrames), or -1 if nothing is loaded.
int step(int frames, int keys, int16_t* out, int capFrames, int audioMode, bool skipRender);

void copyFrame(uint8_t* dst);  // 240*160*4 bytes RGBA, safe from any thread
bool saveState(const char* path);
bool loadState(const char* path);
void clearCheats();
bool addCheat(const char* name, const char* code, bool enabled);
std::string gameTitle();
}  // namespace emu
