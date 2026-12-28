#include "mirror.h"
#include "draw.h"

static unsigned u16(const uint8_t *p) { return p[0] | (p[1]<<8); }

// 七张表由 MakeSpirits.kt 一起生成。屏幕只解码所需帧，不在 RAM 解开整个图集。
static void render(const uint8_t *atlas, int index)
{
    const uint8_t *tables[7];
    for (int i = 0; i < 7; i++) {
        const uint8_t *offset = atlas + 4*i;
        tables[i] = atlas + (u16(offset) | (u16(offset+2)<<16));
    }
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
    int64_t ticks = now > m->since ? (now-m->since)/125 : 0;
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
