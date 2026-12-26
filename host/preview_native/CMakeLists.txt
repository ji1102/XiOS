cmake_minimum_required(VERSION 3.16)
project(XiOSPreview LANGUAGES C CXX)

# 使用固件构建时锁定的 LVGL 源码，不另行下载或修改板端配置。
set(FW "${CMAKE_CURRENT_SOURCE_DIR}/../../firmware")
set(LVGL_DIR "${FW}/managed_components/lvgl__lvgl")
if(NOT EXISTS "${LVGL_DIR}/lvgl.h")
    message(FATAL_ERROR "Build the firmware first to obtain LVGL 8.4.")
endif()
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
add_compile_definitions(LV_CONF_SKIP=1 LV_MEM_CUSTOM=1
    LV_COLOR_DEPTH=16 LV_COLOR_16_SWAP=1
    LV_FONT_MONTSERRAT_16=1 LV_FONT_MONTSERRAT_20=1 LV_FONT_MONTSERRAT_48=1)
add_subdirectory("${LVGL_DIR}" lvgl EXCLUDE_FROM_ALL)
add_library(xios_preview SHARED preview.c "${FW}/main/dashboard.c" "${FW}/main/monitor.c")
target_include_directories(xios_preview PRIVATE "${FW}/main")
target_link_libraries(xios_preview PRIVATE lvgl)
set_target_properties(xios_preview PROPERTIES PREFIX "" WINDOWS_EXPORT_ALL_SYMBOLS ON)
if(MINGW)
    target_link_options(xios_preview PRIVATE -static-libgcc)
endif()
