/*
 * Android timer & frame-pacing backend for Digger Remastered.
 * Preserves the exact upstream PFD/recfilter timing loop (12.5 Hz base tick)
 * using CLOCK_MONOTONIC, with clean suspend/resume when the app backgrounds.
 */

#include <math.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <time.h>

#include "def.h"
#include "digger_math.h"
#include "game.h"
#include "hardware.h"
#include "sprite.h"
#include "android_bridge.h"

static struct PFD phase_detector;
static struct recfilter *loop_error = NULL;
static uint64_t start_ms = 0;
static uint64_t paused_accum_ms = 0;
static uint64_t pause_begin_ms = 0;

static pthread_mutex_t lifecycle_mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t lifecycle_cond = PTHREAD_COND_INITIALIZER;
static _Atomic bool app_paused = false;
static _Atomic bool stop_requested = false;
static _Atomic int current_phase = ANDROID_PHASE_TITLE;

static uint64_t raw_monotonic_ms(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000ull + (uint64_t)(ts.tv_nsec / 1000000l);
}

static uint64_t game_ticks_ms(void)
{
    uint64_t now = raw_monotonic_ms();
    if (start_ms == 0) {
        start_ms = now;
    }
    uint64_t elapsed = now - start_ms;
    return (elapsed > paused_accum_ms) ? (elapsed - paused_accum_ms) : 0;
}

static void sleep_ms(uint32_t ms)
{
    if (ms == 0) {
        return;
    }
    struct timespec ts;
    ts.tv_sec = (time_t)(ms / 1000u);
    ts.tv_nsec = (long)(ms % 1000u) * 1000000l;
    nanosleep(&ts, NULL);
}

void android_set_game_phase(int phase)
{
    atomic_store(&current_phase, phase);
}

int android_get_game_phase(void)
{
    return atomic_load(&current_phase);
}

bool android_should_stop(void)
{
    return atomic_load(&stop_requested);
}

void android_request_stop(void)
{
    pthread_mutex_lock(&lifecycle_mutex);
    atomic_store(&stop_requested, true);
    atomic_store(&app_paused, false);
    pthread_cond_broadcast(&lifecycle_cond);
    pthread_mutex_unlock(&lifecycle_mutex);
}

void android_set_app_paused(bool paused)
{
    pthread_mutex_lock(&lifecycle_mutex);
    bool was_paused = atomic_load(&app_paused);
    if (paused && !was_paused) {
        pause_begin_ms = raw_monotonic_ms();
        atomic_store(&app_paused, true);
    } else if (!paused && was_paused) {
        uint64_t now = raw_monotonic_ms();
        if (now > pause_begin_ms) {
            paused_accum_ms += (now - pause_begin_ms);
        }
        atomic_store(&app_paused, false);
        pthread_cond_broadcast(&lifecycle_cond);
    }
    pthread_mutex_unlock(&lifecycle_mutex);
}

bool android_is_app_paused(void)
{
    return atomic_load(&app_paused);
}

void android_wait_if_paused(void)
{
    if (!atomic_load(&app_paused)) {
        return;
    }
    pthread_mutex_lock(&lifecycle_mutex);
    while (atomic_load(&app_paused) && !atomic_load(&stop_requested)) {
        pthread_cond_wait(&lifecycle_cond, &lifecycle_mutex);
    }
    pthread_mutex_unlock(&lifecycle_mutex);
}

void inittimer(void)
{
    double tfreq = 1000000.0 / (dgstate.ftime > 0 ? (double)dgstate.ftime : (double)DEFAULT_FTIME);
    if (loop_error != NULL) {
        free(loop_error);
        loop_error = NULL;
    }
    loop_error = recfilter_init(tfreq, 0.1);
    PFD_init(&phase_detector, 0.0);
    start_ms = raw_monotonic_ms();
    paused_accum_ms = 0;
}

void gethrt(bool minsleep, int mult)
{
    uint32_t add_delay;
    double eval, clk_rl, tfreq, add_delay_d, filterval;

    android_wait_if_paused();
    if (android_should_stop()) {
        return;
    }

    if (dgstate.ftime <= 1) {
        doscreenupdate(false);
        if (minsleep) {
            sleep_ms(10);
        }
        return;
    }

    if (loop_error == NULL) {
        inittimer();
    }

    tfreq = (double)mult * 1000000.0 / (double)dgstate.ftime;
    clk_rl = (double)game_ticks_ms() * tfreq / 1000.0;
    eval = PFD_get_error(&phase_detector, clk_rl);
    if (eval != 0.0) {
        filterval = recfilter_apply(loop_error, sigmoid(eval));
    } else {
        filterval = recfilter_getlast(loop_error);
    }
    add_delay_d = freqoff_to_period(tfreq, 1.0, filterval) * 1000.0;
    if (add_delay_d < 1.0) {
        add_delay_d = 1.0;
    } else if (add_delay_d > 250.0) {
        add_delay_d = 250.0;
    }
    add_delay = (uint32_t)llround(add_delay_d);

    doscreenupdate(false);
    sleep_ms(add_delay);
}

int32_t getkips(void)
{
    return 1;
}

void olddelay(int16_t t)
{
    if (t > 0) {
        sleep_ms((uint32_t)t);
    }
}

void s0soundoff(void) {}
void s0setspkrt2(void) {}
void s0settimer0(uint16_t t0v) { (void)t0v; }
void s0settimer2(uint16_t t2v, bool mode) { (void)t2v; (void)mode; }
void s0timer0(uint16_t t0v) { (void)t0v; }
void s0timer2(uint16_t t2v, bool mode) { (void)t2v; (void)mode; }
void s0soundinitglob(void) {}
void s0soundkillglob(void) {}

#include <string.h>
#include "microsippy/src/public/usipy_str.h"

uint64_t netsim_monotonic_ns(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000ull + (uint64_t)ts.tv_nsec;
}

int usipy_str_eq(const struct usipy_str *a, const struct usipy_str *b)
{
    if (a == NULL || b == NULL) return 0;
    if (a->l != b->l) return 0;
    if (a->l == 0) return 1;
    return memcmp(a->s.ro, b->s.ro, a->l) == 0 ? 1 : 0;
}

