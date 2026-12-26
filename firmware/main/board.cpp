// ESP32-S3-Touch-LCD-3.5-C (SPI) 专用。引脚和初始化顺序参照微雪
// 02_lvgl_example，版本见 firmware/README.md。只启用显示所需外设。
#include "esp_3inch5_lcd_port.h"
#include "esp_axp2101_port.h"
#include "esp_io_expander_tca9554.h"
#include "esp_lvgl_port.h"
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"

extern "C" void board_init(void)
{
    i2c_master_bus_config_t bus_cfg = {};
    bus_cfg.i2c_port = I2C_NUM_0;
    bus_cfg.sda_io_num = GPIO_NUM_8;
    bus_cfg.scl_io_num = GPIO_NUM_7;
    bus_cfg.clk_source = I2C_CLK_SRC_DEFAULT;
    bus_cfg.glitch_ignore_cnt = 7;
    bus_cfg.flags.enable_internal_pullup = true;
    i2c_master_bus_handle_t bus;
    ESP_ERROR_CHECK(i2c_new_master_bus(&bus_cfg, &bus));

    esp_io_expander_handle_t io;
    ESP_ERROR_CHECK(esp_io_expander_new_i2c_tca9554(
        bus, ESP_IO_EXPANDER_I2C_TCA9554_ADDRESS_000, &io));
    ESP_ERROR_CHECK(esp_io_expander_set_dir(io, IO_EXPANDER_PIN_NUM_1, IO_EXPANDER_OUTPUT));
    for (int level = 0; level <= 1; ++level) {
        ESP_ERROR_CHECK(esp_io_expander_set_level(io, IO_EXPANDER_PIN_NUM_1, level));
        vTaskDelay(pdMS_TO_TICKS(100));
    }

    constexpr int width = 320, height = 480;
    constexpr int pixels = width * height / 8;
    esp_lcd_panel_io_handle_t lcd_io = nullptr;
    esp_lcd_panel_handle_t panel = nullptr;
    esp_3inch5_display_port_init(&lcd_io, &panel, pixels * sizeof(lv_color_t));
    ESP_ERROR_CHECK(esp_axp2101_port_init(bus));
    vTaskDelay(pdMS_TO_TICKS(100));
    esp_3inch5_brightness_port_init();
    esp_3inch5_brightness_port_set(80);

    lvgl_port_cfg_t port = ESP_LVGL_PORT_INIT_CONFIG();
    ESP_ERROR_CHECK(lvgl_port_init(&port));
    lvgl_port_display_cfg_t display = {};
    display.io_handle = lcd_io;
    display.panel_handle = panel;
    display.hres = width;
    display.vres = height;
    display.buffer_size = pixels;
    display.double_buffer = true;
    display.rotation.mirror_x = true;
    display.flags.buff_spiram = true;
    display.flags.sw_rotate = true;
    ESP_ERROR_CHECK(lvgl_port_add_disp(&display) ? ESP_OK : ESP_FAIL);
}
