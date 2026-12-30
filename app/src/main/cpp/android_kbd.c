/*
 * Android input/keyboard backend for Digger Remastered.
 * Thread-safe scancode state + key event queue bridging swipe gestures,
 * on-screen controls, physical keyboards, and high-score initial entry.
 */

#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>

#include "def.h"
#include "hardware.h"
#include "input.h"
#include "android_bridge.h"

#define KBLEN 64

int keycodes[NKEYS][5] = {
    {AK_RIGHT,      -2, -2, -2, -2}, /* 1 Right */
    {AK_UP,         -2, -2, -2, -2}, /* 1 Up */
    {AK_LEFT,       -2, -2, -2, -2}, /* 1 Left */
    {AK_DOWN,       -2, -2, -2, -2}, /* 1 Down */
    {AK_FIRE,       -2, -2, -2, -2}, /* 1 Fire */
    {AK_RIGHT2,     -2, -2, -2, -2}, /* 2 Right */
    {AK_UP2,        -2, -2, -2, -2}, /* 2 Up */
    {AK_LEFT2,      -2, -2, -2, -2}, /* 2 Left */
    {AK_DOWN2,      -2, -2, -2, -2}, /* 2 Down */
    {AK_FIRE2,      -2, -2, -2, -2}, /* 2 Fire */
    {AK_CHEAT,      -2, -2, -2, -2}, /* Cheat */
    {AK_SPEED_UP,   -2, -2, -2, -2}, /* Accelerate */
    {AK_SPEED_DOWN, -2, -2, -2, -2}, /* Brake */
    {AK_MUSIC,      -2, -2, -2, -2}, /* Music */
    {AK_SOUND,      -2, -2, -2, -2}, /* Sound */
    {AK_EXIT,       -2, -2, -2, -2}, /* Exit */
    {AK_PAUSE,      -2, -2, -2, -2}, /* Pause */
    {AK_MODE,       -2, -2, -2, -2}, /* Change mode */
    {AK_SAVE_DRF,   -2, -2, -2, -2}, /* Save DRF */
    {AK_REDEF,      -2, -2, -2, -2}  /* Redefine keys */
};

struct kbent {
    int16_t sym;
    int16_t scancode;
};

static pthread_mutex_t kbd_mutex = PTHREAD_MUTEX_INITIALIZER;
static bool key_down[AK_MAX];
static int fire_pulse_ticks = 0;
static struct kbent kbuffer[KBLEN];
static int16_t klen = 0;

void android_kbd_set_direction(int dir_mask)
{
    pthread_mutex_lock(&kbd_mutex);
    key_down[AK_UP]    = (dir_mask & INPUT_CTRL_UP) != 0;
    key_down[AK_DOWN]  = (dir_mask & INPUT_CTRL_DOWN) != 0;
    key_down[AK_LEFT]  = (dir_mask & INPUT_CTRL_LEFT) != 0;
    key_down[AK_RIGHT] = (dir_mask & INPUT_CTRL_RIGHT) != 0;
    pthread_mutex_unlock(&kbd_mutex);
}

void android_kbd_set_fire(bool pressed)
{
    pthread_mutex_lock(&kbd_mutex);
    key_down[AK_FIRE] = pressed;
    pthread_mutex_unlock(&kbd_mutex);
}

void android_kbd_fire_pulse(void)
{
    pthread_mutex_lock(&kbd_mutex);
    /* Hold fire active for 3 polls so quick taps always register on the next tick */
    fire_pulse_ticks = 3;
    pthread_mutex_unlock(&kbd_mutex);
}

void android_kbd_push_key(int16_t scancode, int16_t sym)
{
    pthread_mutex_lock(&kbd_mutex);
    if (klen == KBLEN) {
        klen--;
        memmove(kbuffer, kbuffer + 1, (size_t)klen * sizeof(struct kbent));
    }
    kbuffer[klen].scancode = scancode;
    kbuffer[klen].sym = sym;
    klen++;
    pthread_mutex_unlock(&kbd_mutex);
}

void android_kbd_clear_all(void)
{
    pthread_mutex_lock(&kbd_mutex);
    memset(key_down, 0, sizeof(key_down));
    fire_pulse_ticks = 0;
    klen = 0;
    pthread_mutex_unlock(&kbd_mutex);
}

bool kbd_async_key_state(int key)
{
    if (key <= 0 || key >= AK_MAX) {
        return false;
    }
    pthread_mutex_lock(&kbd_mutex);
    bool down = key_down[key];
    if (key == AK_FIRE && fire_pulse_ticks > 0) {
        down = true;
        fire_pulse_ticks--;
    }
    pthread_mutex_unlock(&kbd_mutex);
    return down;
}

void initkeyb(void)
{
    android_kbd_clear_all();
}

void restorekeyb(void)
{
    android_kbd_clear_all();
}

bool kbhit(void)
{
    pthread_mutex_lock(&kbd_mutex);
    bool hit = (klen > 0);
    pthread_mutex_unlock(&kbd_mutex);
    return hit;
}

int16_t getkey(bool scancode)
{
    while (!kbhit()) {
        if (android_should_stop()) {
            return scancode ? AK_EXIT : 'A';
        }
        gethrt(true, 1);
    }

    pthread_mutex_lock(&kbd_mutex);
    int16_t result = 0;
    if (klen > 0) {
        result = scancode ? kbuffer[0].scancode : kbuffer[0].sym;
        klen--;
        if (klen > 0) {
            memmove(kbuffer, kbuffer + 1, (size_t)klen * sizeof(struct kbent));
        }
    }
    pthread_mutex_unlock(&kbd_mutex);
    return result;
}
