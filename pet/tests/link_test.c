#include "link.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>

static int command(control_t *c, int64_t now, uint8_t op, const uint8_t *args, size_t size)
{
    uint8_t out[20], buf[9] = {op};
    link_status(c, now, out);
    memcpy(buf+1, out+4, 4);
    if (size) memcpy(buf+5, args, size);
    return link_command(c, now, buf, 5+size);
}

static void test_garden(void)
{
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS, .rev = 0xfedcba98,
                           .rounds = 300, .bond = {.legacy = 30}, .cue = ASK_PAT}};
    uint8_t g[XIZAI_GARDEN_SIZE], before[XIZAI_FRAME_SIZE], after[XIZAI_FRAME_SIZE];
    link_status(&c, 0, before);
    link_garden(&c, g);
    // 迁移保留外形，尚未回应时一朵花也没有。读取不改变连接状态或存档。
    assert(sizeof g == 16 && !memcmp(g, (uint8_t[]){
        1,1,5,0,152,186,220,254,30,0,0,0,0,0,0,0}, 16));
    assert(!c.connection_ready && !c.save_bond);
    const unsigned milestones[] = {1, 3, 7, 15, 30};
    for (unsigned i = 0; i < 5; ++i) {
        c.pet.bond.pats = milestones[i] - 1;
        link_garden(&c, g);
        assert(g[3] == i);
        ++c.pet.bond.pats;
        link_garden(&c, g);
        assert(g[3] == i + 1);
    }
    c.pet.cue = GOT_WAVE;
    c.pet.bond = (bond_t){.pats = UINT16_MAX, .waves = 0x102};
    link_garden(&c, g);
    assert(!memcmp(g, (uint8_t[]){
        1,4,5,5,152,186,220,254,1,1,1,0,255,255,2,1}, 16));
    link_status(&c, 0, after);
    assert(sizeof after == 20 && !memcmp(before, after, sizeof before));
}

int main(void)
{
    test_garden();
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS, .rev = 0xfedcba98,
                          .rounds = 3, .minutes = 75}};
    uint8_t s[20], start[] = {1,0x98,0xba,0xdc,0xfe};
    link_status(&c, 0, s);
    assert(!memcmp(s, (uint8_t[]){1,0,220,5,152,186,220,254,3,0,0,0,75,0,0,0,25,5,80,0},20));
    assert(link_command(&c, 0, start, 4) == 400);
    assert(link_command(&c, 0, start, 5) == 200);
    assert(link_command(&c, 0, start, 5) == 409);
    assert(command(&c, 10000, 2, NULL, 0) == 200);
    link_status(&c, 40000, s);
    assert(s[1] == 5 && s[2]+256*s[3] == 1490);
    assert(command(&c, 41000, 3, NULL, 0) == 200);
    assert(command(&c, 42000, 4, NULL, 0) == 200);
    assert(command(&c, 43000, 5, (uint8_t[]){3}, 1) == 200);
    assert(command(&c, 44000, 6, (uint8_t[]){1,2,100,5}, 4) == 200);
    assert(command(&c, 44000, 6, (uint8_t[]){0,2,100,5}, 4) == 400);
    for (int i=7; i<=9; ++i) assert(command(&c, 45000, i, NULL, 0) == 200);
    assert(command(&c, 46000, 10, NULL, 0) == 400);
    assert(command(&c, 47000, 1, NULL, 0) == 200);
    assert(advance(&c.pet, 107000, false));
    link_status(&c, 107000, s);
    assert(s[1] == 2 && s[8] == 4 && s[12] == 76 && s[16] == 1);
    puts("BLE v1 status, garden, commands, revision and timer OK");
}
