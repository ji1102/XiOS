#include "pet.h"

int level(uint32_t n)
{
    return 1 + (n >= 1) + (n >= 4) + (n >= 12) + (n >= 30);
}

// 迁移来的亲密度只保留外形。方屏、网页与蓝牙共用同一份开花规则。
int blooms(bond_t bond)
{
    uint32_t n = (uint32_t)bond.pats + bond.waves;
    return (n >= 1) + (n >= 3) + (n >= 7) + (n >= 15) + (n >= 30);
}

bool valid_settings(settings_t s)
{
    return s.focus >= 1 && s.focus <= 90 && s.rest >= 1 && s.rest <= 30 &&
           s.brightness >= 10 && s.brightness <= 100 && s.sleep <= 60;
}

int duration_ms(const pet_t *p)
{
    if (p->phase == BREAK) return p->settings.rest ? p->settings.rest * 60000 : BREAK_MS;
    return p->settings.focus ? p->settings.focus * 60000 : FOCUS_MS;
}

int remaining_ms(const pet_t *p, int64_t ms)
{
    if (p->phase == IDLE) return duration_ms(p);
    if (p->paused_ms) return p->paused_ms;
    if (ms >= p->end_ms) return 0;
    int duration = duration_ms(p);
    int64_t left = p->end_ms - ms;
    return left < duration ? (int)left : duration;
}

// 暂停时冻结剩余时间。到达截止时刻后优先由主循环结算，避免网页取消吞掉奖励。
bool pet_command(pet_t *p, int64_t ms, enum pet_cmd cmd)
{
    if (p->phase != IDLE && !remaining_ms(p, ms)) return false;
    if (cmd == START && p->phase == IDLE) {
        p->phase = FOCUS;
        p->end_ms = ms + duration_ms(p);
    } else if (cmd == PAUSE && p->phase != IDLE && !p->paused_ms) {
        p->paused_ms = remaining_ms(p, ms);
    } else if (cmd == RESUME && p->paused_ms) {
        p->end_ms = ms + p->paused_ms;
        p->paused_ms = 0;
    } else if (cmd == CANCEL && p->phase != IDLE) {
        p->phase = IDLE;
        p->paused_ms = 0;
        p->end_ms = 0;
    } else {
        return false;
    }
    ++p->rev;
    return true;
}

// 返回 true 只表示本次新增一轮。用截止时刻计时，慢一帧也不会拉长休息。
bool advance(pet_t *p, int64_t ms, bool press)
{
    bool earned = false;
    if (p->paused_ms) return false;
    if (p->phase == FOCUS && ms >= p->end_ms) {
        if (p->rounds < UINT32_MAX) {
            ++p->rounds;
            uint32_t minutes = duration_ms(p) / 60000;
            p->minutes = p->minutes > UINT32_MAX - minutes ? UINT32_MAX : p->minutes + minutes;
            earned = true;
        }
        p->phase = BREAK;
        p->end_ms += duration_ms(p);
        ++p->rev;
    }
    if (p->phase == BREAK && ms >= p->end_ms) {
        p->phase = IDLE;
        p->end_ms = 0;
        ++p->rev;
    }
    if (press) pet_command(p, ms, START);
    return earned;
}
