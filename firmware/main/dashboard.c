#include "dashboard.h"
#include "lvgl.h"

typedef struct {
    lv_obj_t *value;
    lv_obj_t *bar;
} metric_t;

static metric_t cpu, memory;
static lv_obj_t *connection;

static lv_obj_t *label(const char *text, const lv_font_t *font, unsigned color, int y)
{
    lv_obj_t *obj = lv_label_create(lv_scr_act());
    lv_obj_set_style_text_font(obj, font, 0);
    lv_obj_set_style_text_color(obj, lv_color_hex(color), 0);
    lv_obj_set_pos(obj, 24, y);
    lv_label_set_text(obj, text);
    return obj;
}

static metric_t metric(const char *name, unsigned color, int top)
{
    label(name, &lv_font_montserrat_20, color, top);
    metric_t field;
    field.value = label("--", &lv_font_montserrat_48, 0xf4f8fc, top + 32);
    field.bar = lv_bar_create(lv_scr_act());
    lv_obj_set_pos(field.bar, 24, top + 108);
    lv_obj_set_size(field.bar, 272, 12);
    lv_bar_set_range(field.bar, 0, 1000);
    lv_obj_set_style_bg_color(field.bar, lv_color_hex(0x2b384a), 0);
    lv_obj_set_style_bg_opa(field.bar, LV_OPA_COVER, 0);
    lv_obj_set_style_bg_color(field.bar, lv_color_hex(color), LV_PART_INDICATOR);
    return field;
}

void dashboard_init(void)
{
    lv_obj_set_style_bg_color(lv_scr_act(), lv_color_hex(0x0d1523), 0);
    label("XiOS", &lv_font_montserrat_20, 0xf4f8fc, 26);
    connection = label("", &lv_font_montserrat_16, 0xa1b4ca, 28);
    lv_obj_align(connection, LV_ALIGN_TOP_RIGHT, -24, 28);
    cpu = metric("CPU", 0x56e2c0, 95);
    memory = metric("RAM", 0x8bb4ff, 266);
    label("USB   /   PC MONITOR", &lv_font_montserrat_16, 0xa1b4ca, 435);
}

static void update(metric_t field, bool live, unsigned value)
{
    if (live) {
        lv_label_set_text_fmt(field.value, "%u.%u%%", value / 10, value % 10);
    } else {
        lv_label_set_text(field.value, "--");
    }
    lv_bar_set_value(field.bar, live ? value : 0, LV_ANIM_OFF);
}

void dashboard_show(xi_status_t status, uint16_t cpu_value, uint16_t memory_value)
{
    bool live = status == XI_LIVE;
    lv_label_set_text(connection, live ? "LIVE" : status == XI_STALE ? "STALE" : "WAITING");
    lv_obj_set_style_text_color(connection, lv_color_hex(
        live ? 0x56e2c0 : status == XI_STALE ? 0xffba70 : 0xa1b4ca), 0);
    update(cpu, live, cpu_value);
    update(memory, live, memory_value);
}
