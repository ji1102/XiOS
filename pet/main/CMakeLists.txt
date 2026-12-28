idf_component_register(SRCS "main.c" "pet.c" "scene.c" "tool_scene.c" "mirror.c" "idle.c" "control.c"
                            "pairing.c" "network.c" "web.c" "bluetooth.c" "link.c"
    INCLUDE_DIRS "."
    EMBED_FILES "spirits.dat"
    EMBED_TXTFILES "index.html"
    PRIV_REQUIRES esp_lcd esp_driver_spi esp_driver_gpio esp_driver_ledc nvs_flash
        esp_timer esp_hw_support esp_wifi esp_netif esp_event esp_http_server
        bootloader_support json bt)
