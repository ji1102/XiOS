idf_component_register(SRCS "main.c" "pet.c" "scene.c"
    INCLUDE_DIRS "." PRIV_REQUIRES esp_lcd esp_driver_spi esp_driver_gpio nvs_flash esp_timer)
