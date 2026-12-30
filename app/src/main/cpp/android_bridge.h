#ifndef DIGGER_ANDROID_BRIDGE_H
#define DIGGER_ANDROID_BRIDGE_H

#include <stdbool.h>
#include <stdint.h>

#define DIGGER_SCREEN_WIDTH 640
#define DIGGER_SCREEN_HEIGHT 400

/* Game UI phases reported by the C engine to Android UI */
#define ANDROID_PHASE_TITLE    0
#define ANDROID_PHASE_PLAYING  1
#define ANDROID_PHASE_PAUSED   2
#define ANDROID_PHASE_INITIALS 3

/* Android internal scancodes mapped to Digger's NKEYS table */
#define AK_NONE       0
#define AK_RIGHT      1
#define AK_UP         2
#define AK_LEFT       3
#define AK_DOWN       4
#define AK_FIRE       5
#define AK_RIGHT2     6
#define AK_UP2        7
#define AK_LEFT2      8
#define AK_DOWN2      9
#define AK_FIRE2      10
#define AK_CHEAT      11
#define AK_SPEED_UP   12
#define AK_SPEED_DOWN 13
#define AK_MUSIC      14
#define AK_SOUND      15
#define AK_EXIT       16
#define AK_PAUSE      17
#define AK_MODE       18
#define AK_SAVE_DRF   19
#define AK_REDEF      20
#define AK_START      21
#define AK_MAX        32

/* Engine entry point (in main.c) */
int digger_android_entry(void);

/* Lifecycle & phase hooks */
void android_set_game_phase(int phase);
int android_get_game_phase(void);
bool android_should_stop(void);
void android_request_stop(void);
void android_set_app_paused(bool paused);
bool android_is_app_paused(void);
void android_wait_if_paused(void);

/* Video access */
uint64_t android_vid_copy_frame(uint32_t *dst_rgba, uint64_t last_seq);
void android_vid_set_cga_palette(bool enabled);
bool android_vid_get_cga_palette(void);

/* Audio access */
int android_snd_fill(int16_t *out, int sample_count);
int android_snd_get_sample_rate(void);

/* Input access */
void android_kbd_set_direction(int dir_mask);
void android_kbd_set_fire(bool pressed);
void android_kbd_fire_pulse(void);
void android_kbd_push_key(int16_t scancode, int16_t sym);
void android_kbd_clear_all(void);
bool digger_is_fire_ready(void);

#endif /* DIGGER_ANDROID_BRIDGE_H */
