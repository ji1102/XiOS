#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "idle.h"

enum phase { IDLE, FOCUS, BREAK };
enum pet_cmd { START, PAUSE, RESUME, CANCEL };
// 只有回应主动邀请才会增加亲密记录，和专注光露各自独立。
typedef struct { uint16_t pats, waves, legacy; } bond_t;
static inline uint32_t affinity(bond_t b) { return (uint32_t)b.pats + b.waves + b.legacy; }
enum social_cue { QUIET, ASK_PAT, ASK_WAVE, GOT_PAT, GOT_WAVE };
typedef struct {
    uint8_t focus, rest, brightness, sleep;
} settings_t;
#define DEFAULT_SETTINGS ((settings_t){25, 5, 80, 0})
enum {
    FOCUS_MS = 25 * 60 * 1000,
    BREAK_MS = 5 * 60 * 1000,
    CELEBRATE_MS = 2000,
    SIDE = 120,
};

typedef struct {
    uint32_t rounds;
    enum phase phase;
    int64_t end_ms;
    int paused_ms;
    uint32_t minutes;
    uint32_t rev;
    settings_t settings;
    bond_t bond;
    enum social_cue cue;
} pet_t;

int level(uint32_t affinity_count);
int blooms(bond_t bond);
bool advance(pet_t *p, int64_t ms, bool press);
int remaining_ms(const pet_t *p, int64_t ms);
int duration_ms(const pet_t *p);
bool pet_command(pet_t *p, int64_t ms, enum pet_cmd cmd);
bool valid_settings(settings_t settings);
void scene(const pet_t *p, int64_t ms, idle_frame_t idle_f);
extern uint8_t pixels[SIDE][SIDE];
extern const uint32_t palette[];
extern const int palette_size;
