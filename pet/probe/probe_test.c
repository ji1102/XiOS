#include <assert.h>
#include <stdio.h>
#include <stdint.h>
#include <string.h>
enum { MALLOC_CAP_INTERNAL=1, MALLOC_CAP_8BIT=2, ESP_OK=0, BLE_HS_ADV_F_DISC_GEN=2,
       BLE_HS_ADV_F_BREDR_UNSUP=4, BLE_GAP_CONN_MODE_NON=0, BLE_GAP_DISC_MODE_GEN=2,
       BLE_HS_FOREVER=-1 };
typedef int esp_err_t;
#define ESP_LOGI(tag, ...) printf(__VA_ARGS__)
#define ESP_LOGE(tag, ...) printf(__VA_ARGS__)
static size_t sample(unsigned caps) { assert(caps == 3); return 0; }
#define heap_caps_get_free_size sample
#define heap_caps_get_minimum_free_size sample
#define heap_caps_get_largest_free_block sample
struct ble_hs_adv_fields { int flags; const uint8_t *name; int name_len, name_is_complete; };
struct ble_gap_adv_params { int conn_mode, disc_mode, itvl_min, itvl_max; };
static struct { void (*sync_cb)(void); } ble_hs_cfg;
static int fail, tasks, starts;
static int nimble_port_init(void) { return fail == 1; }
static void nimble_port_run(void) {}
static void nimble_port_freertos_deinit(void) {}
static void nimble_port_freertos_init(void (*task)(void *)) { tasks++; task(NULL); }
static int ble_hs_util_ensure_addr(int privacy) { assert(!privacy); return fail == 2; }
static int ble_hs_id_infer_auto(int privacy, uint8_t *type)
{
    assert(!privacy);
    *type = 1;
    return fail == 3;
}
static int ble_gap_adv_set_fields(struct ble_hs_adv_fields *fields)
{
    assert(fields->name_len == 11 && !memcmp(fields->name, "XIZAI-PROBE", 11));
    return fail == 4;
}
static int ble_gap_adv_start(int type, void *peer, int duration,
                             struct ble_gap_adv_params *params, void *cb, void *arg)
{
    assert(type == 1 && !peer && duration == BLE_HS_FOREVER && !cb && !arg);
    assert(params->conn_mode == BLE_GAP_CONN_MODE_NON);
    starts++;
    return fail == 5;
}
#include "ble_probe.c"

int main(void)
{
    fail = 1;
    ble_probe_start();
    assert(!tasks && !ble_hs_cfg.sync_cb);
    fail = 0;
    ble_probe_start();
    assert(tasks == 1 && !starts);
    for (fail = 2; fail <= 4; fail++) ble_hs_cfg.sync_cb();
    assert(!starts);
    fail = 5;
    ble_hs_cfg.sync_cb();
    fail = 0;
    ble_hs_cfg.sync_cb();
    assert(starts == 2);
    puts("\nMock sync and recovery OK");
}
