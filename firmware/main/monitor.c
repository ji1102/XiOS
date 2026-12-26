#include "monitor.h"

// 只接收 1 到 3 位整数和 1 位小数，避免把多余字符当作合法读数。
static bool percent(const char *s, size_t len, uint16_t *out)
{
    if (len < 3 || len > 5 || s[len - 2] != '.') {
        return false;
    }
    unsigned value = 0;
    for (size_t i = 0; i < len; ++i) {
        if (i == len - 2) {
            continue;
        }
        if (s[i] < '0' || s[i] > '9') {
            return false;
        }
        value = 10 * value + (s[i] - '0');
    }
    if (value > 1000) {
        return false;
    }
    *out = (uint16_t)value;
    return true;
}

static void accept_line(xi_monitor_t *m, int64_t now_ms)
{
    size_t comma = 0;
    while (comma < m->used && m->line[comma] != ',') {
        ++comma;
    }
    uint16_t cpu, memory;
    if (comma < m->used && percent(m->line, comma, &cpu) &&
        percent(m->line + comma + 1, m->used - comma - 1, &memory)) {
        m->cpu = cpu;
        m->memory = memory;
        m->sample_ms = now_ms;
        m->has_sample = true;
    }
}

void xi_feed(xi_monitor_t *m, const char *data, size_t size, int64_t now_ms)
{
    // 每秒发送一整行。断流前的残片不能和恢复后的第一行拼接。
    if (now_ms - m->last_chunk_ms >= 1000) {
        m->used = 0;
    }
    m->last_chunk_ms = now_ms;
    for (size_t i = 0; i < size; ++i) {
        if (data[i] == '\n') {
            if (m->used <= sizeof m->line) {
                accept_line(m, now_ms);
            }
            m->used = 0;
        } else if (m->used < sizeof m->line) {
            m->line[m->used++] = data[i];
        } else {
            // 超长行必须丢弃到换行，防止后半截恰好像一条合法消息。
            m->used = sizeof m->line + 1;
        }
    }
}

xi_status_t xi_status(const xi_monitor_t *m, int64_t now_ms)
{
    if (!m->has_sample) {
        return XI_WAITING;
    }
    return now_ms - m->sample_ms >= 3000 ? XI_STALE : XI_LIVE;
}
