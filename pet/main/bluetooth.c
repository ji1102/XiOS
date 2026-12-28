#include "network.h"
#include "link.h"
#include "esp_log.h"
#include "esp_random.h"
#include "esp_timer.h"
#include "esp_wifi.h"
#include "esp_heap_caps.h"
#include "nimble/nimble_port.h"
#include "nimble/nimble_port_freertos.h"
#include "host/ble_hs.h"
#include "host/util/util.h"
#include "services/gap/ble_svc_gap.h"
#include "services/gatt/ble_svc_gatt.h"
#include <stdio.h>
#include <string.h>

void ble_store_config_init(void);

// 24a10001-4ada-4cee-a57a-e6be5d01c311，NimBLE 以低位字节在前的顺序存储 UUID。
#define XI_UUID(n) BLE_UUID128_INIT(0x11,0xc3,0x01,0x5d,0xbe,0xe6,0x7a,0xa5, \
                                    0xee,0x4c,0xda,0x4a,n,0x00,0xa1,0x24)
static const ble_uuid128_t service = XI_UUID(1), version = XI_UUID(2),
                           state = XI_UUID(3), command = XI_UUID(4), garden = XI_UUID(5),
                           tool = XI_UUID(6);
static control_t *ctrl;
static SemaphoreHandle_t gate;
static uint8_t addr_type;
static const char *tag = "xizai-ble";
static void advertise(void);

static void report(const char *stage)
{
    wifi_mode_t mode = WIFI_MODE_NULL;
    esp_wifi_get_mode(&mode);
    wifi_sta_list_t clients = {0};
    if (mode == WIFI_MODE_AP) esp_wifi_ap_get_sta_list(&clients);
    ESP_LOGI(tag, "%s mode=%d clients=%d free=%u min=%u largest=%u", stage, (int)mode,
             clients.num,
             (unsigned)esp_get_free_heap_size(), (unsigned)esp_get_minimum_free_heap_size(),
             (unsigned)heap_caps_get_largest_free_block(MALLOC_CAP_8BIT));
}

static int access_value(uint16_t conn, uint16_t attr, struct ble_gatt_access_ctxt *ctx, void *arg)
{
    // 未配对只能读取协议标识。计时、花园和指令要求已验证的加密连接。
    if (ctx->chr->uuid == &version.u) {
        static unsigned reads;
        if (++reads % 10 == 1) report("protocol read");
        return os_mbuf_append(ctx->om, "XIZAI/1", 7) ? BLE_ATT_ERR_INSUFFICIENT_RES : 0;
    }
    struct ble_gap_conn_desc desc;
    if (ble_gap_conn_find(conn, &desc) || !desc.sec_state.encrypted || !desc.sec_state.authenticated)
        return BLE_ATT_ERR_INSUFFICIENT_AUTHEN;

    uint8_t bytes[XIZAI_FRAME_SIZE];
    uint16_t len = 0;
    bool write = ctx->op == BLE_GATT_ACCESS_OP_WRITE_CHR;
    bool is_tool = ctx->chr->uuid == &tool.u;
    if (write && (OS_MBUF_PKTLEN(ctx->om) > (is_tool ? XIZAI_TOOL_SIZE : 9) ||
                  ble_hs_mbuf_to_flat(ctx->om, bytes, sizeof bytes, &len)))
        return BLE_ATT_ERR_INVALID_ATTR_VALUE_LEN;
    if (!xSemaphoreTake(gate, pdMS_TO_TICKS(300))) return BLE_ATT_ERR_INSUFFICIENT_RES;
    int64_t now = esp_timer_get_time()/1000;
    if (!write) {
        bool is_garden = ctx->chr->uuid == &garden.u;
        if (is_garden) link_garden(ctrl, bytes);
        else link_status(ctrl, now, bytes);
        int rc = os_mbuf_append(ctx->om, bytes, is_garden ? XIZAI_GARDEN_SIZE : XIZAI_FRAME_SIZE);
        if (!rc && !is_garden) control_connected(ctrl, now);
        xSemaphoreGive(gate);
        return rc ? BLE_ATT_ERR_INSUFFICIENT_RES : 0;
    }
    int status = is_tool ? link_tool(ctrl, now, bytes, len) : link_command(ctrl, now, bytes, len);
    xSemaphoreGive(gate);
    if (status == 200) return 0;
    return status == 409 ? 0x80 : status == 503 ? 0x81 : 0x82;
}

static const struct ble_gatt_chr_def chars[] = {
    {.uuid = &version.u, .access_cb = access_value, .flags = BLE_GATT_CHR_F_READ},
    {.uuid = &state.u, .access_cb = access_value, .flags = BLE_GATT_CHR_F_READ |
        BLE_GATT_CHR_F_READ_ENC | BLE_GATT_CHR_F_READ_AUTHEN},
    {.uuid = &command.u, .access_cb = access_value, .flags = BLE_GATT_CHR_F_WRITE |
        BLE_GATT_CHR_F_WRITE_ENC | BLE_GATT_CHR_F_WRITE_AUTHEN},
    // 在原有特征之后追加，保留旧客户端缓存的句柄。
    {.uuid = &garden.u, .access_cb = access_value, .flags = BLE_GATT_CHR_F_READ |
        BLE_GATT_CHR_F_READ_ENC | BLE_GATT_CHR_F_READ_AUTHEN},
    {.uuid = &tool.u, .access_cb = access_value, .flags = BLE_GATT_CHR_F_WRITE |
        BLE_GATT_CHR_F_WRITE_ENC | BLE_GATT_CHR_F_WRITE_AUTHEN},
    {0}
};

static const struct ble_gatt_svc_def services[] = {
    {.type = BLE_GATT_SVC_TYPE_PRIMARY, .uuid = &service.u, .characteristics = chars},
    {0}
};

static bool show_code(int code)
{
    if (!xSemaphoreTake(gate, pdMS_TO_TICKS(500))) return false;
    if (code >= 0) {
        ctrl->tool.kind = TOOL_CLEAR;
        snprintf(ctrl->ble_code, sizeof ctrl->ble_code, "%06d", code);
        ctrl->ble_until = esp_timer_get_time()/1000 + 30000;
    } else {
        ctrl->ble_until = 0;
        memset(ctrl->ble_code, 0, sizeof ctrl->ble_code);
    }
    xSemaphoreGive(gate);
    return true;
}

static int gap_event(struct ble_gap_event *event, void *arg)
{
    switch (event->type) {
    case BLE_GAP_EVENT_CONNECT: {
        if (event->connect.status) {
            advertise();
            break;
        }
        // 每条 LE 连接仅请求一次安全升级。已有绑定由系统恢复加密。
        int rc = ble_gap_security_initiate(event->connect.conn_handle);
        ESP_LOGI(tag, "security request rc=%d", rc);
        report("connected");
        break;
    }
    case BLE_GAP_EVENT_DISCONNECT:
        show_code(-1);
        if (xSemaphoreTake(gate, pdMS_TO_TICKS(300))) {
            ctrl->tool.kind = TOOL_CLEAR;
            ctrl->mirror.active = false;
            xSemaphoreGive(gate);
        }
        ESP_LOGI(tag, "disconnect reason=%d", event->disconnect.reason);
        report("disconnected");
        advertise();
        break;
    case BLE_GAP_EVENT_ADV_COMPLETE:
        advertise();
        break;
    case BLE_GAP_EVENT_PASSKEY_ACTION: {
        ESP_LOGI(tag, "pairing action=%d", event->passkey.params.action);
        if (event->passkey.params.action != BLE_SM_IOACT_DISP) return BLE_HS_ENOTSUP;
        struct ble_sm_io io = {.action = BLE_SM_IOACT_DISP};
        io.passkey = esp_random() % 1000000;
        if (!show_code((int)io.passkey)) {
            ESP_LOGW(tag, "pairing display busy");
            ble_gap_terminate(event->passkey.conn_handle, BLE_ERR_REM_USER_CONN_TERM);
            return BLE_HS_EBUSY;
        }
        int rc = ble_sm_inject_io(event->passkey.conn_handle, &io);
        ESP_LOGI(tag, "pairing display rc=%d", rc);
        if (rc) show_code(-1);
        return rc;
    }
    case BLE_GAP_EVENT_ENC_CHANGE:
        show_code(-1);
        ESP_LOGI(tag, "encryption status=%d", event->enc_change.status);
        report(event->enc_change.status ? "pair failed" : "encrypted");
        break;
    case BLE_GAP_EVENT_REPEAT_PAIRING:
        ESP_LOGI(tag, "repeat pairing requested");
        // 收到同一对端的重复配对请求后，消耗网页端的一次授权。
        if (xSemaphoreTake(gate, pdMS_TO_TICKS(300))) {
            bool allow = control_take_rebind(ctrl, esp_timer_get_time()/1000);
            xSemaphoreGive(gate);
            if (!allow) ESP_LOGI(tag, "repeat pairing needs web approval");
            struct ble_gap_conn_desc desc;
            if (allow && !ble_gap_conn_find(event->repeat_pairing.conn_handle, &desc) &&
                !ble_store_util_delete_peer(&desc.peer_id_addr)) return BLE_GAP_REPEAT_PAIRING_RETRY;
        }
        return BLE_GAP_REPEAT_PAIRING_IGNORE;
    }
    return 0;
}

static void advertise(void)
{
    struct ble_hs_adv_fields adv = {0}, resp = {0};
    adv.flags = BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP;
    adv.uuids128 = (ble_uuid128_t *)&service;
    adv.num_uuids128 = 1;
    adv.uuids128_is_complete = 1;
    const char *name = ble_svc_gap_device_name();
    resp.name = (uint8_t *)name;
    resp.name_len = strlen(name);
    resp.name_is_complete = 1;
    struct ble_gap_adv_params params = {
        .conn_mode = BLE_GAP_CONN_MODE_UND, .disc_mode = BLE_GAP_DISC_MODE_GEN,
        .itvl_min = 160, .itvl_max = 240
    };
    int rc = ble_gap_adv_set_fields(&adv);
    if (!rc) rc = ble_gap_adv_rsp_set_fields(&resp);
    if (!rc) rc = ble_gap_adv_start(addr_type, NULL, BLE_HS_FOREVER, &params, gap_event, NULL);
    if (rc) ESP_LOGE(tag, "advertising error %d", rc);
    else report("advertising");
}

static void sync_ble(void)
{
    // 升级后通知已订阅 Service Changed 的手机重新发现服务，不清除绑定。
    nvs_handle_t store;
    if (nvs_open("xizai", NVS_READWRITE, &store) == ESP_OK) {
        uint8_t layout = 0;
        esp_err_t err = nvs_get_u8(store, "gatt_layout", &layout);
        if (err == ESP_ERR_NVS_NOT_FOUND || (err == ESP_OK && layout < 3)) {
            ble_svc_gatt_changed(1, UINT16_MAX);
            err = nvs_set_u8(store, "gatt_layout", 3);
            if (err == ESP_OK) err = nvs_commit(store);
        }
        if (err != ESP_OK) ESP_LOGW(tag, "GATT layout: %s", esp_err_to_name(err));
        nvs_close(store);
    }
    if (!ble_hs_util_ensure_addr(0) && !ble_hs_id_infer_auto(0, &addr_type)) advertise();
    else ESP_LOGE(tag, "no BLE address");
}

static void host_task(void *arg)
{
    nimble_port_run();
    nimble_port_freertos_deinit();
}

esp_err_t bluetooth_start(control_t *c, SemaphoreHandle_t lock, const char *name)
{
    ctrl = c;
    gate = lock;
    esp_err_t err = nimble_port_init();
    if (err != ESP_OK) return err;
    ble_hs_cfg.sync_cb = sync_ble;
    ble_hs_cfg.store_status_cb = ble_store_util_status_rr;
    ble_hs_cfg.sm_io_cap = BLE_HS_IO_DISPLAY_ONLY;
    ble_hs_cfg.sm_bonding = 1;
    ble_hs_cfg.sm_mitm = 1;
    ble_hs_cfg.sm_sc = 1;
    ble_hs_cfg.sm_our_key_dist = BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID;
    ble_hs_cfg.sm_their_key_dist = BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID;
    ble_svc_gap_init();
    ble_svc_gatt_init();
    if (ble_svc_gap_device_name_set(name) || ble_gatts_count_cfg(services) ||
        ble_gatts_add_svcs(services)) return ESP_FAIL;
    ble_store_config_init();
    nimble_port_freertos_init(host_task);
    return ESP_OK;
}
