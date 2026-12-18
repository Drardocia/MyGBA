// Emulator core wrapper (no JNI) so it can be unit-tested on a normal computer.
#pragma once
#include <cstdint>
#include <string>

namespace emu {
constexpr int W = 240, H = 160;
constexpr int OUT_RATE = 48000;
// What you hear while fast-forwarding.
//  NATURAL: ~0.75 s clips of the sound at its normal speed and pitch (not sped up)
//  MUTE_FF: silence
//  SMOOTH : whole sound sped up with natural pitch
enum AudioMode { NATURAL = 0, MUTE_FF = 1, SMOOTH = 2 };

bool load(const char* romPath, const char* savePath, int idleMode);
void unload();
bool loaded();
void reset();
void setVolume(int percent);

// Runs `frames` frames and writes ~1/60 s of stereo int16 audio to `out`.
// Returns stereo frames written (0..capFrames), or -1 if nothing is loaded.
int step(int frames, int keys, int16_t* out, int capFrames, int audioMode, bool skipRender);

// True if the last step() produced a picture different from the one before (lets the UI skip redundant draws).
bool frameChanged();
void copyFrame(uint8_t* dst);  // 240*160*4 bytes RGBA, safe from any thread
bool saveState(const char* path);
bool loadState(const char* path);
void clearCheats();
bool addCheat(const char* name, const char* code, bool enabled);
std::string gameTitle();
}  // namespace emu
