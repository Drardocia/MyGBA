package app.freegba

import java.nio.ByteBuffer

/** Thin JNI layer over the mGBA core (see cpp/native_bridge.cpp). */
object NativeBridge {
    init { System.loadLibrary("freegba") }

    external fun nativeLoad(romPath: String, savePath: String, idleMode: Int): Boolean
    external fun nativeUnload()
    external fun nativeReset()
    external fun nativeSetVolume(percent: Int)
    /** Runs [frames] frames and fills [out] with ~1/60 s of stereo audio. Returns stereo frames written. */
    external fun nativeStep(frames: Int, keys: Int, out: ShortArray, audioMode: Int, skipRender: Boolean): Int
    external fun nativeCopyFrame(buf: ByteBuffer)
    external fun nativeSaveState(path: String): Boolean
    external fun nativeLoadState(path: String): Boolean
    external fun nativeClearCheats()
    external fun nativeAddCheat(name: String, code: String, enabled: Boolean): Boolean
    external fun nativeGameTitle(): String
}
