#pragma once
#include "control.h"

typedef struct {
    char name[16], password[13], pin[9];
} pairing_t;

void pairing_screen(const pairing_t *keys, enum link_mode mode, const char *ip);
void waiting_screen(const pairing_t *keys, enum link_mode mode, const char *ip);
void bluetooth_screen(const char *name, const char *code);
