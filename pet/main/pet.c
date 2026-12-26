#include "pet.h"

int level(uint32_t n)
{
    return 1 + (n >= 1) + (n >= 4) + (n >= 12) + (n >= 30);
}

int remaining_ms(const pet_t *p, int64_t ms)
{
    if (p->phase == IDLE) return FOCUS_MS;
    if (ms >= p->end_ms) return 0;
    int duration = p->phase == FOCUS ? FOCUS_MS : BREAK_MS;
    int64_t left = p->end_ms - ms;
    return left < duration ? (int)left : duration;
}

// 返回 true 只表示本次新增一轮。用截止时刻计时，慢一帧也不会拉长休息。
bool advance(pet_t *p, int64_t ms, bool press)
{
    bool earned = false;
    if (p->phase == FOCUS && ms >= p->end_ms) {
        if (p->rounds < UINT32_MAX) {
            ++p->rounds;
            earned = true;
        }
        p->phase = BREAK;
        p->end_ms += BREAK_MS;
    }
    if (p->phase == BREAK && ms >= p->end_ms) {
        p->phase = IDLE;
        p->end_ms = 0;
    }
    if (press && p->phase == IDLE) {
        p->phase = FOCUS;
        p->end_ms = ms + FOCUS_MS;
    }
    return earned;
}
