#pragma once
#include "pet.h"
#include <stddef.h>

enum link_mode { LINK_AP, LINK_JOINING, LINK_STA };
enum change { NO_CHANGE, JOIN, RECONNECT, HOTSPOT, FORGET };
typedef struct {
    char ssid[33], password[64];
} network_t;

typedef struct {
    pet_t pet;
    enum link_mode mode;
    char ip[16];
    bool saved;
    enum change request;
    network_t candidate;
    int64_t switch_at;
    int64_t info_until;
    bool show_pairing;
    int64_t activity;
    bool asleep;
    int64_t animation_start;
    idle_action_t forced;
    bool save_settings;
    char ble_code[7];
    int64_t ble_until;
} control_t;

// API 使用当前版本号，重复点击或旧页面的命令不能跨越状态转换。
int control_command(control_t *c, const char *json, int64_t ms);
int control_state(const control_t *c, int64_t ms, char *out, size_t size);
void control_wake(control_t *c, int64_t ms);
void control_action(control_t *c, int64_t ms, idle_frame_t *frame);
