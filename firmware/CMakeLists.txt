cmake_minimum_required(VERSION 3.16)

set(WAVESHARE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/vendor/examples/esp-idf/02_lvgl_example/components")
if(NOT EXISTS "${WAVESHARE_DIR}/esp_port/esp_3inch5_lcd_port.cpp")
    message(FATAL_ERROR "Missing Waveshare drivers. See firmware/README.md")
endif()
set(EXTRA_COMPONENT_DIRS
    "${WAVESHARE_DIR}/esp_lcd_st7796"
    "${WAVESHARE_DIR}/esp_lcd_touch_ft6336"
    "${WAVESHARE_DIR}/XPowersLib")

include($ENV{IDF_PATH}/tools/cmake/project.cmake)
set(COMPONENTS main)
project(xios)
