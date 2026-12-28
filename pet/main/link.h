#pragma once
#include "control.h"

// 20 字节可直接放入默认 ATT MTU 的有效载荷，整数均为小端。
enum { XIZAI_FRAME_SIZE = 20, XIZAI_GARDEN_SIZE = 16 };
void link_status(const control_t *c, int64_t now, uint8_t out[XIZAI_FRAME_SIZE]);
void link_garden(const control_t *c, uint8_t out[XIZAI_GARDEN_SIZE]);
int link_tool(control_t *c, int64_t now, const uint8_t *in, size_t n);
int link_command(control_t *c, int64_t now, const uint8_t *in, size_t n);
