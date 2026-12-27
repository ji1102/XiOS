#include "pet.h"
#include <string.h>

// 逻辑画布只存色号。上屏时把每个点放大为 2×2，再转换成 RGB565。
uint8_t pixels[SIDE][SIDE];
enum color {
    NIGHT, DUSK, HAZE, CLOUD, SHADOW, INK, BROWN,
    WHITE, CREAM, PEACH, APRICOT, PINK, ROSE,
    AMBER, GOLD, LIGHT, MINT, TEAL, BLUE, LILAC
};
const uint32_t palette[] = {
    0x191932, 0x242143, 0x35305c, 0x50477c, 0x100f25, 0x271c32, 0x723b37,
    0xffffff, 0xfff6e5, 0xffdfb7, 0xebac83, 0xff8982, 0xf25355,
    0xf58032, 0xffbd28, 0xffef80, 0x87f5d0, 0x259991, 0x304678, 0xbeb8f6
};
const int palette_size = sizeof palette / sizeof palette[0];

static void box(int x, int y, int w, int h, enum color c)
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
static void oval(int x, int y, int rx, int ry, enum color c)
{
    int w = rx;
    for (int i = 0; i <= ry; i++) {
        while (w*w*ry*ry + i*i*rx*rx > rx*rx*ry*ry) w--;
        box(x - w, y + i, 2*w + 1, 1, c);
        if (i) box(x - w, y - i, 2*w + 1, 1, c);
    }
}

static void spark(int x, int y, int r, enum color c)
{
    box(x-r, y, 2*r+1, 1, c);
    box(x, y-r, 1, 2*r+1, c);
    if (r > 2) box(x-1, y-1, 3, 3, c);
    box(x, y, 1, 1, WHITE);
}

static void sky(int lv, int beat, int jump)
{
    memset(pixels, NIGHT, sizeof pixels);
    box(0, 32, SIDE, 56, DUSK);
    box(0, 55, SIDE, 33, HAZE);
    oval(5, 74, 20, 12, CLOUD);
    oval(26, 78, 14, 10, CLOUD);
    oval(115, 68, 15, 11, CLOUD);
    oval(98, 75, 14, 10, CLOUD);
    box(0, 75, SIDE, 13, CLOUD);
    oval(60, 85, 69, 9, HAZE);
    box(0, 85, SIDE, 35, NIGHT);
    oval(60, 81, 29-jump, 3, DUSK);
    oval(60, 80, 19-jump, 2, SHADOW);
    static const uint8_t dots[][2] = {
        {7,36},{26,9},{33,30},{11,55},{85,13},{111,23},{94,39},{114,48}
    };
    for (unsigned i = 0; i < sizeof dots / sizeof dots[0]; i++) {
        box(dots[i][0], dots[i][1], 1, 1, LILAC);
    }
    spark(15, 20, 2, CLOUD);
    spark(102, 11, 2, CLOUD);
    if (lv >= 3) {
        spark(23, 28, 3 + beat, LIGHT);
        spark(106, 23, 4 - beat, GOLD);
    }
}

// 第一次专注让光点长出斜芽。第十二轮绽成三束晨光。
static void sprout(int y, int lv, int beat)
{
    if (lv >= 4) {
        for (int i = 0; i < 3; i++) {
            int x = 60 + (i-1)*10;
            int tip = y - (i == 1 ? 14 : 10);
            for (int j = 0; j < 8; j++) {
                box(x-2 + (1-i)*j/2, tip+j, 5, y-tip-j+2, AMBER);
                box(x-1 + (1-i)*j/2, tip+j, 3, 1, GOLD);
            }
            oval(x, tip, 3, 3, GOLD);
            oval(x-1, tip-1, 1, 1, LIGHT);
        }
        box(52, y-5, 17, 6, GOLD);
        box(53, y-5, 15, 1, LIGHT);
        oval(60, y-3, 3, 3, ROSE);
        box(59, y-5, 2, 2, PINK);
    } else if (lv >= 2) {
        oval(55, y-6, 6, 3, AMBER);
        oval(53, y-8, 5, 3, GOLD);
        box(49, y-11, 5, 2, LIGHT);
        box(58, y-5, 4, 6, AMBER);
        for (int i = 0; i < 9; i++) {
            int w = i < 4 ? 3+i : 11-i;
            box(60+i-w, y-2-i, 2*w, 3, AMBER);
            box(60+i-w, y-3-i, 2*w, 2, GOLD);
        }
        box(68, y-14, 5, 4, GOLD);
        box(63, y-10, 5, 2, LIGHT);
        box(66, y-12, 3, 2, LIGHT);
    } else {
        oval(60, y-6, 6+beat, 6+beat, HAZE);
        oval(60, y-6, 4, 4, AMBER);
        oval(60, y-7, 3, 3, GOLD);
        box(58, y-9, 3, 2, LIGHT);
    }
    if (beat) spark(lv == 1 ? 67 : 78, y-12, 2, LIGHT);
}

static void wing(int side, int y)
{
    for (int i = 2; i >= 0; i--) {
        int x = 60 + side*(40 - 3*i);
        int top = y + 11 + i*10;
        for (int j = 0; j < 7; j++) {
            int cx = x + side*(8-j*2);
            oval(cx, top+j, 5, 5, AMBER);
            oval(cx, top+j-2, 5, 4, GOLD);
            oval(cx, top+j-4, 4, 2, LIGHT);
        }
    }
}

static void body(int y, bool nap)
{
    // 每一行的半宽决定水滴轮廓，打盹时压低、摊开。
    static const uint8_t width[] = {
        4, 8, 11, 14, 17, 19, 21, 23, 24, 25, 26, 27, 28,
        28, 29, 29, 29, 29, 28, 27, 26, 24, 21, 17, 11
    };
    int h = nap ? 42 : 50;
    for (int i = 0; i < h; i++) {
        int w = width[i*25/h] + (nap ? 3 : 0);
        box(60-w, y+i, 2*w+1, 1, INK);
        if (i < 2 || i >= h-2) continue;
        int inner = width[(i-2)*25/(h-4)] - 2 + (nap ? 3 : 0);
        box(60-inner, y+i, 2*inner+1, 1, i < h-5 ? PEACH : APRICOT);
        if (i < h-8) {
            int shade = i < h/2 ? 2 : 3 + (i-h/2)/3;
            box(60-inner, y+i, 2*inner+1-shade, 1, CREAM);
        }
    }
    oval(52, y+10, 4, 2, WHITE);
    oval(46, y+13, 2, 1, WHITE);
}

enum pose { WAITING, READING, JUMPING, NAPPING };

static void face(int y, enum pose pose, int lv, bool blink)
{
    for (int s = -1; s <= 1; s += 2) {
        int x = 60 + s*13;
        if (lv >= 3) {
            oval(x+s*5, y+8, 5, 3, PINK);
            box(x+s*5-2, y+7, 2, 2, PEACH);
            box(x+s*5+1, y+7, 1, 2, PEACH);
        }
        if (pose == JUMPING || pose == NAPPING || blink) {
            int d = pose == JUMPING ? -3 : 2;
            box(x-5, y+1, 11, 3, INK);
            box(x-3, y+1+d, 7, 3, INK);
        } else {
            int h = pose == READING ? 5 : 7;
            oval(x, y, 5, h, INK);
            box(x-4, y-h+2, 9, 2*h-3, INK);
            box(x-2, y-h+2, 4, 4, WHITE);
            box(x+1, y+h-3, 2, 2, CLOUD);
        }
    }
    if (pose == JUMPING) {
        oval(60, y+7, 5, 5, INK);
        oval(60, y+9, 3, 2, PINK);
    } else if (pose == NAPPING) {
        oval(60, y+7, 2, 2, BROWN);
    } else {
        box(55, y+4, 3, 3, INK);
        box(63, y+4, 3, 3, INK);
        box(57, y+6, 7, 2, INK);
    }
}

static void book(int y)
{
    for (int s = -1; s <= 1; s += 2) {
        for (int i = 0; i < 15; i++) {
            int x = 60 + s*i, top = y - i/4;
            box(x, top, 1, 15, INK);
            if (i > 0 && i < 14) {
                box(x, top+1, 1, 12, TEAL);
                box(x, top+1, 1, 2, WHITE);
                box(x, top+3, 1, 2, MINT);
            }
        }
    }
    box(64, y+2, 3, 7, GOLD);
    box(64, y+8, 3, 1, AMBER);
}

static void character(int y, int lv, enum pose pose, int beat, bool blink)
{
    bool nap = pose == NAPPING;
    bool jump = pose == JUMPING;
    bool read = pose == READING;
    sprout(y, lv, beat);
    for (int s = -1; s <= 1; s += 2) {
        int foot = 60 + s*14;
        int bottom = y + (nap ? 38 : 48);
        oval(foot, bottom, 9, 6, INK);
        oval(foot, bottom, 7, 4, APRICOT);
        oval(foot-1, bottom-1, 5, 3, PEACH);
        if (lv == 5) wing(s, y + (nap ? 4 : beat));
    }
    body(y, nap);
    face(y + (nap ? 20 : read ? 25 : 24), pose, lv, blink);
    if (read) book(y+37);
    for (int s = -1; s <= 1; s += 2) {
        int x = 60 + s*(jump ? 27 : read ? 16 : nap ? 13 : 19);
        int arm = y + (jump ? 27 : read ? 41 : nap ? 34 : 38);
        oval(x, arm, 6, 5, jump ? INK : APRICOT);
        oval(x, arm-1, 5, 4, jump ? CREAM : PEACH);
        oval(x-1, arm-2, 4, 3, CREAM);
    }
}

// 绘制带可选深色轮廓的爪子
static void idle_paw(int x, int y, bool outline) {
    if (outline) {
        oval(x, y, 7, 6, INK);
    }
    oval(x, y, 6, 5, APRICOT);
    oval(x, y - 1, 5, 4, PEACH);
    oval(x - 1, y - 2, 4, 3, CREAM);
}

// 绘制脚底、翅膀、身体与腮红等基础图层
static void idle_base(int y, int lv, int beat) {
    sprout(y, lv, beat);
    for (int s = -1; s <= 1; s += 2) {
        oval(60 + s * 14, y + 48, 9, 6, INK);
        oval(60 + s * 14, y + 48, 7, 4, APRICOT);
        oval(60 + s * 14 - 1, y + 47, 5, 3, PEACH);
    }
    if (lv == 5) {
        wing(-1, y + beat);
        wing(1, y + beat);
    }
    body(y, false);
    if (lv >= 3) {
        for (int s = -1; s <= 1; s += 2) {
            oval(60 + s * 18, y + 32, 5, 3, PINK);
        }
    }
}

// 标准单眼、笑眼与上翘微笑嘴
static void idle_eye_open(int cx, int cy) {
    oval(cx, cy, 5, 7, INK);
    box(cx - 4, cy - 5, 9, 11, INK);
    box(cx - 2, cy - 5, 4, 4, WHITE);
    box(cx + 1, cy + 4, 2, 2, CLOUD);
}

static void idle_eye_happy(int cx, int cy) {
    box(cx - 4, cy - 1, 8, 2, INK);
    box(cx - 3, cy - 2, 6, 2, INK);
}

static void idle_smile(int cx, int cy) {
    box(cx - 3, cy, 6, 2, INK);
    box(cx - 4, cy - 1, 2, 2, INK);
    box(cx + 2, cy - 1, 2, 2, INK);
}

static void idle_character(int y, int lv, int beat, idle_frame_t f) {
    if (f.action == IDLE_NONE || f.step <= 0 || f.step >= 23) {
        character(y, lv, WAITING, beat, false);
        return;
    }
    int t = f.step;
    int p = (t <= 6) ? t : (t >= 18 ? 23 - t : 6);

    if (f.action == IDLE_YAWN) {
        idle_base(y, lv, beat);
        for (int s = -1; s <= 1; s += 2) {
            if (p < 3) {
                idle_eye_open(60 + s * 13, y + 24);
            } else {
                box(60 + s * 13 - 4, y + 24, 8, 2, INK);
            }
        }
        int mr = 1 + (p * 4) / 6;
        oval(60, y + 31, mr, mr + 1, INK);
        if (mr >= 3) {
            oval(60, y + 32, mr - 1, mr - 2, ROSE);
        }
        idle_paw(60 - 19, y + 38, false);
        idle_paw(60 + 19 - (p * 10) / 6, y + 38 - (p * 5) / 6, true);
        if (t >= 6 && t <= 18) {
            int b = t - 6;
            oval(74 + b / 2, y + 34 - b / 3, 2, 2, LIGHT);
        }
    } else if (f.action == IDLE_STRETCH) {
        int dy = -(p * 3) / 6;
        idle_base(y + dy, lv, beat);
        for (int s = -1; s <= 1; s += 2) {
            idle_eye_happy(60 + s * 13, y + dy + 24);
            idle_paw(60 + s * (19 + (p * 2) / 6), y + dy + 38 - (p * 30) / 6, true);
        }
        idle_smile(60, y + dy + 30);
        if (t >= 5 && t <= 18) {
            spark(32, y + dy + 10, 3, GOLD);
            spark(88, y + dy + 10, 3, LIGHT);
        }
    } else if (f.action == IDLE_LOOK) {
        int dx = 0;
        if (t <= 9) {
            dx = (t < 3) ? -t : (t <= 6 ? -3 : -(9 - t));
        } else if (t >= 14) {
            dx = (t < 17) ? (t - 14) : (t <= 20 ? 3 : (23 - t));
        }
        idle_base(y, lv, beat);
        for (int s = -1; s <= 1; s += 2) {
            idle_eye_open(60 + s * 13 + dx, y + 24);
            idle_paw(60 + s * 19, y + 38, false);
        }
        idle_smile(60 + dx, y + 30);
    } else if (f.action == IDLE_PEEK) {
        idle_base(y, lv, beat);
        int open_r = (t >= 10 && t <= 15) ? 2 : ((t == 8 || t == 9 || t == 16 || t == 17) ? 1 : 0);
        box(60 - 17, y + 24, 8, 2, INK);
        if (open_r > 0) {
            idle_eye_open(60 + 13, y + 24);
            if (open_r == 2) {
                spark(60 + 19, y + 15, 2, GOLD);
            }
        } else {
            box(60 + 9, y + 24, 8, 2, INK);
        }
        idle_smile(60, y + 31);
        int py_l = y + 38 - (p * 13) / 6;
        int py_r = py_l + open_r * 4;
        idle_paw(60 - 19 + (p * 7) / 6, py_l, true);
        idle_paw(60 + 19 - (p * 7) / 6, py_r, true);
    } else if (f.action == IDLE_CHEEK) {
        static const int dx[6] = {0, 2, 2, 0, -2, -2};
        static const int dy[6] = {-2, -1, 1, 2, 1, -1};
        idle_base(y, lv, beat);
        idle_eye_open(47, y + 24);
        if (p > 0) {
            idle_eye_happy(73, y + 24);
        } else {
            idle_eye_open(73, y + 24);
        }
        idle_smile(60, y + 30);
        idle_paw(41, y + 38, true);
        if (p == 6) {
            int k = t % 6;
            idle_paw(79 + dx[k], y + 32 + dy[k], true);
        } else {
            idle_paw(79, y + 38 - p, true);
        }
    }
}

static void heart(int x, int y)
{
    oval(x-3, y-2, 3, 3, ROSE);
    oval(x+3, y-2, 3, 3, ROSE);
    for (int i = 0; i <= 5; ++i) box(x-5+i, y+i, 11-2*i, 1, ROSE);
    box(x-4, y-4, 3, 2, PINK);
    box(x-4, y-3, 1, 1, WHITE);
}

// 花园只看回应次数。未开花时也有小芽，不需要先完成专注。
static void garden(bond_t bond, int beat)
{
    const int total = (int)bond.pats + bond.waves;
    static const int milestones[] = {1, 3, 7, 15, 30};
    static const int xs[] = {60, 39, 81, 18, 102};
    static const int ys[] = {93, 98, 98, 94, 94};
    oval(5, 112, 48, 20, DUSK);
    oval(118, 111, 45, 19, DUSK);
    oval(60, 119, 72, 18, HAZE);
    oval(60, 120, 71, 14, DUSK);
    for (int i = 0; i < 5; i++) {
        int x = xs[i], y = ys[i];
        bool open = total >= milestones[i];
        box(x-1, y+3, 3, 108-y, TEAL);
        oval(x-3, y+8, 3, 1, TEAL);
        oval(x+3, y+6, 3, 1, MINT);
        if (open) {
            enum color petal = i == 0 ? GOLD : (i < 3 ? PINK : LILAC);
            for (int d = -1; d <= 1; d += 2) {
                oval(x+3*d, y, 2, 2, petal);
                oval(x, y+3*d, 2, 2, petal);
            }
            oval(x, y, 2, 2, LIGHT);
            if (beat == (i&1)) spark(x+6, y-4, 1, WHITE);
        } else {
            oval(x, y+2, 2, 3, TEAL);
            box(x-1, y, 2, 3, MINT);
        }
        oval(x, 111, 5, 1, NIGHT);
    }
}

static void social_scene(enum social_cue cue, int beat, int step)
{
    if (cue == ASK_PAT || cue == ASK_WAVE) {
        int y = 16 - beat;
        oval(85, y+12, 2, 2, WHITE);
        oval(90, y+9, 3, 3, WHITE);
        oval(99, y, 13, 11, WHITE);
        if (cue == ASK_PAT) heart(99, y);
        else {
            oval(99, y, 6, 6, AMBER);
            spark(99, y, 8, GOLD);
        }
    } else if (cue == GOT_PAT || cue == GOT_WAVE) {
        for (int i = 0; i < 3; ++i) {
            int age = step - 5*i;
            if (age < 0 || age > 13) continue;
            int x = i == 1 ? 19+age/3 : 101-age/3;
            int y = 53-3*age;
            if (cue == GOT_PAT) heart(x, y);
            else spark(x, y, 4 + age%3, LIGHT);
        }
    }
}

static void digit(int x, int n)
{
    static const uint8_t rows[10][7] = {
        {14,17,17,17,17,17,14}, {4,12,4,4,4,4,14},   {14,17,1,6,8,16,31},
        {30,1,1,14,1,1,30},     {2,6,10,18,31,2,2},   {31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14}, {31,1,2,4,8,8,8},     {14,17,17,14,17,17,14},
        {14,17,17,15,1,1,14}
    };
    for (int i = 0; i < 7; i++) {
        for (int j = 0; j < 5; j++) {
            if (rows[n][i] & (16 >> j)) box(x+j*2, 91+i*2, 3, 3, CREAM);
        }
    }
}

static void clock_face(const pet_t *p, int left)
{
    int t = (left+999)/1000;
    enum color accent = p->phase == BREAK ? LILAC : MINT;
    digit(30, t/600);
    digit(44, t/60%10);
    digit(66, t%60/10);
    digit(80, t%10);
    box(59, 94, 3, 3, accent);
    box(59, 100, 3, 3, accent);
    int total = duration_ms(p);
    box(21, 112, 79, 2, HAZE);
    box(21, 112, 79*left/total, 2, accent);
    if (p->paused_ms) {
        box(13, 94, 3, 10, GOLD);
        box(18, 94, 3, 10, GOLD);
    }
}

void scene(const pet_t *p, int64_t ms, idle_frame_t idle_f)
{
    int lv = level(affinity(p->bond));
    int beat = (ms/750)%2;
    int left = remaining_ms(p, ms);
    int jump = 0, y = 27 + beat;
    enum pose pose = WAITING;
    if (p->phase == FOCUS) {
        pose = READING;
        y = 28;
    } else if (p->phase == BREAK && !p->paused_ms && duration_ms(p)-left < CELEBRATE_MS) {
        static const int height[] = {0, 3, 5, 6, 5, 3, 0, 0};
        jump = height[((duration_ms(p)-left)/125)%8];
        y = 27-jump;
        pose = JUMPING;
    } else if (p->phase == BREAK) {
        pose = NAPPING;
        y = 36+beat;
    }
    sky(lv, beat, jump);
    if (pose == WAITING && idle_f.action != IDLE_NONE && idle_f.step > 0 && idle_f.step < 23) {
        idle_character(y, lv, beat, idle_f);
    } else {
        character(y, lv, pose, beat, ms % 4200 >= 4000);
    }
    if (pose == JUMPING) {
        spark(13, 37-jump, 4, GOLD);
        spark(102, 65-jump, 4, LIGHT);
        spark(35, 20+beat, 3, GOLD);
    } else if (pose == NAPPING) {
        for (int i = 0; i < 2; i++) {
            int x = 84 + i*10;
            int top = 34-i*10-2*beat;
            box(x, top, 7, 2, LILAC);
            for (int j = 1; j < 6; j++) box(x+5-j, top+j, 3, 2, LILAC);
            box(x-1, top+6, 8, 2, LILAC);
        }
    }
    if (p->phase == IDLE) {
        garden(p->bond, beat);
        social_scene(p->cue, beat, idle_f.step);
    } else {
        clock_face(p, left);
    }
}
