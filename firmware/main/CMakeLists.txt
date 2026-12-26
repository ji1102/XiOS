set(port "${CMAKE_CURRENT_LIST_DIR}/../vendor/examples/esp-idf/02_lvgl_example/components/esp_port")
idf_component_register(
    SRCS "app_main.c" "monitor.c" "board.cpp" "dashboard.c"
         "${port}/esp_3inch5_lcd_port.cpp" "${port}/esp_axp2101_port.cpp"
    INCLUDE_DIRS "." "${port}"
    PRIV_REQUIRES driver esp_driver_usb_serial_jtag esp_timer esp_lcd
                  esp_lcd_st7796 esp_lcd_touch_ft6336 XPowersLib)
