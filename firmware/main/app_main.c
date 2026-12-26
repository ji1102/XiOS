#include "dashboard.h"
#include "driver/usb_serial_jtag.h"
#include "esp_lvgl_port.h"
#include "esp_timer.h"

void board_init(void);

void app_main(void)
{
    board_init();
    usb_serial_jtag_driver_config_t config = USB_SERIAL_JTAG_DRIVER_CONFIG_DEFAULT();
    ESP_ERROR_CHECK(usb_serial_jtag_driver_install(&config));

    xi_monitor_t monitor = {0};
    lvgl_port_lock(0);
    dashboard_init();
    dashboard_show(XI_WAITING, 0, 0);
    lvgl_port_unlock();

    xi_status_t shown = XI_WAITING;
    char data[64];
    for (;;) {
        int n = usb_serial_jtag_read_bytes(data, sizeof data, pdMS_TO_TICKS(100));
        int64_t now = esp_timer_get_time() / 1000;
        uint16_t previous_cpu = monitor.cpu, previous_memory = monitor.memory;
        if (n > 0) {
            xi_feed(&monitor, data, (size_t)n, now);
        }
        // 即使没有任何字节到达，也要检查屏幕上的数据是否过期。
        xi_status_t status = xi_status(&monitor, now);
        if (status != shown || previous_cpu != monitor.cpu || previous_memory != monitor.memory) {
            lvgl_port_lock(0);
            dashboard_show(status, monitor.cpu, monitor.memory);
            lvgl_port_unlock();
            shown = status;
        }
    }
}
