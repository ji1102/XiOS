#include "control.h"
#include <assert.h>
#include <inttypes.h>
#include <stdio.h>
#include <string.h>

static int send_cmd(control_t *c, int64_t ms, const char *body)
{
    char json[512];
    snprintf(json, sizeof json, "{\"rev\":%" PRIu32 ",\"cmd\":%s}", c->pet.rev, body);
    return control_command(c, json, ms);
}

int main(void)
{
    control_t c = {.pet.settings = DEFAULT_SETTINGS, .mode = LINK_AP};
    const int64_t ms = 5000000000LL;
    const char *settings = "\"settings\",\"focus\":1,\"rest\":2,\"brightness\":25,\"sleep\":1";
    assert(send_cmd(&c, ms, settings) == 200 && c.save_settings);
    assert(send_cmd(&c, ms, "\"settings\",\"focus\":1.5,\"rest\":5,\"brightness\":10,\"sleep\":0") == 400);
    assert(send_cmd(&c, ms, "\"settings\",\"focus\":0,\"rest\":5,\"brightness\":10,\"sleep\":0") == 400);
    assert(send_cmd(&c, ms, "\"start\"") == 200 && remaining_ms(&c.pet, ms) == 60000);
    assert(control_command(&c, "{\"rev\":1,\"cmd\":\"start\"}", ms) == 409);
    assert(send_cmd(&c, ms, settings) == 409);
    assert(send_cmd(&c, ms, "\"pat\"") == 409);
    assert(send_cmd(&c, ms+1000, "\"pause\"") == 200);
    assert(!advance(&c.pet, ms+200000, true));
    assert(remaining_ms(&c.pet, ms+200000) == 59000);
    assert(send_cmd(&c, ms+200000, "\"resume\"") == 200);
    assert(send_cmd(&c, ms+259000, "\"cancel\"") == 409);
    assert(advance(&c.pet, ms+259000, false));
    assert(c.pet.minutes == 1 && c.pet.rounds == 1 && c.pet.phase == BREAK);
    assert(remaining_ms(&c.pet, ms+259000) == 120000);
    assert(send_cmd(&c, ms+260000, "\"pause\"") == 200);
    assert(send_cmd(&c, ms+261000, "\"cancel\"") == 200);
    assert(send_cmd(&c, ms+262000, "\"start\"") == 200);
    assert(send_cmd(&c, ms+263000, "\"cancel\"") == 200);
    assert(c.pet.minutes == 1 && c.pet.rounds == 1);
    idle_frame_t frame = {0};
    control_action(&c, ms+323000, &frame);
    assert(c.asleep);
    assert(send_cmd(&c, ms+323001, "\"wake\"") == 200 && !c.asleep);
    assert(send_cmd(&c, ms+324000, "\"play\",\"action\":5") == 200);
    control_action(&c, ms+324125, &frame);
    assert(frame.action == IDLE_CHEEK && frame.step == 1);
    assert(send_cmd(&c, ms+324130, "\"play\",\"action\":6") == 400);
    assert(send_cmd(&c, ms+324150, "\"start\"") == 200 && !c.forced);
    assert(send_cmd(&c, ms+324160, "\"reconnect\"") == 409);
    assert(send_cmd(&c, ms+324170, "\"join\",\"ssid\":\"DEMO\",\"password\":\"short\"") == 400);
    assert(send_cmd(&c, ms+324180, "\"join\",\"ssid\":\"DEMO\",\"password\":\"testonly\"") == 200);
    assert(c.request == JOIN && c.switch_at == ms+325380);
    char out[512];
    int len = control_state(&c, ms+324180, out, sizeof out);
    assert(len > 0 && len < (int)sizeof out && !strstr(out, "testonly") && !strstr(out, "DEMO"));
    assert(send_cmd(&c, ms+324190, "\"cancel\"") == 503);
    c.mode = LINK_STA;
    c.request = NO_CHANGE;
    assert(send_cmd(&c, ms+325400, "\"join\",\"ssid\":\"DEMO\",\"password\":\"testonly\"") == 403);
    assert(send_cmd(&c, ms+325500, "\"forget\"") == 403);
    assert(send_cmd(&c, ms+325600, "\"hotspot\"") == 200);
    assert(advance(&c.pet, ms+385000, false) && c.pet.rounds == 2);
    assert(control_command(&c, "{\"cmd\": {}}", ms+386000) == 400);
    assert(control_command(&c, "{\"cmd\":\"start\\u0000\"}", ms+386000) == 400);
    puts("Timer, revision, settings, interactions and network command tests OK");
}
