/*
 * JNI bridge for Classic Digger Android.
 */

#include <android/bitmap.h>
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>

#include "def.h"
#include "game.h"
#include "input.h"
#include "sound.h"
#include "android_bridge.h"

#define LOG_TAG "DiggerNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static pthread_t game_thread;
static _Atomic bool game_started = false;

static void *game_thread_main(void *arg)
{
    (void)arg;
    LOGI("Starting Digger Remastered native engine thread");
    digger_android_entry();
    LOGI("Digger Remastered native engine thread exited");
    return NULL;
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeStart(
        JNIEnv *env, jobject thiz, jstring filesDir)
{
    (void)thiz;
    if (filesDir != NULL) {
        const char *path = (*env)->GetStringUTFChars(env, filesDir, NULL);
        if (path != NULL) {
            setenv("HOME", path, 1);
            (*env)->ReleaseStringUTFChars(env, filesDir, path);
        }
    }

    bool expected = false;
    if (!atomic_compare_exchange_strong(&game_started, &expected, true)) {
        /* Engine already running (e.g., after Activity configuration change) */
        android_set_app_paused(false);
        return;
    }

    int rc = pthread_create(&game_thread, NULL, game_thread_main, NULL);
    if (rc != 0) {
        LOGE("Failed to spawn Digger engine thread: %d", rc);
        atomic_store(&game_started, false);
    }
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeSetAppPaused(
        JNIEnv *env, jobject thiz, jboolean paused)
{
    (void)env;
    (void)thiz;
    android_set_app_paused(paused == JNI_TRUE);
}

JNIEXPORT jlong JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeCopyFrame(
        JNIEnv *env, jobject thiz, jobject bitmap, jlong lastSeq)
{
    (void)thiz;
    if (bitmap == NULL) {
        return lastSeq;
    }

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return lastSeq;
    }
    if (info.width != DIGGER_SCREEN_WIDTH ||
        info.height != DIGGER_SCREEN_HEIGHT ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return lastSeq;
    }

    void *pixels = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return lastSeq;
    }

    uint64_t new_seq = android_vid_copy_frame((uint32_t *)pixels, (uint64_t)lastSeq);
    AndroidBitmap_unlockPixels(env, bitmap);
    return (jlong)new_seq;
}

JNIEXPORT jint JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeFillAudio(
        JNIEnv *env, jobject thiz, jshortArray outBuf, jint count)
{
    (void)thiz;
    if (outBuf == NULL || count <= 0) {
        return 0;
    }
    jsize len = (*env)->GetArrayLength(env, outBuf);
    if (count > len) {
        count = len;
    }
    jshort *ptr = (*env)->GetPrimitiveArrayCritical(env, outBuf, NULL);
    if (ptr == NULL) {
        return 0;
    }
    int filled = android_snd_fill((int16_t *)ptr, (int)count);
    (*env)->ReleasePrimitiveArrayCritical(env, outBuf, ptr, 0);
    return (jint)filled;
}

JNIEXPORT jint JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeGetAudioSampleRate(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return (jint)android_snd_get_sample_rate();
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeSetDirection(
        JNIEnv *env, jobject thiz, jint dirMask)
{
    (void)env;
    (void)thiz;
    android_kbd_set_direction((int)dirMask);
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeSetFire(
        JNIEnv *env, jobject thiz, jboolean pressed)
{
    (void)env;
    (void)thiz;
    android_kbd_set_fire(pressed == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeFirePulse(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    android_kbd_fire_pulse();
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativePushKey(
        JNIEnv *env, jobject thiz, jint scancode, jint sym)
{
    (void)env;
    (void)thiz;
    android_kbd_push_key((int16_t)scancode, (int16_t)sym);
}

JNIEXPORT jint JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeGetPhase(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return (jint)android_get_game_phase();
}

JNIEXPORT jboolean JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeIsMusicOn(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return atomic_load(&musicflag) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeIsSoundOn(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return atomic_load(&soundflag) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeSetCgaPalette(
        JNIEnv *env, jobject thiz, jboolean enabled)
{
    (void)env;
    (void)thiz;
    android_vid_set_cga_palette(enabled == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeIsCgaPalette(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return android_vid_get_cga_palette() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_diggerclassic_android_DiggerNative_nativeIsFireReady(
        JNIEnv *env, jobject thiz)
{
    (void)env;
    (void)thiz;
    return digger_is_fire_ready() ? JNI_TRUE : JNI_FALSE;
}
