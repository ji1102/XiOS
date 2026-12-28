// 通过标准输入输出与 Kotlin 客户端交换十六进制帧，不需要蓝牙硬件。
#include "link.h"
#include <stdio.h>

int main(void)
{
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS, .rev = 0xfedcba98,
                          .rounds = 3, .minutes = 75}};
    int rc = 200;
    control_connected(&c, 0);
    long long ms = 0;
    for (;;) {
        uint8_t state[20], cmd[9];
        idle_frame_t frame = {0};
        control_action(&c, ms, &frame);
        link_status(&c, ms, state);
        printf("%d ", rc);
        for (unsigned i = 0; i < sizeof state; ++i) printf("%02x", (unsigned)state[i]);
        // 动作和帧号仅供本机测试断言，不改变 20 字节的蓝牙状态包。
        uint8_t garden[XIZAI_GARDEN_SIZE];
        link_garden(&c, garden);
        printf(" %d %d ", (int)frame.action, frame.step);
        for (unsigned i = 0; i < sizeof garden; ++i) printf("%02x", (unsigned)garden[i]);
        putchar('\n');
        fflush(stdout);
        unsigned n;
        if (scanf("%lld %u", &ms, &n) != 2) return 0;
        if (n > sizeof cmd) return 1;
        for (unsigned i = 0; i < n; ++i) {
            unsigned byte;
            if (scanf("%2x", &byte) != 1) return 1;
            cmd[i] = (uint8_t)byte;
        }
        advance(&c.pet, ms, false);
        // 测试管道长度 0 表示在给定时刻读状态，不发送控制指令。
        rc = n ? link_command(&c, ms, cmd, n) : 200;
    }
}
