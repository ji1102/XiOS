#include "network.h"
#include "driver/ledc.h"
#include "driver/gpio.h"
#include "driver/spi_master.h"
#include "esp_lcd_panel_vendor.h"
#include "esp_lcd_panel_io.h"
#include "esp_lcd_panel_ops.h"
#include "esp_log.h"
#include "esp_timer.h"
#include "esp_random.h"
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "nvs_flash.h"

// 与旧机器人接线相同。启动后才读取 BOOT 按键。
enum { MOSI = 10, SCK = 8, DC = 1, CS = 4, RST = 2, BL = 3, KEY = 9 };
// 本机 240×240 屏排针朝右。交换坐标轴后，可见区域为第 80～319 列。
enum { LCD_X_GAP = 320 - 240 };
static esp_lcd_panel_handle_t panel;
static esp_lcd_panel_io_handle_t io;
static DMA_ATTR uint16_t strip[10][240];
extern const uint8_t spirits[] asm("_binary_spirits_dat_start");

static void screen_init(void)
{
    ESP_ERROR_CHECK(gpio_set_direction(BL, GPIO_MODE_OUTPUT));
    ESP_ERROR_CHECK(gpio_set_level(BL, 0));
    spi_bus_config_t bus = {
        .mosi_io_num = MOSI, .miso_io_num = -1, .sclk_io_num = SCK,
        .quadwp_io_num = -1, .quadhd_io_num = -1, .max_transfer_sz = sizeof strip
    };
    ESP_ERROR_CHECK(spi_bus_initialize(SPI2_HOST, &bus, SPI_DMA_CH_AUTO));
    esp_lcd_panel_io_spi_config_t spi = {
        .dc_gpio_num = DC, .cs_gpio_num = CS, .pclk_hz = 20000000,
        .lcd_cmd_bits = 8, .lcd_param_bits = 8, .trans_queue_depth = 1
    };
    ESP_ERROR_CHECK(esp_lcd_new_panel_io_spi((esp_lcd_spi_bus_handle_t)SPI2_HOST, &spi, &io));
    esp_lcd_panel_dev_config_t cfg = {
        .reset_gpio_num = RST, .rgb_ele_order = LCD_RGB_ELEMENT_ORDER_RGB, .bits_per_pixel = 16
    };
    ESP_ERROR_CHECK(esp_lcd_new_panel_st7789(io, &cfg, &panel));
    ESP_ERROR_CHECK(esp_lcd_panel_reset(panel));
    ESP_ERROR_CHECK(esp_lcd_panel_init(panel));
    ESP_ERROR_CHECK(esp_lcd_panel_swap_xy(panel, true));
    ESP_ERROR_CHECK(esp_lcd_panel_mirror(panel, false, true));
    ESP_ERROR_CHECK(esp_lcd_panel_set_gap(panel, LCD_X_GAP, 0));
    ESP_ERROR_CHECK(esp_lcd_panel_invert_color(panel, true));
    ESP_ERROR_CHECK(esp_lcd_panel_disp_on_off(panel, true));
}

static void refresh(void)
{
    for (int y = 0; y < 240; y += 10) {
        for (int j = 0; j < 10; ++j) {
            for (int x = 0; x < 240; ++x) {
                uint32_t c = palette[pixels[(y+j)/2][x/2]];
                uint16_t v = ((c >> 8) & 0xf800) | ((c >> 5) & 0x7e0) | ((c >> 3) & 31);
                strip[j][x] = __builtin_bswap16(v);
            }
        }
        ESP_ERROR_CHECK(esp_lcd_panel_draw_bitmap(panel, 0, y, 240, y+10, strip));
        // 等待 DMA 完成再复用同一块内存。
        ESP_ERROR_CHECK(esp_lcd_panel_io_tx_param(io, -1, NULL, 0));
    }
}

static void light_init(void)
{
    ledc_timer_config_t timer = {
        .speed_mode = LEDC_LOW_SPEED_MODE, .timer_num = LEDC_TIMER_0,
        .duty_resolution = LEDC_TIMER_10_BIT, .freq_hz = 5000, .clk_cfg = LEDC_AUTO_CLK
    };
    ledc_channel_config_t channel = {
        .gpio_num = BL, .speed_mode = LEDC_LOW_SPEED_MODE, .channel = LEDC_CHANNEL_0,
        .timer_sel = LEDC_TIMER_0, .duty = 0
    };
    ESP_ERROR_CHECK(ledc_timer_config(&timer));
    ESP_ERROR_CHECK(ledc_channel_config(&channel));
}

static void light(int percent)
{
    static int previous = -1;
    if (percent == previous) return;
    ESP_ERROR_CHECK(ledc_set_duty(LEDC_LOW_SPEED_MODE, LEDC_CHANNEL_0, 1023 * percent / 100));
    ESP_ERROR_CHECK(ledc_update_duty(LEDC_LOW_SPEED_MODE, LEDC_CHANNEL_0));
    previous = percent;
}

static void load_pet(nvs_handle_t store, pet_t *p)
{
    esp_err_t result = nvs_get_u32(store, "rounds", &p->rounds);
    if (result != ESP_ERR_NVS_NOT_FOUND) ESP_ERROR_CHECK(result);
    result = nvs_get_u32(store, "minutes", &p->minutes);
    if (result == ESP_ERR_NVS_NOT_FOUND) p->minutes = p->rounds * 25;
    else ESP_ERROR_CHECK(result);
    size_t n = sizeof p->settings;
    if (nvs_get_blob(store, "settings", &p->settings, &n) != ESP_OK ||
        n != sizeof p->settings || !valid_settings(p->settings)) p->settings = DEFAULT_SETTINGS;
    // 首次升级保留已获得的外形进度。此后专注只计入工具统计。
    bond_t saved;
    n = sizeof saved;
    result = nvs_get_blob(store, "bond_v1", &saved, &n);
    if (result == ESP_OK && n == sizeof saved) {
        p->bond = saved;
    } else if (result == ESP_ERR_NVS_NOT_FOUND) {
        p->bond.legacy = p->rounds < 30 ? (uint16_t)p->rounds : 30;
        result = nvs_set_blob(store, "bond_v1", &p->bond, sizeof p->bond);
        if (result == ESP_OK) result = nvs_commit(store);
        if (result != ESP_OK) ESP_LOGW("xizai", "Bond migration failed: %s", esp_err_to_name(result));
    }
}

// 按住三秒回热点。短按在松开时生效，长按不会误开一轮。
static bool button(control_t *c, int64_t ms)
{
    static int64_t down = -1;
    static bool armed, held, dismiss;
    if (gpio_get_level(KEY)) {
        bool tap = armed && down >= 0 && !held && ms - down >= 30;
        down = -1;
        armed = true;
        held = false;
        if (tap) {
            bool wake_only = dismiss || c->asleep || tool_visible(&c->tool, ms);
            control_wake(c, ms);
            return c->connection_ready && !wake_only;
        }
    } else if (armed) {
        if (down < 0) {
            down = ms;
            // 即使在按下和松开之间结果刚好消退，也不误启动计时。
            dismiss = tool_visible(&c->tool, ms);
        }
        if (!held && ms - down >= 3000) {
            held = true;
            control_wake(c, ms);
            c->show_pairing = true;
            c->info_until = ms + 45000;
            if (c->mode != LINK_AP) {
                c->request = HOTSPOT;
                c->switch_at = ms;
            }
        }
    }
    return false;
}

void app_main(void)
{
    static control_t c;
    static pairing_t keys;
    nvs_handle_t save;
    ESP_ERROR_CHECK(nvs_flash_init());
    ESP_ERROR_CHECK(nvs_open("xizai", NVS_READWRITE, &save));
    load_pet(save, &c.pet);
    gpio_config_t key = { .pin_bit_mask = 1ULL << KEY,
        .mode = GPIO_MODE_INPUT, .pull_up_en = GPIO_PULLUP_ENABLE };
    ESP_ERROR_CHECK(gpio_config(&key));
    screen_init();
    light_init();
    SemaphoreHandle_t lock = xSemaphoreCreateMutex();
    assert(lock);
    network_start(&c, save, &keys);
    web_start(&c, lock, &keys);
    ESP_ERROR_CHECK_WITHOUT_ABORT(bluetooth_start(&c, lock, keys.name));
    idle_t idle;
    idle_init(&idle, esp_random());
    int64_t next = 0;
    for (;;) {
        xSemaphoreTake(lock, portMAX_DELAY);
        int64_t now = esp_timer_get_time()/1000;
        bool press = button(&c, now);
        if (advance(&c.pet, now, press)) {
            ESP_ERROR_CHECK(nvs_set_u32(save, "rounds", c.pet.rounds));
            ESP_ERROR_CHECK(nvs_set_u32(save, "minutes", c.pet.minutes));
            ESP_ERROR_CHECK(nvs_commit(save));
        }
        if (c.save_settings) {
            ESP_ERROR_CHECK(nvs_set_blob(save, "settings", &c.pet.settings, sizeof c.pet.settings));
            ESP_ERROR_CHECK(nvs_commit(save));
            c.save_settings = false;
        }
        network_step(&c, now);
        if (c.save_bond) {
            esp_err_t result = nvs_set_blob(save, "bond_v1", &c.pet.bond, sizeof c.pet.bond);
            if (result == ESP_OK) result = nvs_commit(save);
            if (result != ESP_OK) ESP_LOGW("xizai", "Bond save failed: %s", esp_err_to_name(result));
            c.save_bond = false;
        }
        if (now >= next) {
            bool displaying = c.pet.phase == IDLE && tool_visible(&c.tool, now);
            idle_frame_t frame = idle_tick(&idle, now, !displaying && c.pet.phase == IDLE &&
                !c.forced && control_screen(&c, now) == SCREEN_PET);
            control_action(&c, now, &frame);
            // 使用同一帧的状态快照，SPI 传输期间网页仍可访问。
            pet_t pet = c.pet;
            tool_t result = c.tool;
            mirror_t companion = c.mirror;
            enum screen_mode view = control_screen(&c, now);
            if (view == SCREEN_CODE) bluetooth_screen(keys.name, c.ble_code);
            else if (view == SCREEN_WAIT) waiting_screen(&keys, c.mode, c.ip);
            else if (view == SCREEN_INFO) pairing_screen(&keys, c.mode, c.ip);
            xSemaphoreGive(lock);
            if (view != SCREEN_OFF) {
                if (view == SCREEN_PET) {
                    if (displaying) tool_scene(&result, now);
                    else if (companion.active) mirror_scene(&companion,&pet,now,spirits);
                    else scene(&pet, now, frame);
                }
                refresh();
            }
            light(view == SCREEN_OFF ? 0 : view == SCREEN_PET ? pet.settings.brightness : 85);
            if (!next) ESP_LOGI("xizai", "First frame sent: 240x240, x_gap=%d", LCD_X_GAP);
            next = now + 125;
        } else {
            xSemaphoreGive(lock);
        }
        vTaskDelay(pdMS_TO_TICKS(10));
    }
}
