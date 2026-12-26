#include "pet.h"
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

void app_main(void)
{
    pet_t pet = {0};
    nvs_handle_t save;
    ESP_ERROR_CHECK(nvs_flash_init());
    ESP_ERROR_CHECK(nvs_open("xizai", NVS_READWRITE, &save));
    esp_err_t result = nvs_get_u32(save, "rounds", &pet.rounds);
    if (result != ESP_ERR_NVS_NOT_FOUND) ESP_ERROR_CHECK(result);
    gpio_config_t key = { .pin_bit_mask = 1ULL << KEY,
        .mode = GPIO_MODE_INPUT, .pull_up_en = GPIO_PULLUP_ENABLE };
    ESP_ERROR_CHECK(gpio_config(&key));
    screen_init();
    idle_t idle;
    idle_init(&idle, esp_random());
    int64_t next = 0;
    bool armed = false;
    int stable = 0;
    for (;;) {
        int64_t now = esp_timer_get_time() / 1000;
        if (gpio_get_level(KEY)) {
            armed = true;
            stable = 0;
        } else if (stable < 3) ++stable;
        bool press = armed && stable == 3;
        if (press) armed = false;
        if (advance(&pet, now, press)) {
            ESP_ERROR_CHECK(nvs_set_u32(save, "rounds", pet.rounds));
            ESP_ERROR_CHECK(nvs_commit(save));
        }
        if (now >= next) {
            scene(&pet, now, idle_tick(&idle, now, pet.phase == IDLE));
            refresh();
            if (!next) {
                ESP_ERROR_CHECK(gpio_set_level(BL, 1));
                ESP_LOGI("xizai", "First frame sent: 240x240, x_gap=%d", LCD_X_GAP);
            }
            next = now + 125;
        }
        vTaskDelay(pdMS_TO_TICKS(10));
    }
}
