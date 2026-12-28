#include "tool.h"
#include "draw.h"
#include "tool_text.h"
#include <inttypes.h>
#include <stdio.h>

// 字模存放在只读区，与花园共用一个 120 × 120 色号画布。
static int length(const uint16_t *s)
{
    int n = 0;
    while (s[n]) n++;
    return n;
}

static void words(int cx, int y, const uint16_t *s, int n, int scale, enum color c)
{
    int width = n > 7 ? 15 : 16;
    int x = cx - width*n*scale/2;
    for (int i = 0; i < n; i++) {
        const uint16_t *bitmap = glyphs[s[i]-1];
        for (int row = 0; row < 16; row++)
            for (int col = 0; col < width; col++)
                if (bitmap[row] & (1u << col))
                    box(x+col*scale, y+row*scale, scale, scale, c);
        x += width*scale;
    }
}

static void label(int cx, int y, const uint16_t *s, enum color c)
{
    words(cx,y,s,length(s),1,c);
}

static void number(int cx, int cy, int32_t value, int scale, enum color color)
{
    char buf[12];
    int n = snprintf(buf,sizeof buf,"%" PRId32,value);
    int w = 6*n-1;
    int x = cx - (w*scale > 112 ? 56 : w*scale/2);
    int y = cy - 7*scale/2;
    for (int i = 0; i < n; i++) {
        for (int r = 0; r < 7; r++) {
            int bits = buf[i] == '-' ? (r == 3 ? 31 : 0) : digit_rows[buf[i]-'0'][r];
            for (int j = 0; j < 5; j++) {
                if (!(bits & (16 >> j))) continue;
                int a = i*6+j;
                int left = w*scale > 112 ? a*112/w : a*scale;
                int right = w*scale > 112 ? (a+1)*112/w : (a+1)*scale;
                box(x+left,y+r*scale,right-left,scale,color);
            }
        }
    }
}

static void peek(int tick)
{
    int y = 114 + (tick/4 % 2);
    oval(60,y,20,17,INK);
    oval(60,y,19,16,PEACH);
    oval(60,y-1,18,15,CREAM);
    oval(56,y-19,5,2,AMBER);
    oval(64,y-20,5,3,GOLD);
    box(59,y-19,2,4,GOLD);
    for (int s = -1; s < 2; s += 2) {
        int x = 60+s*8;
        oval(x,y-3,2,3,INK);
        box(x-1,y-5,2,2,WHITE);
        oval(60+s*13,y+1,3,1,PINK);
        oval(60+s*20,y+5,5,5,PEACH);
        oval(60+s*20,y+4,4,4,CREAM);
    }
    box(58,y+1,5,1,BROWN);
    box(57,y,1,1,BROWN);
    box(63,y,1,1,BROWN);
}

static void coin(int heads, int tick)
{
    static const int flip[] = {18,4,14,25,6,21};
    int rx = tick < 6 ? flip[tick] : 29;
    int y = tick < 6 ? 52 + (tick-3)*(tick-3) : 54;
    enum color rim = heads ? AMBER : TEAL, face = heads ? GOLD : MINT;
    label(60,6,kinds[TOOL_COIN],PEACH);
    oval(60,y+3,rx+1,30,SHADOW);
    oval(60,y+2,rx,29,rim);
    oval(60,y,rx,29,heads ? LIGHT : WHITE);
    oval(60,y,rx-2,26,face);
    if (tick >= 6) {
        oval(60,y,23,23,rim);
        oval(60,y+1,22,22,face);
        words(60,y-16,faces[heads],1,2,heads ? BROWN : INK);
        spark(83,34,4,WHITE);
    }
}

static void die(int x, int y, int value)
{
    box(x-11,y-9,23,21,PEACH);
    box(x-9,y-11,19,25,APRICOT);
    box(x-9,y-11,19,23,CREAM);
    box(x-11,y-9,23,19,CREAM);
    int ink = value == 4 || value == 1 ? ROSE : DUSK;
    if (value & 1) oval(x,y,value == 1 ? 4 : 2,value == 1 ? 4 : 2,ink);
    for (int s = -1; s <= 1; s += 2) {
        if (value >= 2) oval(x+s*6,y-s*6,2,2,ink);
        if (value >= 4) oval(x+s*6,y+s*6,2,2,ink);
        if (value == 6) oval(x+s*6,y,2,2,ink);
    }
}

static void dice(const uint8_t *p, int tick)
{
    int n = p[0], total = 0;
    for (int i = 0; i < n; i++) {
        int row = i / 3;
        int count = n - row*3;
        if (count > 3) count = 3;
        int x = 60 + (2*(i%3)-count+1)*16;
        int y = n <= 3 ? 57 : 42 + row*32;
        die(x, y - (tick < 4 ? (tick+i)%3*3 : 0), p[1+i]);
        total += p[1+i];
    }
    label(42,7,kinds[TOOL_DICE],PEACH);
    number(78,15,total,2,LIGHT);
}

static void answer(int page)
{
    label(48,6,kinds[TOOL_BOOK],MINT);
    number(98,14,page+1,1,CREAM);
    const uint16_t *s = answers[page];
    int n = length(s);
    int rows = (n+5)/6;
    int y = 61 - rows*10;
    box(16,27,88,1,CLOUD);
    spark(60,27,2,GOLD);
    for (int i = rows; i; i--) {
        int count = (n+i-1)/i;
        words(60,y,s,count,1,CREAM);
        n -= count;
        s += count;
        y += 20;
    }
}

static void lot(int id)
{
    int n = length(luck[id]);
    label(49,6,grades[id],PEACH);
    number(90,14,id+1,1,PEACH);
    box(15,28,90,1,CLOUD);
    words(60,31,luck[id],n,2,LIGHT);
    label(60,70,titles[id],CREAM);
}

static void cup(int bits, int tick)
{
    label(60,6,kinds[TOOL_CUP],PEACH);
    for (int i = 0; i < 2; i++) {
        int a = (bits >> i) & 1;
        int x = i ? 81 : 39, y = tick < 4 ? 44 - (tick+i)%3*4 : 44;
        int fill = a ? GOLD : MINT;
        oval(x,y+2,15,20,a ? AMBER : TEAL);
        oval(x,y,15,20,fill);
        box(i ? x-16 : x,y-20,16,41,fill);
        label(x,y-8,sides[a],INK);
    }
    label(60,72,cups[bits],LIGHT);
}

static void hex(const uint8_t *p, int ms)
{
    int n = p[0], first = 0, changed = 0;
    for (int i = 0; i < n; i++) {
        int v = p[i+1];
        if (v >= 2) first |= 1 << i;
        if (v == 0 || v == 2) changed |= 1 << i;
    }
    bool swap = n == 6 && changed != first && ms >= 4000;
    int mask = swap ? changed : first;
    label(60,5,hex_labels[n < 6 ? 0 : swap ? 2 : 1],swap ? MINT : PEACH);
    for (int i = 0; i < 6; i++) {
        int y = 79-i*10;
        if (i >= n) {
            for (int x = 30; x < 92; x += 6) box(x,y+2,3,1,CLOUD);
            continue;
        }
        bool moving = ((first ^ changed) >> i) & 1;
        enum color c = moving ? GOLD : swap ? MINT : CREAM;
        if ((mask >> i) & 1) box(30,y,60,5,c);
        else { box(30,y,25,5,c); box(65,y,25,5,c); }
        if (moving) oval(98,y+2,2,2,GOLD);
    }
    if (n == 6) label(60,95,hexagrams[mask],LIGHT);
    else {
        label(45,95,lines[p[n]],MINT);
        number(81,103,n,2,LIGHT);
    }
}

static void day(const uint8_t *p, int ms)
{
    int group = ms >= 6000, a = p[0] >> 4, n = group ? (p[0]&15) : a;
    label(60,4,days[group],group ? PINK : MINT);
    box(15,23,90,1,CLOUD);
    for (int i = 0; i < n; i++)
        label(60,28+(5-n)*9+i*18,group ? skip[p[1+a+i]] : good[p[1+i]],CREAM);
}

void tool_scene(const tool_t *t, int64_t now)
{
    int ms = (int)(now - t->start), tick = ms/125;
    const uint8_t *p = t->data;
    memset(pixels,NIGHT,sizeof pixels);
    for (int i = 0; i < 2; i++) {
        if (!i || (t->kind != TOOL_BOOK && t->kind != TOOL_LOT)) spark(i ? 107 : 10,15,2,LILAC);
        if (t->kind != TOOL_DAY) {
            spark(i ? 99 : 21,102,i == (tick/4)%2 ? 3 : 2,GOLD);
            if (t->kind <= TOOL_COIN || t->kind == TOOL_CUP)
                spark(i ? 107 : 13,i ? 68 : 46,2,MINT);
        }
    }
    if (t->kind != TOOL_DAY && t->kind != TOOL_HEX) peek(tick);
    switch (t->kind) {
        case TOOL_COIN: coin(p[0],tick); break;
        case TOOL_NUMBER: {
            uint32_t raw = 0;
            for (int i = 0; i < 4; i++) raw |= (uint32_t)p[i] << (i*8);
            int32_t v = (int32_t)raw;
            int scale = v >= -99 && v <= 999 ? 6 : v >= -9999 && v <= 99999 ? 3 : 2;
            label(60,6,kinds[TOOL_NUMBER],MINT);
            number(60,tick < 3 ? 52+tick*2 : 56,v,scale,LIGHT);
            break;
        }
        case TOOL_DICE: dice(p,tick); break;
        case TOOL_BOOK: answer(p[0]); break;
        case TOOL_LOT: lot(p[0]); break;
        case TOOL_CUP: cup(p[0],tick); break;
        case TOOL_HEX: hex(p,ms); break;
        case TOOL_DAY: day(p,ms); break;
        default: break;
    }
}
