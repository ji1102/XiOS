#include "ble_probe.h"
#include "esp_heap_caps.h"
#include "esp_log.h"
#include "host/ble_hs.h"
#include "host/util/util.h"
#include "nimble/nimble_port.h"
#include "nimble/nimble_port_freertos.h"

#define TAG "ble_probe"

void ble_probe_heap(const char *stage)
{
    const unsigned caps = MALLOC_CAP_INTERNAL | MALLOC_CAP_8BIT;
    ESP_LOGI(TAG, "%s internal free=%zu low=%zu largest=%zu", stage,
             heap_caps_get_free_size(caps), heap_caps_get_minimum_free_size(caps),
             heap_caps_get_largest_free_block(caps));
}

// 每次主机与控制器重新同步后恢复广播。只发送固定名称，不开放连接。
static void advertise(void)
{
    uint8_t type;
    static const uint8_t name[] = "XIZAI-PROBE";
    struct ble_hs_adv_fields fields = {
        .flags = BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP,
        .name = name, .name_len = sizeof name - 1, .name_is_complete = 1,
    };
    struct ble_gap_adv_params params = {
        .conn_mode = BLE_GAP_CONN_MODE_NON, .disc_mode = BLE_GAP_DISC_MODE_GEN,
        .itvl_min = 320, .itvl_max = 480,
    };
    int rc = ble_hs_util_ensure_addr(0);
    if (!rc) rc = ble_hs_id_infer_auto(0, &type);
    if (!rc) rc = ble_gap_adv_set_fields(&fields);
    if (!rc) rc = ble_gap_adv_start(type, NULL, BLE_HS_FOREVER, &params, NULL, NULL);
    if (rc) {
        ESP_LOGE(TAG, "advertising failed rc=%d", rc);
        return;
    }
    ble_probe_heap("advertising");
}

static void host_task(void *arg)
{
    (void)arg;
    nimble_port_run();
    nimble_port_freertos_deinit();
}

void ble_probe_start(void)
{
    ble_probe_heap("web ready");
    esp_err_t err = nimble_port_init();
    if (err != ESP_OK) {
        ESP_LOGE(TAG, "init failed rc=%d", (int)err);
        return;
    }
    ble_hs_cfg.sync_cb = advertise;
    nimble_port_freertos_init(host_task);
}
