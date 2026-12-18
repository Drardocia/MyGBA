#include "emu_core.h"

#include <cstring>
#include <mutex>
#include <vector>

#include <mgba/core/blip_buf.h>
#include <mgba/core/cheats.h>
#include <mgba/core/config.h>
#include <mgba/core/core.h>
#include <mgba/core/serialize.h>
#include <mgba/gba/core.h>
#include <mgba-util/vfs.h>

#include "time_stretch.h"

static_assert(sizeof(color_t) == 4, "mGBA must be built with 32-bit colour");

namespace emu {
namespace {
constexpr int SILENCE_FRAMES = 803;  // ~1/59.73 s at 48 kHz, used if the core ever returns no audio
constexpr int BLEND_FRAMES = 128;    // short crossfade whenever the audio mode changes (no clicks)

struct State {
    mCore* core = nullptr;
    std::vector<uint32_t> video = std::vector<uint32_t>(W * H);
    std::vector<uint32_t> front = std::vector<uint32_t>(W * H);
    std::mutex frameMutex;
    TimeStretcher smooth{SMOOTH_HOP, SMOOTH_XFADE, SMOOTH_TOL};      // sped-up, natural pitch
    TimeStretcher natural{NATURAL_HOP, NATURAL_XFADE, NATURAL_TOL};  // 0.75 s clips at normal speed
    std::vector<int16_t> raw, tmp, result;
    int volume = 100;
    int lastFrameskip = -1;
    int curMode = -1;          // 0 = 1x passthrough, 1+audioMode while fast-forwarding; -1 = not set up yet
    int curFrames = 0;
    int carry = 0;             // remainder so audio per tick averages exactly raw/frames
    bool blend = true;
    int16_t lastL = 0, lastR = 0;
    bool changed = true;
} g;

void setFrameskip(int n) {
    if (!g.core || n == g.lastFrameskip) return;
    mCoreConfigSetIntValue(&g.core->config, "frameskip", n);
    g.core->reloadConfigOption(g.core, "frameskip", &g.core->config);
    g.lastFrameskip = n;
}
}  // namespace

bool loaded() { return g.core != nullptr; }

void unload() {
    if (!g.core) return;
    mCheatDeviceClear(g.core->cheatDevice(g.core));
    g.core->unloadROM(g.core);
    mCoreConfigDeinit(&g.core->config);
    g.core->deinit(g.core);
    g.core = nullptr;
    g.lastFrameskip = -1;
    g.curMode = -1;
}

bool load(const char* romPath, const char* savePath, int idleMode) {
    unload();
    mCore* core = GBACoreCreate();
    if (!core) return false;
    core->init(core);
    mCoreInitConfig(core, nullptr);

    // IMPORTANT: mGBA copies these into the audio hardware on every reset. If they stay at the
    // zero-initialised default, the master volume is 0 and the game is silent.
    core->opts.volume = 0x100;
    core->opts.mute = false;
    mCoreConfigSetIntValue(&core->config, "volume", 0x100);
    mCoreConfigSetIntValue(&core->config, "mute", 0);
    mCoreConfigSetValue(&core->config, "idleOptimization",
                        idleMode == 0 ? "ignore" : (idleMode == 2 ? "detect" : "remove"));
    mCoreConfigSetIntValue(&core->config, "frameskip", 0);
    core->reloadConfigOption(core, nullptr, &core->config);

    core->setAudioBufferSize(core, 2048);
    std::fill(g.video.begin(), g.video.end(), 0u);
    core->setVideoBuffer(core, reinterpret_cast<color_t*>(g.video.data()), W);

    VFile* romVf = VFileOpen(romPath, O_RDONLY);
    if (!romVf || !core->loadROM(core, romVf)) {
        if (romVf) romVf->close(romVf);
        mCoreConfigDeinit(&core->config);
        core->deinit(core);
        return false;
    }
    VFile* savVf = VFileOpen(savePath, O_CREAT | O_RDWR);
    if (savVf) core->loadSave(core, savVf);

    blip_set_rates(core->getAudioChannel(core, 0), core->frequency(core), OUT_RATE);
    blip_set_rates(core->getAudioChannel(core, 1), core->frequency(core), OUT_RATE);

    core->reset(core);
    g.core = core;
    g.curMode = -1; g.carry = 0; g.blend = true; g.lastL = g.lastR = 0; g.changed = true;
    g.raw.reserve(32768);
    return true;
}

void reset() {
    if (!g.core) return;
    g.core->reset(g.core);
    g.curMode = -1;
}

void setVolume(int percent) { g.volume = percent < 0 ? 0 : (percent > 200 ? 200 : percent); }

int step(int frames, int keys, int16_t* out, int capFrames, int audioMode, bool skipRender) {
    if (!g.core) return -1;
    if (frames < 1) frames = 1;
    mCore* core = g.core;
    core->setKeys(core, (uint32_t) keys);
    setFrameskip(skipRender && frames > 1 ? frames - 1 : 0);

    const bool ff = frames > 1;
    if (audioMode < NATURAL || audioMode > SMOOTH) audioMode = NATURAL;
    const bool collect = !(ff && audioMode == MUTE_FF);   // muted fast-forward doesn't need the samples

    g.raw.clear();
    blip_t* left = core->getAudioChannel(core, 0);
    blip_t* right = core->getAudioChannel(core, 1);
    for (int f = 0; f < frames; f++) {
        core->runFrame(core);
        int avail = blip_samples_avail(left);
        if (avail <= 0) continue;
        if ((int) g.tmp.size() < avail * 2) g.tmp.resize((size_t) avail * 2);
        // Always drain the buffers (the core would overflow them otherwise), keep the samples only if needed.
        blip_read_samples(left, g.tmp.data(), avail, 1);
        blip_read_samples(right, g.tmp.data() + 1, avail, 1);
        if (collect) g.raw.insert(g.raw.end(), g.tmp.begin(), g.tmp.begin() + (long) avail * 2);
    }

    {   // publish the picture and note whether it changed
        std::lock_guard<std::mutex> lock(g.frameMutex);
        const uint32_t* s = g.video.data();
        uint32_t* d = g.front.data();
        uint32_t diff = 0;
        for (int i = 0; i < W * H; i++) { uint32_t v = s[i] | 0xFF000000u; diff |= v ^ d[i]; d[i] = v; }
        g.changed = diff != 0;
    }

    // ---- audio: always hand back one steady slice (about 1/60 s) per call ----
    const int mode = ff ? 1 + audioMode : 0;
    if (mode != g.curMode || frames != g.curFrames) {
        g.curMode = mode; g.curFrames = frames; g.carry = 0; g.blend = true;
        g.smooth.reset(); g.natural.reset();
        g.smooth.setRatio((double) frames); g.natural.setRatio((double) frames);
    }

    int rawFrames = (int) (g.raw.size() / 2);
    int want;
    if (!ff) {
        want = rawFrames;
    } else if (!collect) {
        // Muted: the core still emulated `frames` frames, so a tick is that many raw frames long.
        want = SILENCE_FRAMES;
    } else if (rawFrames <= 0) {
        want = SILENCE_FRAMES;
    } else {
        g.carry += rawFrames;
        want = g.carry / frames;
        g.carry -= want * frames;
    }
    if (want > capFrames) want = capFrames;
    if (want <= 0) return 0;

    const int16_t* src = nullptr;
    if (!ff) {
        src = g.raw.data();
    } else {
        if ((int) g.result.size() < want * 2) g.result.resize((size_t) want * 2);
        if (!collect || rawFrames <= 0) {
            std::fill(g.result.begin(), g.result.begin() + (long) want * 2, (int16_t) 0);
        } else {
            TimeStretcher& ts = (audioMode == SMOOTH) ? g.smooth : g.natural;
            ts.push(g.raw.data(), rawFrames);
            ts.pull(g.result.data(), want);
        }
        src = g.result.data();
    }
    const int n = want;

    if (g.volume == 100) {
        std::memcpy(out, src, (size_t) n * 2 * sizeof(int16_t));
    } else {
        for (int i = 0; i < n * 2; i++) {
            int v = src[i] * g.volume / 100;
            out[i] = (int16_t) (v > 32767 ? 32767 : (v < -32768 ? -32768 : v));
        }
    }

    if (g.blend) {   // glide from the last sample we played, so switching speed never clicks
        int len = n < BLEND_FRAMES ? n : BLEND_FRAMES;
        for (int i = 0; i < len; i++) {
            float t = (float) (i + 1) / (float) len;
            out[i * 2] = (int16_t) (out[i * 2] * t + g.lastL * (1.f - t));
            out[i * 2 + 1] = (int16_t) (out[i * 2 + 1] * t + g.lastR * (1.f - t));
        }
        g.blend = false;
    }
    g.lastL = out[(n - 1) * 2];
    g.lastR = out[(n - 1) * 2 + 1];
    return n;
}

bool frameChanged() { std::lock_guard<std::mutex> lock(g.frameMutex); return g.changed; }

void copyFrame(uint8_t* dst) {
    std::lock_guard<std::mutex> lock(g.frameMutex);
    std::memcpy(dst, g.front.data(), g.front.size() * 4);
}

bool saveState(const char* path) {
    if (!g.core) return false;
    VFile* vf = VFileOpen(path, O_CREAT | O_TRUNC | O_RDWR);
    if (!vf) return false;
    bool ok = mCoreSaveStateNamed(g.core, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    return ok;
}

bool loadState(const char* path) {
    if (!g.core) return false;
    VFile* vf = VFileOpen(path, O_RDONLY);
    if (!vf) return false;
    bool ok = mCoreLoadStateNamed(g.core, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    g.curMode = -1;
    return ok;
}

void clearCheats() {
    if (g.core) mCheatDeviceClear(g.core->cheatDevice(g.core));
}

bool addCheat(const char* name, const char* codeStr, bool enabled) {
    if (!g.core) return false;
    mCheatDevice* dev = g.core->cheatDevice(g.core);
    if (!dev) return false;
    std::string c(codeStr);
    mCheatSet* set = dev->createSet(dev, name);
    if (!set) return false;
    bool any = false;
    size_t start = 0;
    while (start <= c.size()) {
        size_t end = c.find('\n', start);
        if (end == std::string::npos) end = c.size();
        std::string line = c.substr(start, end - start);
        size_t a = line.find_first_not_of(" \t\r"), b = line.find_last_not_of(" \t\r");
        if (a != std::string::npos) {
            line = line.substr(a, b - a + 1);
            if (set->addLine(set, line.c_str(), 0 /* GBA_CHEAT_AUTODETECT */)) any = true;
        }
        start = end + 1;
    }
    set->enabled = enabled && any;
    mCheatAddSet(dev, set);
    return any;
}

std::string gameTitle() {
    if (!g.core) return "";
    char title[32] = {0};
    g.core->getGameTitle(g.core, title);
    return title;
}
}  // namespace emu
