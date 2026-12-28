/*
 * Android software video backend for Digger Remastered.
 * Renders the exact 640x400 8-bit indexed VGA framebuffer (using upstream
 * vgagrafx.c sprites, alpha.c bitmap font, and title_gz.c title screen)
 * into a double-buffered RGBA8888 buffer for Android Bitmap presentation.
 */

#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "alpha.h"
#include "def.h"
#include "hardware.h"
#include "sprite.h"
#include "title_gz.h"
#include "android_bridge.h"

extern const uint8_t *vgatable[];

static const int16_t xratio = 2;
static const int16_t yratio = 2;
static const int16_t yoffset = 0;
static const int16_t hratio = 2;
static const int16_t wratio = 2 * 4;

#define SCREEN_WIDTH  DIGGER_SCREEN_WIDTH
#define SCREEN_HEIGHT DIGGER_SCREEN_HEIGHT
#define virt2scrx(x)  ((x) * xratio)
#define virt2scry(y)  ((y) * yratio + yoffset)
#define virt2scrw(w)  ((w) * wratio)
#define virt2scrh(h)  ((h) * hratio)

typedef struct {
    uint8_t r;
    uint8_t g;
    uint8_t b;
} RgbColor;

/* Exact VGA 16-color palettes from upstream sdl_vid.c */
/* palette1, normal intensity */
static const RgbColor vga16_pal1[16] = {
    {0,0,0}, {0,0,128}, {0,128,0}, {0,128,128},
    {128,0,0}, {128,0,128}, {128,64,0}, {128,128,128},
    {64,64,64}, {0,0,255}, {0,255,0}, {0,255,255},
    {255,0,0}, {255,0,255}, {255,255,0}, {255,255,255}
};
/* palette1, high intensity */
static const RgbColor vga16_pal1i[16] = {
    {0,0,0}, {0,0,255}, {0,255,0}, {0,255,255},
    {255,0,0}, {255,0,255}, {255,128,0}, {196,196,196},
    {128,128,128}, {128,128,255}, {128,255,128}, {128,255,255},
    {255,128,128}, {255,128,255}, {255,255,128}, {255,255,255}
};
/* palette2, normal intensity (bonus mode) */
static const RgbColor vga16_pal2[16] = {
    {0,0,0}, {0,128,0}, {128,0,0}, {128,64,0},
    {0,0,128}, {0,128,128}, {128,0,128}, {128,128,128},
    {64,64,64}, {0,255,0}, {255,0,0}, {255,255,0},
    {0,0,255}, {0,255,255}, {255,0,255}, {255,255,255}
};
/* palette2, high intensity (bonus mode flash) */
static const RgbColor vga16_pal2i[16] = {
    {0,0,0}, {0,255,0}, {255,0,0}, {255,128,0},
    {0,0,255}, {0,255,255}, {255,0,255}, {196,196,196},
    {128,128,128}, {128,255,128}, {255,128,128}, {255,255,128},
    {128,128,255}, {128,255,255}, {255,128,255}, {255,255,255}
};

/* Classic 1983 IBM CGA 4-color look (optional toggle for retro purists) */
static const RgbColor cga_pal1[16] = {
    {0,0,0}, {0,170,0}, {0,170,0}, {0,170,0},
    {170,0,0}, {170,0,0}, {170,85,0}, {170,85,0},
    {0,0,0}, {0,255,0}, {0,255,0}, {0,255,0},
    {255,85,85}, {255,85,85}, {255,255,85}, {255,255,85}
};
static const RgbColor cga_pal2[16] = {
    {0,0,0}, {0,170,170}, {0,170,170}, {0,170,170},
    {170,0,170}, {170,0,170}, {170,170,170}, {170,170,170},
    {0,0,0}, {85,255,255}, {85,255,255}, {85,255,255},
    {255,85,255}, {255,85,255}, {255,255,255}, {255,255,255}
};

static const RgbColor *npalettes[2] = {vga16_pal1, vga16_pal2};
static const RgbColor *ipalettes[2] = {vga16_pal1i, vga16_pal2i};
static const RgbColor *cgapalettes[2] = {cga_pal1, cga_pal2};

static int16_t currpal = 0;
static int16_t currinten = 0;
static _Atomic bool use_cga_palette = false;

static uint8_t screen8[SCREEN_WIDTH * SCREEN_HEIGHT];
static uint32_t front_rgba[SCREEN_WIDTH * SCREEN_HEIGHT];
static uint32_t active_lut[256];

static pthread_mutex_t frame_mutex = PTHREAD_MUTEX_INITIALIZER;
static uint64_t frame_seq = 0;

typedef struct {
    int16_t w;
    int16_t h;
    uint8_t pixels[];
} SavedRect;

static inline uint32_t pack_rgba8888(uint8_t r, uint8_t g, uint8_t b)
{
    return 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | (uint32_t)r;
}

static void rebuild_lut(void)
{
    int p = (currpal != 0) ? 1 : 0;
    const RgbColor *pal;
    if (atomic_load(&use_cga_palette)) {
        pal = cgapalettes[p];
    } else {
        pal = (currinten == 1) ? ipalettes[p] : npalettes[p];
    }
    for (int i = 0; i < 16; i++) {
        active_lut[i] = pack_rgba8888(pal[i].r, pal[i].g, pal[i].b);
    }
    for (int i = 16; i < 256; i++) {
        active_lut[i] = active_lut[i & 15];
    }
}

void android_vid_set_cga_palette(bool enabled)
{
    atomic_store(&use_cga_palette, enabled);
}

bool android_vid_get_cga_palette(void)
{
    return atomic_load(&use_cga_palette);
}

void graphicsoff(void)
{
}

void gretrace(void)
{
}

void vgainit(void)
{
    memset(screen8, 0, sizeof(screen8));
    currpal = 0;
    currinten = 0;
    rebuild_lut();
    doscreenupdate(false);
}

void vgaclear(void)
{
    memset(screen8, 0, sizeof(screen8));
}

void vgainten(int16_t inten)
{
    currinten = (inten == 1) ? 1 : 0;
    rebuild_lut();
}

void vgapal(int16_t pal)
{
    currpal = (pal != 0) ? 1 : 0;
    currinten = 0;
    rebuild_lut();
}

void doscreenupdate(bool wait_for_present)
{
    (void)wait_for_present;
    rebuild_lut();

    pthread_mutex_lock(&frame_mutex);
    for (int i = 0; i < SCREEN_WIDTH * SCREEN_HEIGHT; i++) {
        front_rgba[i] = active_lut[screen8[i]];
    }
    frame_seq++;
    pthread_mutex_unlock(&frame_mutex);
}

uint64_t android_vid_copy_frame(uint32_t *dst_rgba, uint64_t last_seq)
{
    uint64_t seq;
    pthread_mutex_lock(&frame_mutex);
    seq = frame_seq;
    if (seq != last_seq && dst_rgba != NULL) {
        memcpy(dst_rgba, front_rgba, sizeof(front_rgba));
    }
    pthread_mutex_unlock(&frame_mutex);
    return seq;
}

void vgaputi(int16_t x, int16_t y, uint8_t *p, int16_t w, int16_t h)
{
    SavedRect *tmp = NULL;
    memcpy(&tmp, p, sizeof(SavedRect *));
    if (tmp == NULL) {
        return;
    }

    int sx = virt2scrx(x);
    int sy = virt2scry(y);
    int sw = virt2scrw(w);
    int sh = virt2scrh(h);
    if (sw > tmp->w) sw = tmp->w;
    if (sh > tmp->h) sh = tmp->h;

    for (int row = 0; row < sh; row++) {
        int dy = sy + row;
        if (dy < 0 || dy >= SCREEN_HEIGHT) continue;
        int src_off = row * tmp->w;
        int dst_off = dy * SCREEN_WIDTH + sx;
        int copy_x0 = 0;
        int copy_w = sw;
        if (sx < 0) {
            copy_x0 = -sx;
            copy_w -= copy_x0;
            dst_off = dy * SCREEN_WIDTH;
        }
        if (sx + copy_x0 + copy_w > SCREEN_WIDTH) {
            copy_w = SCREEN_WIDTH - (sx + copy_x0);
        }
        if (copy_w > 0) {
            memcpy(&screen8[dst_off], &tmp->pixels[src_off + copy_x0], (size_t)copy_w);
        }
    }
}

void vgageti(int16_t x, int16_t y, uint8_t *p, int16_t w, int16_t h)
{
    SavedRect *tmp = NULL;
    memcpy(&tmp, p, sizeof(SavedRect *));

    int sx = virt2scrx(x);
    int sy = virt2scry(y);
    int sw = virt2scrw(w);
    int sh = virt2scrh(h);

    if (tmp == NULL || tmp->w != sw || tmp->h != sh) {
        free(tmp);
        tmp = (SavedRect *)malloc(sizeof(SavedRect) + (size_t)sw * (size_t)sh);
        if (tmp == NULL) {
            memset(p, 0, sizeof(SavedRect *));
            return;
        }
        tmp->w = (int16_t)sw;
        tmp->h = (int16_t)sh;
        memcpy(p, &tmp, sizeof(SavedRect *));
    }

    memset(tmp->pixels, 0, (size_t)sw * (size_t)sh);
    for (int row = 0; row < sh; row++) {
        int dy = sy + row;
        if (dy < 0 || dy >= SCREEN_HEIGHT) continue;
        int dst_off = row * sw;
        int src_x = sx;
        int copy_x0 = 0;
        int copy_w = sw;
        if (src_x < 0) {
            copy_x0 = -src_x;
            copy_w -= copy_x0;
            src_x = 0;
        }
        if (src_x + copy_w > SCREEN_WIDTH) {
            copy_w = SCREEN_WIDTH - src_x;
        }
        if (copy_w > 0) {
            memcpy(&tmp->pixels[dst_off + copy_x0], &screen8[dy * SCREEN_WIDTH + src_x], (size_t)copy_w);
        }
    }
}

int16_t vgagetpix(int16_t x, int16_t y)
{
    if (x < 0 || y < 0 || x > 319 || y > 199) {
        return 0xff;
    }

    int sx = virt2scrx(x);
    int sy = virt2scry(y);
    int sw = virt2scrw(1);
    int sh = virt2scrh(1);
    int16_t rval = 0;

    for (int yi = 0; yi < sh; yi++) {
        int dy = sy + yi;
        if (dy >= SCREEN_HEIGHT) break;
        const uint8_t *row = &screen8[dy * SCREEN_WIDTH + sx];
        for (int xi = 0; xi < sw; xi++) {
            if (sx + xi < SCREEN_WIDTH && row[xi] != 0) {
                rval |= (int16_t)(0x80 >> xi);
            }
        }
    }
    return (int16_t)(rval & 0xee);
}

void vgaputim(int16_t x, int16_t y, int16_t ch, int16_t w, int16_t h)
{
    const uint8_t *spr = vgatable[ch * 2];
    const uint8_t *mask = vgatable[ch * 2 + 1];
    if (spr == NULL || mask == NULL) {
        return;
    }

    int sx = virt2scrx(x);
    int sy = virt2scry(y);
    int sw = virt2scrw(w);
    int sh = virt2scrh(h);

    for (int row = 0; row < sh; row++) {
        int dy = sy + row;
        if (dy < 0 || dy >= SCREEN_HEIGHT) continue;
        uint8_t *dst = &screen8[dy * SCREEN_WIDTH];
        const uint8_t *srow = spr + row * sw;
        const uint8_t *mrow = mask + row * sw;
        for (int col = 0; col < sw; col++) {
            int dx = sx + col;
            if (dx < 0 || dx >= SCREEN_WIDTH) continue;
            uint8_t sp = srow[col];
            if (sp != 0xff) {
                dst[dx] = (uint8_t)((dst[dx] & mrow[col]) | sp);
            }
        }
    }
}

void vgawrite(int16_t x, int16_t y, int16_t ch, int16_t c)
{
    if (!isvalchar(ch)) {
        return;
    }
    const uint8_t *glyph = ascii2vga[ch - 32];
    if (glyph == NULL) {
        return;
    }

    int sx = virt2scrx(x);
    int sy = virt2scry(y);
    int sw = virt2scrw(3); /* 24 */
    int sh = virt2scrh(12); /* 24 */

    for (int row = 0; row < sh; row++) {
        int dy = sy + row;
        if (dy < 0 || dy >= SCREEN_HEIGHT) continue;
        uint8_t *dst = &screen8[dy * SCREEN_WIDTH];
        const uint8_t *grow = glyph + row * sw;
        for (int col = 0; col < sw; col++) {
            int dx = sx + col;
            if (dx < 0 || dx >= SCREEN_WIDTH) continue;
            uint8_t color = grow[col];
            if (color == 10) {
                if (c == 2) color = 12;
                else if (c == 3) color = 14;
            } else if (color == 12) {
                if (c == 1) color = 2;
                else if (c == 2) color = 4;
                else if (c == 3) color = 6;
            }
            dst[dx] = color;
        }
    }
}

void vgatitle(void)
{
    gettitle(screen8);
}

/* Unused CGA stubs (VGA draw_api is used, with optional CGA palette toggle) */
void cgainit(void) {}
void cgaclear(void) {}
void cgatitle(void) {}
void cgawrite(int16_t x, int16_t y, int16_t ch, int16_t c) { (void)x; (void)y; (void)ch; (void)c; }
void cgaputim(int16_t x, int16_t y, int16_t ch, int16_t w, int16_t h) { (void)x; (void)y; (void)ch; (void)w; (void)h; }
void cgageti(int16_t x, int16_t y, uint8_t *p, int16_t w, int16_t h) { (void)x; (void)y; (void)p; (void)w; (void)h; }
void cgaputi(int16_t x, int16_t y, uint8_t *p, int16_t w, int16_t h) { (void)x; (void)y; (void)p; (void)w; (void)h; }
void cgapal(int16_t pal) { (void)pal; }
void cgainten(int16_t inten) { (void)inten; }
int16_t cgagetpix(int16_t x, int16_t y) { (void)x; (void)y; return 0; }
