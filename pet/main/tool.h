#pragma once
#include <stdint.h>
#include <stdbool.h>

// 仅作短时显示。编号来自手机端的固定词表，不保存用户内容。
enum tool_kind {
    TOOL_CLEAR, TOOL_COIN, TOOL_NUMBER, TOOL_DICE, TOOL_BOOK,
    TOOL_LOT, TOOL_CUP, TOOL_HEX, TOOL_DAY
};
enum { XIZAI_TOOL_SIZE = 16, TOOL_DATA_SIZE = 10 };
typedef struct {
    int64_t start;
    uint8_t kind, data[TOOL_DATA_SIZE];
} tool_t;

static inline bool tool_visible(const tool_t *t, int64_t now)
{
    int duration = t->kind == TOOL_DAY ? 12000 : 8000;
    return t->kind != TOOL_CLEAR && now >= t->start && now - t->start < duration;
}

void tool_scene(const tool_t *tool, int64_t now);
