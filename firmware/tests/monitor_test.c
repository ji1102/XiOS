#include <assert.h>
#include <stdio.h>
#include <string.h>
#include "monitor.h"

#define FEED(text, ms) xi_feed(&m, text, sizeof(text) - 1, ms)

int main(int argc, char **argv)
{
    xi_monitor_t m = {0};
    assert(xi_status(&m, 5000) == XI_WAITING);
    FEED("18.0,4", 5000);
    assert(xi_status(&m, 5000) == XI_WAITING);
    FEED("5.0\n", 5010);
    assert(m.cpu == 180 && m.memory == 450 && m.sample_ms == 5010);
    assert(xi_status(&m, 5010) == XI_LIVE);

    FEED("\n85.0\n85.0,\n125.0,45.0\n20.0,100.1\n-1.0,5.0\n", 7010);
    FEED("1.0,2.0,3.0\n1.0,2.0\0\n1.,2.0\n1.0,2.00\n1x0,2.0\n", 7011);
    FEED("100.0,100.0extra9.0,1.0\n", 7012);
    assert(m.cpu == 180 && m.memory == 450 && m.sample_ms == 5010);
    assert(xi_status(&m, 8009) == XI_LIVE);
    assert(xi_status(&m, 8010) == XI_STALE);

    FEED("9.9,6.1\n0.0,44.0\n100.", 9010);
    assert(xi_status(&m, 9010) == XI_LIVE && m.cpu == 0 && m.memory == 440);
    FEED("0,100.0\n", 9020);
    assert(m.cpu == 1000 && m.memory == 1000);
    FEED("1", 9500);
    assert(xi_status(&m, 13000) == XI_STALE);
    FEED("2.0,3.0\n", 13000);
    assert(m.cpu == 20 && m.memory == 30 && xi_status(&m, 13000) == XI_LIVE);

    // 可选地检查电脑端生成的真实消息，逐字节喂给同一份接收代码。
    for (int i = 1; i < argc; ++i) {
        int64_t now = 13000 + i;
        for (const char *p = argv[i]; *p; ++p) {
            xi_feed(&m, p, 1, now);
        }
        FEED("\n", now);
        assert(m.sample_ms == now);
        char line[16];
        snprintf(line, sizeof line, "%u.%u,%u.%u", m.cpu / 10u, m.cpu % 10u,
                 m.memory / 10u, m.memory % 10u);
        assert(strcmp(line, argv[i]) == 0);
        printf("USB frame OK: %s\n", line);
    }
    puts("monitor tests passed");
    return 0;
}
