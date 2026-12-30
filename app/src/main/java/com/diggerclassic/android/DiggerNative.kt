package com.diggerclassic.android

import android.graphics.Bitmap

object DiggerNative {
    init {
        System.loadLibrary("digger")
    }

    const val SCREEN_WIDTH = 640
    const val SCREEN_HEIGHT = 400

    // Bitmask matching upstream input.h (INPUT_CTRL_*)
    const val DIR_NONE = 0
    const val DIR_UP = 0x01
    const val DIR_DOWN = 0x02
    const val DIR_RIGHT = 0x04
    const val DIR_LEFT = 0x08

    // Engine phases matching android_bridge.h
    const val PHASE_TITLE = 0
    const val PHASE_PLAYING = 1
    const val PHASE_PAUSED = 2
    const val PHASE_INITIALS = 3

    // Android scancodes matching android_bridge.h
    const val AK_RIGHT = 1
    const val AK_UP = 2
    const val AK_LEFT = 3
    const val AK_DOWN = 4
    const val AK_FIRE = 5
    const val AK_SPEED_UP = 12
    const val AK_SPEED_DOWN = 13
    const val AK_MUSIC = 14
    const val AK_SOUND = 15
    const val AK_EXIT = 16
    const val AK_PAUSE = 17
    const val AK_MODE = 18
    const val AK_START = 21

    external fun nativeStart(filesDir: String)
    external fun nativeSetAppPaused(paused: Boolean)
    external fun nativeCopyFrame(bitmap: Bitmap, lastSeq: Long): Long
    external fun nativeFillAudio(outBuf: ShortArray, count: Int): Int
    external fun nativeGetAudioSampleRate(): Int
    external fun nativeSetDirection(dirMask: Int)
    external fun nativeSetFire(pressed: Boolean)
    external fun nativeFirePulse()
    external fun nativePushKey(scancode: Int, sym: Int)
    external fun nativeGetPhase(): Int
    external fun nativeIsMusicOn(): Boolean
    external fun nativeIsSoundOn(): Boolean
    external fun nativeSetCgaPalette(enabled: Boolean)
    external fun nativeIsCgaPalette(): Boolean
    external fun nativeIsFireReady(): Boolean
}
