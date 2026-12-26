#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "idle.h"

enum phase { IDLE, FOCUS, BREAK };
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
} pet_t;

int level(uint32_t rounds);
bool advance(pet_t *p, int64_t ms, bool press);
int remaining_ms(const pet_t *p, int64_t ms);
void scene(const pet_t *p, int64_t ms, idle_frame_t idle_f);
extern uint8_t pixels[SIDE][SIDE];
extern const uint32_t palette[];
extern const int palette_size;
