#pragma once
#include <stdbool.h>
#include <stdint.h>

// 精灵待机动作类型
typedef enum {
    IDLE_NONE = 0,
    IDLE_YAWN,
    IDLE_STRETCH,
    IDLE_LOOK,
    IDLE_PEEK,
    IDLE_CHEEK
} idle_action_t;

// 当前渲染帧描述（3秒 8fps，共24帧：0..23）
typedef struct {
    idle_action_t action;
    int step;
} idle_frame_t;

// 待机动作调度器状态（先调用 idle_init，无全局可变状态）
typedef struct {
    uint32_t rng;
    int64_t next_ms;
    int64_t start_ms;
    idle_action_t cur;
    idle_action_t last;
    idle_action_t bag[5];
    uint8_t idx;
    bool prev_waiting;
} idle_t;

void idle_init(idle_t *s, uint32_t seed);
idle_frame_t idle_tick(idle_t *s, int64_t ms, bool waiting);
