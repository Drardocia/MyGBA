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
constexpr int SILENCE_FRAMES = 800;  // ~1/60 s at 48 kHz

struct State {
    mCore* core = nullptr;
    std::vector<uint32_t> video = std::vector<uint32_t>(W * H);
    std::vector<uint32_t> front = std::vector<uint32_t>(W * H);
    std::mutex frameMutex;
    TimeStretcher stretch;
    std::vector<int16_t> raw, tmp, result;
    int volume = 100;
    int lastFrameskip = -1;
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
    g.stretch.reset();
    g.raw.reserve(32768);
    return true;
}

void reset() {
    if (!g.core) return;
    g.core->reset(g.core);
    g.stretch.reset();
}

void setVolume(int percent) { g.volume = percent < 0 ? 0 : (percent > 200 ? 200 : percent); }

int step(int frames, int keys, int16_t* out, int capFrames, int audioMode, bool skipRender) {
    if (!g.core) return -1;
    if (frames < 1) frames = 1;
    mCore* core = g.core;
    core->setKeys(core, (uint32_t) keys);
    setFrameskip(skipRender && frames > 1 ? frames - 1 : 0);

    g.raw.clear();
    blip_t* left = core->getAudioChannel(core, 0);
    blip_t* right = core->getAudioChannel(core, 1);
    for (int f = 0; f < frames; f++) {
        core->runFrame(core);
        int avail = blip_samples_avail(left);
        if (avail <= 0) continue;
        if ((int) g.tmp.size() < avail * 2) g.tmp.resize((size_t) avail * 2);
        blip_read_samples(left, g.tmp.data(), avail, 1);
        blip_read_samples(right, g.tmp.data() + 1, avail, 1);
        g.raw.insert(g.raw.end(), g.tmp.begin(), g.tmp.begin() + (long) avail * 2);
    }

    {
        std::lock_guard<std::mutex> lock(g.frameMutex);
        const uint32_t* s = g.video.data();
        uint32_t* d = g.front.data();
        for (int i = 0; i < W * H; i++) d[i] = s[i] | 0xFF000000u;
    }

    const int16_t* src = nullptr;
    int n = 0;
    int rawFrames = (int) (g.raw.size() / 2);
    if (frames == 1 || audioMode == RAW) {
        g.stretch.setRatio(1.0);
        src = g.raw.data();
        n = rawFrames;
    } else if (audioMode == MUTE_FF) {
        g.stretch.setRatio(1.0);
        g.result.assign((size_t) SILENCE_FRAMES * 2, 0);
        src = g.result.data();
        n = SILENCE_FRAMES;
    } else {
        g.stretch.setRatio((double) frames);
        g.stretch.push(g.raw.data(), rawFrames);
        if ((int) g.result.size() < capFrames * 2) g.result.resize((size_t) capFrames * 2);
        n = g.stretch.pull(g.result.data(), capFrames);
        src = g.result.data();
    }
    if (n > capFrames) n = capFrames;
    if (n <= 0) return 0;

    if (g.volume == 100) {
        std::memcpy(out, src, (size_t) n * 2 * sizeof(int16_t));
    } else {
        for (int i = 0; i < n * 2; i++) {
            int v = src[i] * g.volume / 100;
            out[i] = (int16_t) (v > 32767 ? 32767 : (v < -32768 ? -32768 : v));
        }
    }
    return n;
}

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
    g.stretch.reset();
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
