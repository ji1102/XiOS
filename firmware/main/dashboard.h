#pragma once

#include "monitor.h"

void dashboard_init(void);
void dashboard_show(xi_status_t status, uint16_t cpu, uint16_t memory);
