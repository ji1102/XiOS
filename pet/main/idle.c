#include "idle.h"

// xorshift32 伪随机数，任意种子（含0）均安全
static uint32_t next_u32(idle_t *s) {
    uint32_t x = s->rng;
    if (x == 0u) {
        x = 0x9E3779B9u;
    }
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    s->rng = x;
    return x;
}

static int64_t rand_range(idle_t *s, int64_t lo, int64_t hi) {
    uint32_t span = (uint32_t)(hi - lo + 1);
    return lo + (int64_t)(next_u32(s) % span);
}

// 洗牌5个动作，保证跨轮首尾不连续重复
static void refill_bag(idle_t *s) {
    idle_action_t tmp[5] = {
        IDLE_YAWN, IDLE_STRETCH, IDLE_LOOK, IDLE_PEEK, IDLE_CHEEK
    };
    for (int i = 4; i > 0; --i) {
        int j = (int)(next_u32(s) % (uint32_t)(i + 1));
        idle_action_t t = tmp[i];
        tmp[i] = tmp[j];
        tmp[j] = t;
    }
    if (s->last != IDLE_NONE && tmp[0] == s->last) {
        int k = 1 + (int)(next_u32(s) % 4u);
        idle_action_t t = tmp[0];
        tmp[0] = tmp[k];
        tmp[k] = t;
    }
    for (int i = 0; i < 5; ++i) {
        s->bag[i] = tmp[i];
    }
    s->idx = 0;
}

void idle_init(idle_t *s, uint32_t seed) {
    *s = (idle_t){0};
    s->rng = seed ^ 0x9E3779B9u;
    if (s->rng == 0u) {
        s->rng = 1u;
    }
    s->next_ms = 0;
    s->start_ms = 0;
    s->cur = IDLE_NONE;
    s->last = IDLE_NONE;
    s->idx = 5;
    s->prev_waiting = false;
}

idle_frame_t idle_tick(idle_t *s, int64_t ms, bool waiting) {
    idle_frame_t out = { IDLE_NONE, 0 };
    if (!waiting) {
        s->cur = IDLE_NONE;
        s->prev_waiting = false;
        return out;
    }
    if (!s->prev_waiting) {
        s->prev_waiting = true;
        s->cur = IDLE_NONE;
        s->next_ms = ms + rand_range(s, 3000, 6000);
        return out;
    }
    if (s->cur != IDLE_NONE) {
        int64_t elapsed = ms - s->start_ms;
        if (elapsed < 0) {
            elapsed = 0;
        }
        if (elapsed >= 3000) {
            s->cur = IDLE_NONE;
            s->next_ms = ms + rand_range(s, 8000, 18000);
            return out;
        }
        out.action = s->cur;
        out.step = (int)(elapsed / 125);
        return out;
    }
    if (ms >= s->next_ms) {
        if (s->idx >= 5) {
            refill_bag(s);
        }
        s->cur = s->bag[s->idx++];
        s->last = s->cur;
        s->start_ms = ms;
        out.action = s->cur;
        out.step = 0;
    }
    return out;
}
