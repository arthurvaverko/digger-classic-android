/*
 * Android audio backend for Digger Remastered.
 * Uses the exact upstream PC-speaker synthesizer (newsnd.c + soundgen.c)
 * and biquad bandpass filter (digger_math.c), pulled by Android AudioTrack.
 */

#include <limits.h>
#include <math.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "def.h"
#include "device.h"
#include "digger_math.h"
#include "newsnd.h"
#include "sdl_snd.h"
#include "sound.h"
#include "android_bridge.h"

_Atomic bool wave_device_available = false;

static pthread_mutex_t snd_mutex = PTHREAD_MUTEX_INITIALIZER;
static bool snd_ready = false;
static bool snd_paused = false;
static int snd_sample_rate = 44100;
static struct bqd_filter *lp_fltr = NULL;
static struct bqd_filter *hp_fltr = NULL;

bool initsounddevice(void)
{
    return true;
}

bool setsounddevice(uint16_t samprate, uint16_t bufsize)
{
    (void)bufsize;
    pthread_mutex_lock(&snd_mutex);
    if (lp_fltr != NULL) {
        free(lp_fltr);
        lp_fltr = NULL;
    }
    if (hp_fltr != NULL) {
        free(hp_fltr);
        hp_fltr = NULL;
    }
    snd_sample_rate = (samprate > 0) ? (int)samprate : 44100;
    lp_fltr = bqd_lp_init(snd_sample_rate, 4000);
    hp_fltr = bqd_hp_init(snd_sample_rate, 1000);
    snd_paused = false;
    snd_ready = true;
    pthread_mutex_unlock(&snd_mutex);

    soundqueueenable();
    atomic_store(&wave_device_available, true);
    return true;
}

void pausesounddevice(bool p)
{
    pthread_mutex_lock(&snd_mutex);
    snd_paused = p;
    pthread_mutex_unlock(&snd_mutex);
}

void wakesounddevice(void)
{
    pthread_mutex_lock(&snd_mutex);
    snd_paused = false;
    pthread_mutex_unlock(&snd_mutex);
    atomic_store(&wave_device_available, true);
}

int android_snd_get_sample_rate(void)
{
    return snd_sample_rate;
}

int android_snd_fill(int16_t *out, int sample_count)
{
    if (out == NULL || sample_count <= 0) {
        return 0;
    }

    pthread_mutex_lock(&snd_mutex);
    if (!snd_ready || snd_paused || android_is_app_paused()) {
        pthread_mutex_unlock(&snd_mutex);
        memset(out, 0, (size_t)sample_count * sizeof(int16_t));
        return sample_count;
    }

    if (!atomic_load(&wave_device_available)) {
        atomic_store(&wave_device_available, true);
    }

    for (int i = 0; i < sample_count; i++) {
        double sample = (double)getsample();
        if (hp_fltr != NULL) {
            sample = bqd_apply(hp_fltr, sample);
        }
        if (lp_fltr != NULL) {
            sample = bqd_apply(lp_fltr, sample);
        }
        double rounded = round(sample);
        if (rounded > INT16_MAX) {
            rounded = INT16_MAX;
        } else if (rounded < INT16_MIN) {
            rounded = INT16_MIN;
        }
        out[i] = (int16_t)rounded;
    }
    pthread_mutex_unlock(&snd_mutex);
    return sample_count;
}
