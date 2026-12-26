// 用电脑内存模拟 320×480 液晶屏。数据解析和绘制都由原固件完成。
#include "dashboard.h"
#include "lvgl.h"

enum { WIDTH = 320, HEIGHT = 480 };
static uint8_t rgb[HEIGHT][WIDTH][3];
static xi_monitor_t monitor;

static void flush(lv_disp_drv_t *driver, const lv_area_t *area, lv_color_t *src)
{
    for (int y = area->y1; y <= area->y2; ++y) {
        for (int x = area->x1; x <= area->x2; ++x) {
            lv_color32_t c = { .full = lv_color_to32(*src++) };
            rgb[y][x][0] = c.ch.red;
            rgb[y][x][1] = c.ch.green;
            rgb[y][x][2] = c.ch.blue;
        }
    }
    lv_disp_flush_ready(driver);
}

void preview_init(void)
{
    static lv_color_t buffer[WIDTH * HEIGHT / 8];
    static lv_disp_draw_buf_t draw;
    static lv_disp_drv_t driver;
    if (driver.flush_cb == NULL) {
        lv_init();
        lv_disp_draw_buf_init(&draw, buffer, NULL, WIDTH * HEIGHT / 8);
        lv_disp_drv_init(&driver);
        driver.hor_res = WIDTH;
        driver.ver_res = HEIGHT;
        driver.flush_cb = flush;
        driver.draw_buf = &draw;
        lv_disp_drv_register(&driver);
        dashboard_init();
    }
    monitor = (xi_monitor_t){0};
}

// 不发送数据时也调用本函数，以便观察固件何时判定过期。
int preview_step(const char *bytes, size_t length, int64_t now_ms)
{
    if (length > 0) {
        xi_feed(&monitor, bytes, length, now_ms);
    }
    return xi_status(&monitor, now_ms);
}

int64_t preview_sample_ms(void)
{
    return monitor.has_sample ? monitor.sample_ms : -1;
}

const uint8_t *preview_rgb(int64_t now_ms)
{
    dashboard_show(xi_status(&monitor, now_ms), monitor.cpu, monitor.memory);
    lv_refr_now(NULL);
    return &rgb[0][0][0];
}
