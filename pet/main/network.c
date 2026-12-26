#include "network.h"
#include "bootloader_random.h"
#include "esp_event.h"
#include "esp_log.h"
#include "esp_netif.h"
#include "esp_random.h"
#include "esp_timer.h"
#include "esp_wifi.h"
#include "freertos/event_groups.h"
#include <stdio.h>
#include <string.h>

// Wi-Fi 回调只发事件。主循环独占模式切换和凭据持久化。
static EventGroupHandle_t events;
static esp_netif_t *sta, *ap;
static nvs_handle_t storage;
static const pairing_t *pair;
static network_t remembered;
static int64_t deadline, retry_at;
static bool trying_new;
enum { ONLINE = BIT0, OFFLINE = BIT1 };

static void on_link(void *arg, esp_event_base_t base, int32_t id, void *event)
{
    xEventGroupSetBits(events, base == IP_EVENT ? ONLINE : OFFLINE);
}

static void set_info(control_t *c, enum link_mode mode, esp_netif_t *iface)
{
    c->mode = mode;
    esp_netif_ip_info_t address = {0};
    if (iface) ESP_ERROR_CHECK(esp_netif_get_ip_info(iface, &address));
    snprintf(c->ip, sizeof c->ip, IPSTR, IP2STR(&address.ip));
    int64_t now = esp_timer_get_time()/1000;
    control_wake(c, now);
    c->show_pairing = false;
    c->info_until = now + 45000;
    ++c->pet.rev;
    ESP_LOGI("xizai", "Network mode: %s", mode == LINK_AP ? "AP" :
             mode == LINK_STA ? "STA" : "joining");
}

static void hotspot(control_t *c)
{
    wifi_config_t cfg = {0};
    strcpy((char *)cfg.ap.ssid, pair->name);
    strcpy((char *)cfg.ap.password, pair->password);
    cfg.ap.authmode = WIFI_AUTH_WPA2_PSK;
    cfg.ap.max_connection = 4;
    cfg.ap.channel = 6;
    ESP_ERROR_CHECK(esp_wifi_set_mode(WIFI_MODE_AP));
    ESP_ERROR_CHECK(esp_wifi_set_config(WIFI_IF_AP, &cfg));
    ESP_ERROR_CHECK(esp_wifi_start());
    memset(&c->candidate, 0, sizeof c->candidate);
    trying_new = false;
    set_info(c, LINK_AP, ap);
}

static void join(control_t *c, bool fresh)
{
    const network_t *net = fresh ? &c->candidate : &remembered;
    wifi_config_t cfg = {0};
    memcpy(cfg.sta.ssid, net->ssid, strlen(net->ssid));
    memcpy(cfg.sta.password, net->password, strlen(net->password));
    cfg.sta.threshold.authmode = WIFI_AUTH_WPA2_PSK;
    trying_new = fresh;
    xEventGroupClearBits(events, ONLINE | OFFLINE);
    ESP_ERROR_CHECK(esp_wifi_set_mode(WIFI_MODE_STA));
    if (esp_wifi_set_config(WIFI_IF_STA, &cfg) != ESP_OK ||
        esp_wifi_start() != ESP_OK) {
        hotspot(c);
        return;
    }
    set_info(c, LINK_JOINING, NULL);
    deadline = esp_timer_get_time()/1000 + 20000;
    retry_at = 0;
    if (esp_wifi_connect() != ESP_OK) retry_at = deadline - 18000;
}

static void prefer_ap(bool value)
{
    ESP_ERROR_CHECK(nvs_set_u8(storage, "ap_only", value));
    ESP_ERROR_CHECK(nvs_commit(storage));
}

void network_step(control_t *c, int64_t ms)
{
    if (c->request != NO_CHANGE && ms >= c->switch_at) {
        enum change req = c->request;
        c->request = NO_CHANGE;
        if (req == FORGET) {
            ESP_ERROR_CHECK(nvs_erase_key(storage, "home"));
            memset(&remembered, 0, sizeof remembered);
            c->saved = false;
            prefer_ap(true);
            ++c->pet.rev;
        } else {
            ESP_ERROR_CHECK(esp_wifi_stop());
            if (req == HOTSPOT) {
                prefer_ap(true);
                hotspot(c);
            } else {
                join(c, req == JOIN);
            }
        }
        return;
    }
    if (c->mode == LINK_AP) return;
    EventBits_t bits = xEventGroupWaitBits(events, ONLINE | OFFLINE, pdTRUE, pdFALSE, 0);
    if (bits & ONLINE) {
        esp_netif_ip_info_t info;
        if (esp_netif_get_ip_info(sta, &info) == ESP_OK && info.ip.addr && esp_netif_is_netif_up(sta)) {
            // 拿到地址后才替换原网络，避免输错密码导致原配置丢失。
            if (trying_new) {
                ESP_ERROR_CHECK(nvs_set_blob(storage, "home", &c->candidate, sizeof remembered));
                remembered = c->candidate;
                c->saved = true;
                trying_new = false;
                memset(&c->candidate, 0, sizeof c->candidate);
            }
            prefer_ap(false);
            set_info(c, LINK_STA, sta);
            return;
        }
    }
    if (bits & OFFLINE) {
        if (c->mode == LINK_STA) {
            set_info(c, LINK_JOINING, NULL);
            deadline = ms + 20000;
        }
        retry_at = ms + 1800;
    }
    if (c->mode != LINK_JOINING) return;
    if (ms >= deadline) {
        ESP_ERROR_CHECK(esp_wifi_stop());
        hotspot(c);
    } else if (retry_at && ms >= retry_at) {
        retry_at = esp_wifi_connect() == ESP_OK ? 0 : ms + 1800;
    }
}

static void digits(char *dst, size_t count)
{
    for (size_t i = 0; i < count; i++) dst[i] = '0' + esp_random() % 10;
    dst[count] = 0;
}

void network_start(control_t *c, nvs_handle_t store, pairing_t *keys)
{
    storage = store;
    pair = keys;
    size_t n = sizeof *keys;
    // Wi-Fi 启动前短时启用硬件熵源。热点密码和网页 PIN 独立生成，不打印。
    bootloader_random_enable();
    c->pet.rev = esp_random();
    bool unpaired = nvs_get_blob(store, "pair", keys, &n) != ESP_OK || n != sizeof *keys ||
        keys->name[10] || keys->password[12] || keys->pin[8] ||
        strlen(keys->password) != 12 || strlen(keys->pin) != 8;
    if (unpaired) {
        strcpy(keys->name, "XIZAI-");
        digits(keys->name + 6, 4);
        digits(keys->password, 12);
        digits(keys->pin, 8);
        ESP_ERROR_CHECK(nvs_set_blob(store, "pair", keys, sizeof *keys));
        ESP_ERROR_CHECK(nvs_commit(store));
    }
    bootloader_random_disable();
    n = sizeof remembered;
    c->saved = nvs_get_blob(store, "home", &remembered, &n) == ESP_OK &&
               n == sizeof remembered && remembered.ssid[0] &&
               !remembered.ssid[32] && !remembered.password[63];
    uint8_t ap_only = 0;
    nvs_get_u8(store, "ap_only", &ap_only);
    events = xEventGroupCreate();
    assert(events);
    esp_log_level_set("wifi", ESP_LOG_WARN);
    ESP_ERROR_CHECK(esp_netif_init());
    ESP_ERROR_CHECK(esp_event_loop_create_default());
    sta = esp_netif_create_default_wifi_sta();
    ap = esp_netif_create_default_wifi_ap();
    assert(sta && ap);
    wifi_init_config_t cfg = WIFI_INIT_CONFIG_DEFAULT();
    ESP_ERROR_CHECK(esp_wifi_init(&cfg));
    // 不自动复用旧机器人遗留的 Wi-Fi 配置。
    ESP_ERROR_CHECK(esp_wifi_set_storage(WIFI_STORAGE_RAM));
    ESP_ERROR_CHECK(esp_event_handler_register(WIFI_EVENT, WIFI_EVENT_STA_DISCONNECTED, on_link, NULL));
    ESP_ERROR_CHECK(esp_event_handler_register(IP_EVENT, IP_EVENT_STA_GOT_IP, on_link, NULL));
    if (c->saved && !ap_only) join(c, false);
    else hotspot(c);
    if (unpaired) c->info_until = esp_timer_get_time()/1000 + 120000;
}
