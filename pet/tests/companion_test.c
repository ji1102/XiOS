#include "control.h"
#include "link.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>

static void tick(control_t *c, int64_t now)
{
    idle_frame_t f = {0};
    control_action(c, now, &f);
}

int main(void)
{
    const int64_t t = 5000000000LL;
    control_t c = {.pet.settings = DEFAULT_SETTINGS};
    tick(&c, t - 125);
    assert(c.pet.cue == QUIET && !c.save_bond);
    control_connected(&c, t);
    tick(&c, t);
    tick(&c, t + 29999);
    assert(c.pet.cue == QUIET);
    tick(&c, t + 30000);
    assert(c.pet.cue == ASK_PAT && c.pet.rev == 0);
    const uint8_t wave[] = {9, 0, 0, 0, 0};
    assert(link_command(&c, t + 30100, wave, sizeof wave) == 200);
    assert(c.pet.cue == GOT_WAVE && c.pet.bond.waves == 1 && c.save_bond);
    assert(link_command(&c, t + 30101, wave, sizeof wave) == 409);
    c.save_bond = false;
    assert(control_command(&c, "{\"cmd\":\"pat\",\"rev\":1}", t + 30200) == 200);
    assert(c.pet.cue == GOT_PAT && !c.pet.bond.pats && !c.save_bond);
    tick(&c, t + 33200);
    assert(c.pet.cue == QUIET);
    tick(&c, c.next_invite - 1);
    assert(c.pet.cue == QUIET);
    tick(&c, c.next_invite);
    assert(c.pet.cue == ASK_WAVE);
    int64_t end = c.invite_until;
    assert(control_command(&c, "{\"cmd\":\"pat\",\"rev\":2}", end) == 200);
    assert(c.pet.bond.pats == 0 && !c.save_bond); // 超时点也不能补领
    tick(&c, c.next_invite);
    assert(c.pet.cue == ASK_WAVE);
    tick(&c, c.invite_until);
    assert(c.pet.cue == QUIET && c.pet.bond.waves == 1);
    int64_t due = c.next_invite;
    tick(&c, due);
    assert(control_command(&c, "{\"cmd\":\"pat\",\"rev\":3}", due + 1) == 200);
    assert(c.save_bond && c.pet.bond.pats == 1 && c.pet.rounds == 0 && c.pet.minutes == 0);
    assert(control_command(&c, "{\"cmd\":\"start\",\"rev\":4}", due + 2) == 200);
    assert(c.pet.cue == QUIET);
    tick(&c, c.next_invite);
    assert(c.pet.cue == QUIET && c.pet.phase == FOCUS);

    control_t restored = {.pet = {.settings = DEFAULT_SETTINGS, .bond = {.waves = 3}}};
    control_connected(&restored, 0);
    tick(&restored, 0);
    tick(&restored, 30000);
    assert(restored.pet.cue == ASK_WAVE);
    restored.pet.settings.sleep = 1;
    tick(&restored, 60000);
    assert(restored.asleep && restored.pet.cue == QUIET);
    tick(&restored, restored.next_invite);
    assert(restored.asleep && restored.pet.cue == QUIET && !restored.save_bond);
    pet_t garden = {.settings = DEFAULT_SETTINGS, .bond = {.legacy = 4}};
    assert(level(affinity(garden.bond)) == 3);
    assert(pet_command(&garden, 0, START));
    assert(advance(&garden, FOCUS_MS, false));
    assert(garden.rounds == 1 && affinity(garden.bond) == 4);
    char json[512];
    int n = control_state(&c, due + 10, json, sizeof json);
    assert(n > 0 && n < (int)sizeof json);
    assert(strstr(json, "\"affinity\":2") && strstr(json, "\"level\":2"));
    uint8_t g[XIZAI_GARDEN_SIZE];
    link_garden(&c, g);
    assert(strstr(json, "\"flowers\":1") && g[3] == 1);
    assert(g[1] == QUIET && g[2] == 2 && g[8] == 2 && g[12] == 1 && g[14] == 1);
    puts("Invitation, preference, expiry, BLE/web, cooldown and sleep OK");
}
