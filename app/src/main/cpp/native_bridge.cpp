// JNI glue only. All emulator logic lives in emu_core.cpp.
#include <jni.h>
#include <string>
#include <vector>

#include "emu_core.h"

namespace {
std::string jstr(JNIEnv* env, jstring s) {
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}
std::vector<int16_t> gOut;  // scratch buffer reused every tick (no allocation in the hot path)
}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeLoad(JNIEnv* env, jobject, jstring rom, jstring sav, jint idle) {
    return emu::load(jstr(env, rom).c_str(), jstr(env, sav).c_str(), idle) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeUnload(JNIEnv*, jobject) { emu::unload(); }
JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeReset(JNIEnv*, jobject) { emu::reset(); }
JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeSetVolume(JNIEnv*, jobject, jint p) { emu::setVolume(p); }

JNIEXPORT jint JNICALL Java_app_freegba_NativeBridge_nativeStep(JNIEnv* env, jobject, jint frames, jint keys,
                                                               jshortArray outArr, jint audioMode, jboolean skipRender) {
    jsize cap = env->GetArrayLength(outArr) / 2;
    if ((jsize) gOut.size() < cap * 2) gOut.resize((size_t) cap * 2);
    int n = emu::step(frames, keys, gOut.data(), cap, audioMode, skipRender);
    if (n > 0) env->SetShortArrayRegion(outArr, 0, n * 2, gOut.data());
    return n;
}

JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeFrameChanged(JNIEnv*, jobject) {
    return emu::frameChanged() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeCopyFrame(JNIEnv* env, jobject, jobject buf) {
    void* dst = env->GetDirectBufferAddress(buf);
    if (!dst || env->GetDirectBufferCapacity(buf) < (jlong) (emu::W * emu::H * 4)) return;
    emu::copyFrame(static_cast<uint8_t*>(dst));
}

JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeSaveState(JNIEnv* env, jobject, jstring p) {
    return emu::saveState(jstr(env, p).c_str()) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeLoadState(JNIEnv* env, jobject, jstring p) {
    return emu::loadState(jstr(env, p).c_str()) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_app_freegba_NativeBridge_nativeClearCheats(JNIEnv*, jobject) { emu::clearCheats(); }
JNIEXPORT jboolean JNICALL Java_app_freegba_NativeBridge_nativeAddCheat(JNIEnv* env, jobject, jstring n, jstring c, jboolean en) {
    return emu::addCheat(jstr(env, n).c_str(), jstr(env, c).c_str(), en) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT jstring JNICALL Java_app_freegba_NativeBridge_nativeGameTitle(JNIEnv* env, jobject) {
    return env->NewStringUTF(emu::gameTitle().c_str());
}

}  // extern "C"
