#include "idle.h"
#include <assert.h>
#include <stdio.h>

int main(void) {
    idle_t s0, s1;
    idle_init(&s0, 0u);
    idle_init(&s1, 1234567u);

    // 1. 首次进入待机：3~6秒触发
    idle_frame_t f = idle_tick(&s0, 1000, true);
    assert(f.action == IDLE_NONE);
    assert(s0.next_ms >= 4000 && s0.next_ms <= 7000);

    // 2. 五类全覆盖 + 跨轮不连续重复 + 间隔8~18秒
    int seen[6] = {0};
    idle_action_t prev = IDLE_NONE;
    int64_t t = 1000;
    for (int round = 0; round < 10; ++round) {
        int round_seen[6] = {0};
        for (int k = 0; k < 5; ++k) {
            while (1) {
                t += 50;
                f = idle_tick(&s1, t, true);
                if (f.action != IDLE_NONE) {
                    break;
                }
            }
            assert(f.step == 0);
            assert(f.action >= IDLE_YAWN && f.action <= IDLE_CHEEK);
            assert(f.action != prev);
            prev = f.action;
            seen[f.action]++;
            round_seen[f.action]++;
            // 播放到第23帧
            f = idle_tick(&s1, t + 2999, true);
            assert(f.action == prev && f.step == 23);
            // 3000ms 结束，进入8~18秒间隔
            t += 3000;
            f = idle_tick(&s1, t, true);
            assert(f.action == IDLE_NONE);
            assert(s1.next_ms >= t + 8000 && s1.next_ms <= t + 18000);
        }
        for (int a = IDLE_YAWN; a <= IDLE_CHEEK; ++a) {
            assert(round_seen[a] == 1);
        }
    }
    for (int a = IDLE_YAWN; a <= IDLE_CHEEK; ++a) {
        assert(seen[a] == 10);
    }

    // 3. 非待机立即取消，重回待机重新等待
    t = s1.next_ms;
    f = idle_tick(&s1, t, true);
    assert(f.action != IDLE_NONE);
    f = idle_tick(&s1, t + 500, false);
    assert(f.action == IDLE_NONE);
    f = idle_tick(&s1, t + 600, true);
    assert(f.action == IDLE_NONE);
    assert(s1.next_ms >= t + 3600 && s1.next_ms <= t + 6600);

    // 4. 大时间跳转不补播
    t = s1.next_ms;
    f = idle_tick(&s1, t, true);
    assert(f.action != IDLE_NONE);
    f = idle_tick(&s1, t + 100000, true);
    assert(f.action == IDLE_NONE);

    idle_t s2;
    idle_init(&s2, 42u);
    int64_t t2 = 0xFFFFFFF0LL;
    assert(idle_tick(&s2, t2, true).action == IDLE_NONE);
    idle_action_t fifth = IDLE_NONE;
    for (int i = 0; i < 5; ++i) {
        t2 = s2.next_ms;
        idle_frame_t fi = idle_tick(&s2, t2, true);
        assert(fi.action != IDLE_NONE);
        fifth = fi.action;
        if (i < 4) {
            t2 += 3000;
            assert(idle_tick(&s2, t2, true).action == IDLE_NONE);
        }
    }
    assert(idle_tick(&s2, t2 + 500, false).action == IDLE_NONE);
    assert(idle_tick(&s2, t2 + 600, true).action == IDLE_NONE);
    t2 = s2.next_ms;
    assert(t2 > 0xFFFFFFFFLL);
    idle_frame_t sixth = idle_tick(&s2, t2, true);
    assert(sixth.action != IDLE_NONE && sixth.action != fifth);

    puts("ALL IDLE TESTS PASSED");
    return 0;
}
