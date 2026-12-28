// 在电脑上用实际板端代码收包、绘图，按需回传 RGB 画布。
#include "link.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
#ifdef _WIN32
#include <io.h>
#include <fcntl.h>
#endif

static void guards(void)
{
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS, .rev = 7}};
    uint8_t b[16] = {1,7,0,0,0,TOOL_COIN,1};
    assert(link_tool(&c,0,b,16) == 503); // 等待连接
    control_connected(&c,0);
    c.ble_until = 10;
    c.info_until = 20;
    assert(link_tool(&c,1,b,16) == 503 && link_tool(&c,11,b,16) == 503);
    c.request = JOIN;
    assert(link_tool(&c,21,b,16) == 503);
    c.request = NO_CHANGE;
    c.mode = LINK_JOINING;
    assert(link_tool(&c,21,b,16) == 503);
    c.mode = LINK_AP;
    c.pet.phase = BREAK;
    assert(link_tool(&c,22,b,16) == 409);
    c.pet.phase = FOCUS;
    assert(link_tool(&c,23,b,16) == 409);
    c.pet.phase = IDLE;
    c.asleep = true;
    for (unsigned i = 0; i < 16; i++) assert(link_tool(&c,24,b,i) == 400);
    assert(link_tool(&c,24,b,17) == 400 && c.asleep);
    assert(link_command(&c,24,b,16) == 400);
    assert(link_tool(&c,25,b,16) == 200 && !c.asleep);
    assert(tool_visible(&c.tool,8024) && !tool_visible(&c.tool,8025));
    control_wake(&c,100);
    assert(!tool_visible(&c.tool,101));
    assert(link_tool(&c,102,b,16) == 200);
    assert(link_command(&c,103,(uint8_t[]){1,7,0,0,0},5) == 200);
    assert(c.pet.phase == FOCUS && !tool_visible(&c.tool,104));
}

int main(void)
{
#ifdef _WIN32
    _setmode(_fileno(stdout),_O_BINARY);
#endif
    guards();
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS, .rev = 0xfedcba98u, .bond = {1,3,4}}};
    control_connected(&c,0);
    int expected, time;
    while (scanf("%d %d",&expected,&time) == 2) {
        uint8_t b[16];
        for (int i = 0; i < 16; i++) {
            unsigned value;
            if (scanf("%u",&value) != 1 || value > 255) return 2;
            b[i] = value;
        }
        uint8_t before[20], after[20], garden[16], updated[16];
        link_status(&c,100,before);
        link_garden(&c,garden);
        tool_t prev = c.tool;
        int rc = link_tool(&c,100,b,sizeof b);
        assert(rc == expected);
        link_status(&c,100,after);
        link_garden(&c,updated);
        assert(!memcmp(before,after,20) && !memcmp(garden,updated,16));
        assert(!c.save_settings && !c.save_bond);
        if (rc != 200) {
            assert(c.tool.kind == prev.kind && !memcmp(c.tool.data,prev.data,10));
            continue;
        }
        assert(c.tool.kind == b[5]);
        if (b[5] == TOOL_CLEAR) continue;
        assert(!memcmp(c.tool.data,b+6,10));
        int end = c.tool.kind == TOOL_DAY ? 12100 : 8100;
        assert(tool_visible(&c.tool,end-1) && !tool_visible(&c.tool,end));
        tool_scene(&c.tool,100+(time < 0 ? 1200 : time));
        for (int y = 0; y < SIDE; y++) for (int x = 0; x < SIDE; x++) {
            int index = pixels[y][x];
            assert(index < palette_size);
            if (time >= 0) {
                uint32_t rgb = palette[index];
                putchar((rgb>>16)&255);
                putchar((rgb>>8)&255);
                putchar(rgb&255);
            }
        }
        if (time >= 0) fflush(stdout);
    }
    return 0;
}
