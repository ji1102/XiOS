#include "mirror.h"
#include "draw.h"

static unsigned u16(const uint8_t *p) { return p[0] | (p[1]<<8); }

static const uint8_t *table(const uint8_t *atlas, int i)
{
    const uint8_t *offset = atlas + 4*i;
    return atlas + (u16(offset) | (u16(offset+2)<<16));
}

// 与 Daylight.kt 相同。只在换景时改背景色表，前景和下方进度栏的色号保持不变。
static void daylight(const uint8_t *sky, int minute)
{
    static const int start[] = {5*60, 8*60, 17*60, 19*60};
    enum { FADE = 15 };
    int next = 0;
    while (next < 4 && minute >= start[next]) next++;
    int blend = next < 4 ? minute - (start[next]-FADE) : 0;
    if (blend < 0) blend = 0;
    int phase = (next+3)%4;
    // 与像素缓冲一样，仅渲染循环持有并写入此色表。
    static int last = -1;
    int key = phase*FADE + blend;
    if (last == key) return;
    last = key;
    int count = *sky++;
    for (int i=0; i<count; i++, sky+=12) {
        const uint8_t *a = sky + 3*phase;
        const uint8_t *b = sky + 3*(next%4);
        uint32_t rgb = 0;
        for (int k=0; k<3; k++) {
            rgb = (rgb<<8) | ((a[k]*(FADE-blend) + b[k]*blend + FADE/2)/FADE);
        }
        palette[LILAC+1+i] = rgb;
    }
}

// 前七张表为共享图集，第八张存每个背景色号的四组 RGB。每次仅解码当前帧。
static void render(const uint8_t *atlas, int index)
{
    const uint8_t *tables[7];
    for (int i = 0; i < 7; i++) tables[i] = table(atlas,i);
    const uint8_t *frame = tables[1] + 10*u16(tables[0]+index*2);
    for (int b = 0; b < 5; b++) {
        const uint8_t *band = tables[2] + 10*u16(frame+2*b);
        for (int i = 0; i < 5; i++) {
            const uint8_t *row = tables[3] + 6*u16(band+2*i);
            for (int j = 0; j < 3; j++) {
                const uint8_t *group = tables[4] + 10*u16(row+2*j);
                for (int t = 0; t < 5; t++) {
                    const uint8_t *tile = tables[5] + 8*u16(group+2*t);
                    for (int y = 0; y < 4; y++) {
                        const uint8_t *src = tables[6] + 8*u16(tile+2*y);
                        uint8_t *dst = &pixels[b*20+i*4+y][j*40+t*8];
                        for (int x = 0; x < 8; x++) dst[x] = src[x] + LILAC + 1;
                    }
                }
            }
        }
    }
}

static void progress(const mirror_t *m)
{
    box(0,100,SIDE,20,NIGHT);
    oval(5,108,3,3,PINK);
    oval(10,108,3,3,PINK);
    for (int j = 0; j < 5; j++) box(3+j,110+j,10-j*2,1,PINK);
    uint32_t n = m->close;
    int scale = n < 1000 ? 2 : 1;
    int stride = n >= 100000000 ? 5 : 6;
    int digits = 1;
    for (uint32_t t=n; t>=10; t/=10) digits++;
    for (int i=digits-1; i>=0; i--,n/=10) {
        int x = 16 + i*stride*scale;
        for (int r=0; r<7; r++) for (int c=0; c<5; c++)
            if (digit_rows[n%10][r] & (16>>c))
                box(x+c*scale,110-7*scale/2+r*scale,scale,scale,CREAM);
    }
    for (int i=0; i<5; i++) {
        int x = 70+11*i;
        box(x,110,1,7,TEAL);
        oval(x-2,114,2,1,MINT);
        if (i < m->flowers) {
            for (int s=-1; s<=1; s+=2) {
                oval(x+s*2,108,2,2,i%2 ? PINK : GOLD);
                oval(x,108+s*2,2,2,i%2 ? PINK : GOLD);
            }
            box(x-1,107,3,3,LIGHT);
        } else oval(x,110,2,3,TEAL);
    }
}

void mirror_scene(const mirror_t *m, const pet_t *p, int64_t now, const uint8_t *atlas)
{
    int64_t elapsed = now > m->since ? now-m->since : 0;
    int64_t ticks = elapsed/125;
    int minute = m->timed ? ((m->local_second + elapsed/1000) % 86400)/60 : 0;
    daylight(table(atlas,7),minute);
    int pose = ticks < 24 ? m->pose : m->sleeping ? 3 : 0;
    int step = ticks%24;
    int index = ((m->spirit*4+m->adult)*11+pose)*24+step;
    render(atlas,index);
    if (p->phase == IDLE) {
        progress(m);
        social_scene(p->cue,(now/750)%2,step);
    } else {
        box(0,85,SIDE,35,NIGHT);
        clock_face(p,remaining_ms(p,now));
    }
}
