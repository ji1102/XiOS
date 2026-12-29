#include "link.h"
#include <inttypes.h>
#include <stdio.h>
#include <string.h>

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

static bool valid_list(const uint8_t *values, int count, int limit)
{
    for (int i = 0; i < count; i++) {
        if (values[i] >= limit) return false;
        for (int j = 0; j < i; j++) if (values[i] == values[j]) return false;
    }
    return true;
}

static bool valid_result(uint8_t kind, const uint8_t *p)
{
    int used = 1;
    switch (kind) {
        case TOOL_CLEAR: used = 0; break;
        case TOOL_COIN: if (p[0] > 1) return false; break;
        case TOOL_NUMBER: used = 4; break;
        case TOOL_DICE:
        case TOOL_HEX:
            if (!p[0] || p[0] > 6) return false;
            used += p[0];
            for (int i = 1; i < used; ++i) {
                if (kind == TOOL_DICE ? p[i] < 1 || p[i] > 6 : p[i] > 3) return false;
            }
            break;
        case TOOL_BOOK: if (p[0] >= 200) return false; break;
        case TOOL_LOT: if (p[0] >= 60) return false; break;
        case TOOL_CUP: if (p[0] > 3) return false; break;
        case TOOL_DAY: {
            int good = p[0] >> 4, skip = p[0] & 15;
            if (good < 4 || good > 5 || skip < 3 || skip > 4) return false;
            if (!valid_list(p+1, good, 44) || !valid_list(p+1+good, skip, 40)) return false;
            used += good + skip;
            break;
        }
        default: return false;
    }
    for (int i = used; i < TOOL_DATA_SIZE; ++i) if (p[i]) return false;
    return true;
}

// 同一个可选写特征，格式 2 为可丢弃的手机画面，不是一次成长或计时命令。
static int mirror_update(control_t *c, int64_t now, const uint8_t *p)
{
    // 0 留给旧版，1..1440 表示手机当地时间 00:00..23:59。
    unsigned minute_code = p[11] | ((unsigned)p[12] << 8);
    if (p[1] >= 6 || p[2] > 3 || p[3] > 1 || p[8] > 5 || p[9] >= 11 ||
        p[10] > 1 || minute_code > 1440 || (!minute_code && p[13]) ||
        p[13] >= 60 || p[14] || p[15]) return 400;
    if (!c->connection_ready) return 503;
    uint32_t close = 0;
    for (int i=0; i<4; i++) close |= (uint32_t)p[4+i] << (8*i);
    if (p[10] && c->pet.phase == IDLE && !c->request && c->mode != LINK_JOINING &&
        (control_screen(c,now) == SCREEN_PET || control_screen(c,now) == SCREEN_OFF))
        control_wake(c,now);
    c->mirror = (mirror_t){.since=now,.active=true,.spirit=p[1],.adult=p[2],
        .timed=minute_code != 0, .local_second=minute_code ? (minute_code-1)*60 + p[13] : 0,
        .sleeping=p[3],.close=close,.flowers=p[8],.pose=p[9]};
    return 200;
}

int link_tool(control_t *c, int64_t now, const uint8_t *in, size_t n)
{
    if (n == XIZAI_TOOL_SIZE && in[0] == 2) return mirror_update(c, now, in);
    if (n != XIZAI_TOOL_SIZE || in[0] != 1 || !valid_result(in[5],in+6)) return 400;
    uint32_t rev = 0;
    for (int i = 0; i < 4; i++) rev |= (uint32_t)in[1+i] << (8*i);
    if (c->pet.rev != rev || c->pet.phase != IDLE) return 409;
    enum screen_mode screen = control_screen(c,now);
    if (c->request != NO_CHANGE || c->mode == LINK_JOINING ||
        (screen != SCREEN_PET && screen != SCREEN_OFF)) return 503;
    if (in[5] == TOOL_CLEAR) {
        c->tool.kind = TOOL_CLEAR;
        return 200;
    }
    // 临时展示不改变计时版本、养成进度、保存标志或配对信息。
    control_wake(c,now);
    c->tool.start = now;
    c->tool.kind = in[5];
    memcpy(c->tool.data,in+6,TOOL_DATA_SIZE);
    return 200;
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
