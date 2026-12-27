#include "link.h"
#include <inttypes.h>
#include <stdio.h>

static void put32(uint8_t *p, uint32_t v)
{
    for (unsigned i = 0; i < 4; ++i) p[i] = v >> (8*i);
}

void link_status(const control_t *c, int64_t now, uint8_t out[XIZAI_FRAME_SIZE])
{
    const pet_t *p = &c->pet;
    uint16_t seconds = (remaining_ms(p, now) + 999)/1000;
    out[0] = 1;
    out[1] = p->phase | (p->paused_ms ? 4 : 0) | (c->asleep ? 8 : 0);
    out[2] = seconds;
    out[3] = seconds >> 8;
    put32(out+4, p->rev);
    put32(out+8, p->rounds);
    put32(out+12, p->minutes);
    out[16] = p->settings.focus;
    out[17] = p->settings.rest;
    out[18] = p->settings.brightness;
    out[19] = p->settings.sleep;
}

// 独立只读特征。rev 和状态帧相同，手机可以识别两次读取之间发生的操作。
void link_garden(const control_t *c, uint8_t out[XIZAI_GARDEN_SIZE])
{
    const pet_t *p = &c->pet;
    uint32_t bond = affinity(p->bond);
    out[0] = 1;
    out[1] = p->cue;
    out[2] = level(bond);
    out[3] = blooms(p->bond);
    put32(out+4, p->rev);
    put32(out+8, bond);
    out[12] = p->bond.pats;
    out[13] = p->bond.pats >> 8;
    out[14] = p->bond.waves;
    out[15] = p->bond.waves >> 8;
}

// 两种入口共用相同的校验与计时逻辑。蓝牙不传输路由器或网页凭据。
int link_command(control_t *c, int64_t now, const uint8_t *in, size_t n)
{
    static const char *const cmd[] = {
        "", "start", "pause", "resume", "cancel", "play", "settings", "wake", "pat", "hello"
    };
    if (n < 5 || !in[0] || in[0] >= sizeof cmd / sizeof cmd[0]) return 400;
    if (n != (in[0] == 5 ? 6 : in[0] == 6 ? 9 : 5)) return 400;
    uint32_t rev = 0;
    for (unsigned i = 0; i < 4; ++i) rev |= (uint32_t)in[1+i] << (8*i);
    char args[88] = {0}, json[160];
    if (in[0] == 5) snprintf(args, sizeof args, ",\"action\":%u", in[5]);
    if (in[0] == 6)
        snprintf(args, sizeof args, ",\"focus\":%u,\"rest\":%u,\"brightness\":%u,\"sleep\":%u",
                 in[5], in[6], in[7], in[8]);
    snprintf(json, sizeof json, "{\"cmd\":\"%s\",\"rev\":%" PRIu32 "%s}", cmd[in[0]], rev, args);
    return control_command(c, json, now);
}
