#pragma once

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

typedef enum { XI_WAITING, XI_LIVE, XI_STALE } xi_status_t;

typedef struct {
    // 单位为 0.1%，例如 125 代表 12.5%。
    uint16_t cpu;
    uint16_t memory;
    bool has_sample;
    int64_t sample_ms;
    int64_t last_chunk_ms;
    char line[sizeof("100.0,100.0") - 1];
    size_t used;
} xi_monitor_t;

// 从全零状态开始。一次 USB 读取可能只有半行，也可能包含多行。
void xi_feed(xi_monitor_t *m, const char *data, size_t size, int64_t now_ms);
xi_status_t xi_status(const xi_monitor_t *m, int64_t now_ms);
