#include "pet.h"
#include <assert.h>
#include <stdio.h>

int main(void)
{
    pet_t p = {0};
    int64_t now = 5000000000LL;  // 超过 32 位毫秒计数范围
    for (int i = 0; i <= 30; i++) {
        int expected = i == 0 ? 1 : i < 4 ? 2 : i < 12 ? 3 : i < 30 ? 4 : 5;
        assert(level(p.rounds) == expected);
        assert(p.phase == IDLE && remaining_ms(&p, now) == FOCUS_MS);
        assert(!advance(&p, now, true) && p.phase == FOCUS);
        now += FOCUS_MS;
        assert(!advance(&p, now-1, true) && remaining_ms(&p, now-1) == 1);
        assert(advance(&p, now, true) && p.phase == BREAK);
        assert(!advance(&p, now, true) && p.rounds == (uint32_t)i+1);
        assert(remaining_ms(&p, now) == BREAK_MS);
        now += BREAK_MS;
        assert(!advance(&p, now-1, true) && p.phase == BREAK);
        assert(!advance(&p, now, false) && p.phase == IDLE);
    }
    // 重启只带回已完成的轮数。一次迟到跨过两个截止时刻也只奖励一轮。
    pet_t restored = {.rounds = p.rounds};
    assert(!advance(&restored, 0, true));
    assert(advance(&restored, FOCUS_MS + BREAK_MS + 50, false));
    assert(restored.phase == IDLE && restored.rounds == 32);
    assert(level(UINT32_MAX) == 5);
    puts("31 cycles, growth, late tick and restored count OK");
}
