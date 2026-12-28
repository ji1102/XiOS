#pragma once
#include "pet.h"
#include <string.h>

void social_scene(enum social_cue cue, int beat, int step);
void clock_face(const pet_t *p, int left);

enum color {
    NIGHT, DUSK, HAZE, CLOUD, SHADOW, INK, BROWN,
    WHITE, CREAM, PEACH, APRICOT, PINK, ROSE,
    AMBER, GOLD, LIGHT, MINT, TEAL, BLUE, LILAC
};

static inline void box(int x, int y, int w, int h, enum color c)
{
    int right = x + w, bottom = y + h;
    if (x < 0) x = 0;
    if (y < 0) y = 0;
    if (right > SIDE) right = SIDE;
    if (bottom > SIDE) bottom = SIDE;
    if (right <= x) return;
    for (int row = y; row < bottom; row++) memset(pixels[row] + x, c, right - x);
}

// 从椭圆中心向两端扫描，每行只画一次连续像素，不需要浮点运算。
static inline void oval(int x, int y, int rx, int ry, enum color c)
{
    int w = rx;
    for (int i = 0; i <= ry; i++) {
        while (w*w*ry*ry + i*i*rx*rx > rx*rx*ry*ry) w--;
        box(x - w, y + i, 2*w + 1, 1, c);
        if (i) box(x - w, y - i, 2*w + 1, 1, c);
    }
}

static inline void spark(int x, int y, int r, enum color c)
{
    box(x-r, y, 2*r+1, 1, c);
    box(x, y-r, 1, 2*r+1, c);
    if (r > 2) box(x-1, y-1, 3, 3, c);
    box(x, y, 1, 1, WHITE);
}

static const uint8_t digit_rows[10][7] = {
    {14,17,17,17,17,17,14}, {4,12,4,4,4,4,14},   {14,17,1,6,8,16,31},
    {30,1,1,14,1,1,30},     {2,6,10,18,31,2,2},   {31,16,16,30,1,1,30},
    {14,16,16,30,17,17,14}, {31,1,2,4,8,8,8},     {14,17,17,14,17,17,14},
    {14,17,17,15,1,1,14}
};
