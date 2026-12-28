#pragma once
#include "pet.h"

// 手机画面只在这次加密连接中存在，不改写板端独立存档。
typedef struct {
    int64_t since;
    uint32_t close;
    uint8_t spirit, adult, flowers, pose;
    bool sleeping, active;
} mirror_t;

void mirror_scene(const mirror_t *m, const pet_t *pet, int64_t now, const uint8_t *atlas);
