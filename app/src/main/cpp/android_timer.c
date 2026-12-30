/*
 * Android timer & frame-pacing backend for Digger Remastered.
 * Uses an exact CLOCK_MONOTONIC nanosecond deadline scheduler so frame pacing
 * stays locked at the exact authentic 12.5 Hz (80ms) rate with zero PFD
 * overshoot after level-intro redrawdelay() transitions.
 */

#include <errno.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "def.h"
#include "game.h"
#include "hardware.h"
#include "sprite.h"
#include "android_bridge.h"
#include "microsippy/src/public/usipy_str.h"

static uint64_t next_deadline_ns = 0;
static int last_mult = 0;
static uint32_t last_ftime = 0;

static pthread_mutex_t lifecycle_mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t lifecycle_cond = PTHREAD_COND_INITIALIZER;
static _Atomic bool app_paused = false;
static _Atomic bool stop_requested = false;
static _Atomic int current_phase = ANDROID_PHASE_TITLE;

static uint64_t raw_monotonic_ns(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000ull + (uint64_t)ts.tv_nsec;
}

static void sleep_ns(uint64_t ns)
{
    if (ns == 0) {
        return;
    }
    struct timespec req, rem;
    req.tv_sec = (time_t)(ns / 1000000000ull);
    req.tv_nsec = (long)(ns % 1000000000ull);
    while (nanosleep(&req, &rem) == -1 && errno == EINTR) {
        if (atomic_load(&stop_requested)) {
            break;
        }
        req = rem;
    }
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
        atomic_store(&app_paused, true);
    } else if (!paused && was_paused) {
        next_deadline_ns = 0; /* Re-anchor cleanly upon resume */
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
    next_deadline_ns = 0;
    pthread_mutex_unlock(&lifecycle_mutex);
}

void inittimer(void)
{
    next_deadline_ns = 0;
    last_mult = 0;
    last_ftime = 0;
}

void gethrt(bool minsleep, int mult)
{
    android_wait_if_paused();
    if (android_should_stop()) {
        return;
    }

    /* Present the completed frame immediately before sleeping */
    doscreenupdate(false);

    if (dgstate.ftime <= 1) {
        if (minsleep) {
            sleep_ns(10000000ull);
        }
        return;
    }

    int effective_mult = (mult > 0) ? mult : 1;
    uint64_t period_ns = ((uint64_t)dgstate.ftime * 1000ull) / (uint64_t)effective_mult;
    if (period_ns < 1000000ull) {
        period_ns = 1000000ull;
    }

    uint64_t now_ns = raw_monotonic_ns();
    if (next_deadline_ns == 0 ||
        effective_mult != last_mult ||
        dgstate.ftime != last_ftime ||
        now_ns > next_deadline_ns + period_ns * 2ull) {
        /* Reset deadline cleanly on rate change (e.g. redrawdelay 3x -> 1x) or resume */
        last_mult = effective_mult;
        last_ftime = dgstate.ftime;
        next_deadline_ns = now_ns + period_ns;
    } else {
        next_deadline_ns += period_ns;
    }

    if (next_deadline_ns > now_ns) {
        sleep_ns(next_deadline_ns - now_ns);
    }
}

int32_t getkips(void)
{
    return 1;
}

void olddelay(int16_t t)
{
    if (t > 0) {
        sleep_ns((uint64_t)t * 1000000ull);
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

uint64_t netsim_monotonic_ns(void)
{
    return raw_monotonic_ns();
}

int usipy_str_eq(const struct usipy_str *a, const struct usipy_str *b)
{
    if (a == NULL || b == NULL) return 0;
    if (a->l != b->l) return 0;
    if (a->l == 0) return 1;
    return memcmp(a->s.ro, b->s.ro, a->l) == 0 ? 1 : 0;
}
