#include "control.h"
#include "cJSON.h"
#include <inttypes.h>
#include <stdio.h>
#include <string.h>

void control_wake(control_t *c, int64_t ms)
{
    c->tool.kind = TOOL_CLEAR;
    c->activity = ms;
    c->asleep = false;
    c->info_until = 0;
}

// 每次上电只需要一次已认证的状态读取。后续轮询不能一直点亮屏幕。
void control_connected(control_t *c, int64_t ms)
{
    if (!c->connection_ready) {
        c->connection_ready = true;
        control_wake(c, ms);
    } else if (!c->show_pairing && c->mode != LINK_JOINING) {
        c->info_until = 0;
    }
}

enum screen_mode control_screen(const control_t *c, int64_t ms)
{
    if (ms < c->ble_until) return SCREEN_CODE;
    if (!c->connection_ready) return SCREEN_WAIT;
    if (ms < c->info_until) return SCREEN_INFO;
    return c->asleep ? SCREEN_OFF : SCREEN_PET;
}

// 只有通过网页 PIN 确认的授权才能换绑。使用一次后立即失效。
bool control_take_rebind(control_t *c, int64_t ms)
{
    if (ms >= c->rebind_until) return false;
    c->rebind_until = 0;
    return true;
}

enum { FIRST_INVITE = 30000, INVITE_WINDOW = 30000, INVITE_GAP = 15 * 60000 };

static bool invited(const control_t *c, int64_t ms)
{
    return (c->pet.cue == ASK_PAT || c->pet.cue == ASK_WAVE) &&
           ms < c->invite_until && control_screen(c, ms) == SCREEN_PET &&
           c->pet.phase == IDLE;
}

// 只在可见的自由活动时间发起。忽略邀请不扣分，也不会延长亮屏时间。
static void social_tick(control_t *c, int64_t ms)
{
    pet_t *p = &c->pet;
    if (p->phase != IDLE || control_screen(c, ms) != SCREEN_PET) {
        p->cue = QUIET;
        // 从恢复可见的第一帧开始算，不把等待连接或息屏的时间算进去。
        if (c->next_invite <= ms + FIRST_INVITE) c->next_invite = 0;
        return;
    }
    if (c->forced) return;
    if (invited(c, ms)) return;
    p->cue = QUIET;
    if (!c->next_invite) c->next_invite = ms + FIRST_INVITE;
    if (ms < c->next_invite) return;
    p->cue = p->bond.waves > p->bond.pats ? ASK_WAVE : ASK_PAT;
    c->invite_until = ms + INVITE_WINDOW;
    c->next_invite = c->invite_until + INVITE_GAP;
}

static void respond(control_t *c, int64_t ms, bool pat)
{
    pet_t *p = &c->pet;
    if (invited(c, ms)) {
        uint16_t *count = pat ? &p->bond.pats : &p->bond.waves;
        if (*count < UINT16_MAX) {
            ++*count;
            c->save_bond = true;
        }
    }
    p->cue = pat ? GOT_PAT : GOT_WAVE;
}

void control_action(control_t *c, int64_t ms, idle_frame_t *frame)
{
    if (c->pet.phase == IDLE && tool_visible(&c->tool, ms)) return;
    if (c->pet.phase != IDLE) {
        c->forced = IDLE_NONE;
        c->asleep = false;
        c->activity = ms;
    }
    if (c->forced != IDLE_NONE) {
        int64_t elapsed = ms - c->animation_start;
        if (elapsed >= 3000) c->forced = IDLE_NONE;
        else *frame = (idle_frame_t){c->forced, (int)(elapsed / 125)};
    }
    if (c->pet.settings.sleep && ms >= c->info_until &&
        ms - c->activity >= c->pet.settings.sleep * 60000) c->asleep = true;
    social_tick(c, ms);
}

static const char *string_arg(cJSON *obj, const char *key)
{
    const char *s = cJSON_GetStringValue(cJSON_GetObjectItemCaseSensitive(obj, key));
    return s ? s : "";
}

static int small_int(cJSON *obj, const char *key)
{
    cJSON *v = cJSON_GetObjectItemCaseSensitive(obj, key);
    if (!cJSON_IsNumber(v) || v->valueint != v->valuedouble ||
        v->valueint < 0 || v->valueint > 100) return -1;
    return v->valueint;
}

static int apply(control_t *c, cJSON *obj, int64_t ms)
{
    pet_t *p = &c->pet;
    const char *cmd = string_arg(obj, "cmd");
    cJSON *ver = cJSON_GetObjectItemCaseSensitive(obj, "rev");
    if (!cJSON_IsNumber(ver) || !*cmd) return 400;
    if (ver->valuedouble != p->rev) return 409;
    if (c->request != NO_CHANGE) return 503;
    static const char *const timer[] = {"start", "pause", "resume", "cancel"};
    for (unsigned i = 0; i < sizeof timer / sizeof timer[0]; ++i) {
        if (strcmp(cmd, timer[i]) == 0) {
            if (!pet_command(p, ms, (enum pet_cmd)i)) return 409;
            control_wake(c, ms);
            c->forced = IDLE_NONE;
            p->cue = QUIET;
            return 200;
        }
    }
    if (!strcmp(cmd, "settings")) {
        if (p->phase != IDLE) return 409;
        settings_t s = {small_int(obj, "focus"), small_int(obj, "rest"),
                        small_int(obj, "brightness"), small_int(obj, "sleep")};
        if (!valid_settings(s)) return 400;
        p->settings = s;
        c->save_settings = true;
    } else if (!strcmp(cmd, "play") || !strcmp(cmd, "pat") || !strcmp(cmd, "hello")) {
        if (p->phase != IDLE) return 409;
        int action = !strcmp(cmd, "pat") ? IDLE_CHEEK :
                     !strcmp(cmd, "hello") ? IDLE_PEEK : small_int(obj, "action");
        if (action < IDLE_YAWN || action > IDLE_CHEEK) return 400;
        if (!strcmp(cmd, "play")) p->cue = QUIET;
        else respond(c, ms, !strcmp(cmd, "pat"));
        c->animation_start = ms;
        c->forced = (idle_action_t)action;
    } else if (!strcmp(cmd, "repair")) {
        if (!c->connection_ready) return 409;
        c->rebind_until = ms + 60000;
    } else if (!strcmp(cmd, "hotspot")) {
        if (c->mode == LINK_AP) return 409;
        c->request = HOTSPOT;
    } else if (!strcmp(cmd, "join")) {
        if (c->mode != LINK_AP) return 403;
        const char *ssid = string_arg(obj, "ssid");
        const char *password = string_arg(obj, "password");
        if (!*ssid || strlen(ssid) > 32 || strlen(password) < 8 || strlen(password) > 63)
            return 400;
        strcpy(c->candidate.ssid, ssid);
        strcpy(c->candidate.password, password);
        c->request = JOIN;
    } else if (!strcmp(cmd, "reconnect") || !strcmp(cmd, "forget")) {
        if (c->mode != LINK_AP) return 403;
        if (!c->saved) return 409;
        c->request = !strcmp(cmd, "forget") ? FORGET : RECONNECT;
    } else if (strcmp(cmd, "wake")) {
        return 400;
    }
    // 让 HTTP 应答先离开当前网络，再由主循环切换模式。
    if (c->request != NO_CHANGE) c->switch_at = ms + 1200;
    control_wake(c, ms);
    ++p->rev;
    return 200;
}

int control_command(control_t *c, const char *json, int64_t ms)
{
    // 协议只接受扁平对象，避免递归解析占用设备任务栈。
    bool quoted = false;
    int depth = 0;
    for (const char *s = json; *s; ++s) {
        if (*s == '\\' && quoted) {
            if (!s[1] || !strncmp(s, "\\u0000", 6)) return 400;
            ++s;
        } else if (*s == '"') quoted = !quoted;
        else if (!quoted && (*s == '[' || (*s == '{' && ++depth > 1))) return 400;
    }
    cJSON *obj = cJSON_ParseWithOpts(json, NULL, true);
    int status = cJSON_IsObject(obj) ? apply(c, obj, ms) : 400;
    cJSON_Delete(obj);
    return status;
}

int control_state(const control_t *c, int64_t ms, char *out, size_t size)
{
    static const char *const phases[] = {"idle", "focus", "break"};
    static const char *const modes[] = {"ap", "joining", "sta"};
    static const char *const cues[] = {"quiet", "askPat", "askWave", "pat", "wave"};
    const pet_t *p = &c->pet;
    settings_t s = p->settings;
    return snprintf(out, size,
        "{\"phase\":\"%s\",\"paused\":%s,\"seconds\":%d,\"rev\":%" PRIu32
        ",\"rounds\":%" PRIu32 ",\"level\":%d,\"minutes\":%" PRIu32
        ",\"affinity\":%" PRIu32 ",\"pats\":%u,\"waves\":%u,\"flowers\":%d,\"cue\":\"%s\""
        ",\"focus\":%u,\"rest\":%u,\"brightness\":%u,\"sleep\":%u,"
        "\"asleep\":%s,\"mode\":\"%s\",\"ip\":\"%s\",\"saved\":%s}",
        phases[p->phase], p->paused_ms ? "true" : "false", (remaining_ms(p, ms)+999)/1000,
        p->rev, p->rounds, level(affinity(p->bond)), p->minutes,
        affinity(p->bond), p->bond.pats, p->bond.waves, blooms(p->bond), cues[p->cue], s.focus, s.rest,
        s.brightness, s.sleep, c->asleep ? "true" : "false",
        modes[c->mode], c->ip, c->saved ? "true" : "false");
}
