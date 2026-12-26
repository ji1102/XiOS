#pragma once
#include "pairing.h"
#include "freertos/FreeRTOS.h"
#include "freertos/semphr.h"
#include "nvs.h"

void network_start(control_t *c, nvs_handle_t store, pairing_t *keys);
void network_step(control_t *c, int64_t ms);
void web_start(control_t *c, SemaphoreHandle_t lock, const pairing_t *keys);
esp_err_t bluetooth_start(control_t *c, SemaphoreHandle_t lock, const char *name);
