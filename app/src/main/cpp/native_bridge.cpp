// JNI bridge between Kotlin and the mGBA core.
// All core calls happen on ONE thread (the emulation thread) except nativeCopyFrame (GL thread, mutex-guarded).
#include <jni.h>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include <mgba/core/blip_buf.h>
#include <mgba/core/cheats.h>
#include <mgba/core/config.h>
#include <mgba/core/core.h>
#include <mgba/core/serialize.h>
#include <mgba/gba/core.h>
#include <mgba-util/vfs.h>

#include "time_stretch.h"

namespace {
constexpr int W = 240, H = 160;
constexpr int OUT_RATE = 48000;
constexpr int SILENCE_FRAMES = 800;  // ~1/60 s at 48 kHz, used to keep pacing while muted-in-FF

enum AudioMode { STRETCH = 0, MUTE_FF = 1, RAW = 2 };

struct Emu {
    mCore* core = nullptr;
    std::vector<uint32_t> video = std::vector<uint32_t>(W * H);
    std::vector<uint8_t> front = std::vector<uint8_t>(W * H * 4);
    std::mutex frameMutex;
    TimeStretcher stretch;
    std::vector<int16_t> raw;       // interleaved stereo accumulated for one step
    std::vector<int16_t> tmp;
    int volume = 100;               // percent, 0..200
    int lastFrameskip = -1;
    mCheatSet* cheatSet = nullptr;
} g;

std::string jstr(JNIEnv* env, jstring s) {
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}

void unloadCore() {
    if (!g.core) return;
    mCheatDeviceClear(g.core->cheatDevice(g.core));
    g.core->unloadROM(g.core);
    mCoreConfigDeinit(&g.core->config);
    g.core->deinit(g.core);
    g.core = nullptr;
    g.lastFrameskip = -1;
}

void setFrameskip(int n) {
    if (!g.core || n == g.lastFrameskip) return;
    mCoreConfigSetIntValue(&g.core->config, "frameskip", n);
    g.core->reloadConfigOption(g.core, "frameskip", &g.core->config);
    g.lastFrameskip = n;
}
}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_app_freegba_NativeBridge_nativeLoad(JNIEnv* env, jobject, jstring romPath, jstring savePath,
                                         jint idleMode) {
    unloadCore();
    std::string rom = jstr(env, romPath), sav = jstr(env, savePath);

    mCore* core = GBACoreCreate();
    if (!core) return JNI_FALSE;
    core->init(core);
    mCoreInitConfig(core, nullptr);
    mCoreConfigSetValue(&core->config, "idleOptimization",
                        idleMode == 0 ? "ignore" : (idleMode == 2 ? "detect" : "remove"));
    mCoreConfigSetIntValue(&core->config, "frameskip", 0);
    core->reloadConfigOption(core, nullptr, &core->config);

    core->setAudioBufferSize(core, 2048);
    std::memset(g.video.data(), 0, g.video.size() * 4);
    core->setVideoBuffer(core, reinterpret_cast<color_t*>(g.video.data()), W);

    VFile* romVf = VFileOpen(rom.c_str(), O_RDONLY);
    if (!romVf || !core->loadROM(core, romVf)) {
        if (romVf) romVf->close(romVf);
        mCoreConfigDeinit(&core->config);
        core->deinit(core);
        return JNI_FALSE;
    }
    VFile* savVf = VFileOpen(sav.c_str(), O_CREAT | O_RDWR);
    if (savVf) core->loadSave(core, savVf);

    blip_set_rates(core->getAudioChannel(core, 0), core->frequency(core), OUT_RATE);
    blip_set_rates(core->getAudioChannel(core, 1), core->frequency(core), OUT_RATE);

    core->reset(core);
    g.core = core;
    g.cheatSet = nullptr;
    g.stretch.reset();
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeUnload(JNIEnv*, jobject) { unloadCore(); }

JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeReset(JNIEnv*, jobject) {
    if (g.core) { g.core->reset(g.core); g.stretch.reset(); }
}

JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeSetVolume(JNIEnv*, jobject, jint percent) {
    g.volume = percent < 0 ? 0 : (percent > 200 ? 200 : percent);
}

// Emulate `frames` frames, then write ~1/60 s of audio into `out` (interleaved stereo int16).
// audioMode: 0 = pitch-preserving stretch, 1 = silence while fast-forwarding, 2 = raw (caller raises playback rate)
// Returns the number of stereo frames written to `out`, or -1 if no game is loaded.
JNIEXPORT jint JNICALL
Java_app_freegba_NativeBridge_nativeStep(JNIEnv* env, jobject, jint frames, jint keys, jshortArray outArr,
                                         jint audioMode, jboolean skipRender) {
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

    // Publish the newest picture for the GL thread.
    {
        std::lock_guard<std::mutex> lock(g.frameMutex);
        std::memcpy(g.front.data(), g.video.data(), g.front.size());
    }

    jsize cap = env->GetArrayLength(outArr) / 2;  // stereo frames
    std::vector<int16_t>& outBuf = g.tmp;         // reuse as scratch
    std::vector<int16_t> result;
    int rawFrames = (int) (g.raw.size() / 2);

    if (frames == 1 || audioMode == RAW) {
        g.stretch.setRatio(1.0);
        result = g.raw;
    } else if (audioMode == MUTE_FF) {
        g.stretch.setRatio(1.0);
        result.assign((size_t) SILENCE_FRAMES * 2, 0);
    } else {
        g.stretch.setRatio((double) frames);
        g.stretch.push(g.raw.data(), rawFrames);
        result.resize((size_t) cap * 2);
        int n = g.stretch.pull(result.data(), cap);
        result.resize((size_t) n * 2);
    }
    (void) outBuf;

    int n = (int) (result.size() / 2);
    if (n > cap) n = cap;
    if (g.volume != 100) {
        for (int i = 0; i < n * 2; i++) {
            int v = result[i] * g.volume / 100;
            result[i] = (int16_t) (v > 32767 ? 32767 : (v < -32768 ? -32768 : v));
        }
    }
    if (n > 0) env->SetShortArrayRegion(outArr, 0, n * 2, result.data());
    return n;
}

// Copies the latest 240x160 RGBA frame into a direct ByteBuffer (called from the GL thread).
JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeCopyFrame(JNIEnv* env, jobject, jobject buf) {
    void* dst = env->GetDirectBufferAddress(buf);
    if (!dst || env->GetDirectBufferCapacity(buf) < (jlong) g.front.size()) return;
    std::lock_guard<std::mutex> lock(g.frameMutex);
    std::memcpy(dst, g.front.data(), g.front.size());
}

JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeSaveState(JNIEnv* env, jobject, jstring path) {
    if (!g.core) return JNI_FALSE;
    std::string p = jstr(env, path);
    VFile* vf = VFileOpen(p.c_str(), O_CREAT | O_TRUNC | O_RDWR);
    if (!vf) return JNI_FALSE;
    bool ok = mCoreSaveStateNamed(g.core, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeLoadState(JNIEnv* env, jobject, jstring path) {
    if (!g.core) return JNI_FALSE;
    std::string p = jstr(env, path);
    VFile* vf = VFileOpen(p.c_str(), O_RDONLY);
    if (!vf) return JNI_FALSE;
    bool ok = mCoreLoadStateNamed(g.core, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    g.stretch.reset();
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeClearCheats(JNIEnv*, jobject) {
    if (!g.core) return;
    mCheatDeviceClear(g.core->cheatDevice(g.core));
}

// One cheat = one named set; `code` may hold several lines (GameShark / Action Replay / CodeBreaker / VBA).
JNIEXPORT jboolean JNICALL
Java_app_freegba_NativeBridge_nativeAddCheat(JNIEnv* env, jobject, jstring name, jstring code, jboolean enabled) {
    if (!g.core) return JNI_FALSE;
    mCheatDevice* dev = g.core->cheatDevice(g.core);
    if (!dev) return JNI_FALSE;
    std::string n = jstr(env, name), c = jstr(env, code);
    mCheatSet* set = dev->createSet(dev, n.c_str());
    if (!set) return JNI_FALSE;
    bool any = false;
    size_t start = 0;
    while (start <= c.size()) {
        size_t end = c.find('\n', start);
        if (end == std::string::npos) end = c.size();
        std::string line = c.substr(start, end - start);
        // trim
        size_t a = line.find_first_not_of(" \t\r"), b = line.find_last_not_of(" \t\r");
        if (a != std::string::npos) {
            line = line.substr(a, b - a + 1);
            if (set->addLine(set, line.c_str(), 0 /* GBA_CHEAT_AUTODETECT */)) any = true;
        }
        start = end + 1;
    }
    set->enabled = enabled && any;
    mCheatAddSet(dev, set);
    return any ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL Java_app_freegba_NativeBridge_nativeGameTitle(JNIEnv* env, jobject) {
    if (!g.core) return env->NewStringUTF("");
    char title[32] = {0};
    g.core->getGameTitle(g.core, title);
    return env->NewStringUTF(title);
}

}  // extern "C"
