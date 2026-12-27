idf_component_register(SRCS "main.c" "pet.c" "scene.c" "idle.c" "control.c"
                            "pairing.c" "network.c" "web.c"
    INCLUDE_DIRS "."
    EMBED_TXTFILES "index.html"
    PRIV_REQUIRES bt esp_lcd esp_driver_spi esp_driver_gpio esp_driver_ledc nvs_flash
        esp_timer esp_hw_support esp_wifi esp_netif esp_event esp_http_server
        bootloader_support json)

if(CONFIG_XIZAI_BLE_PROBE)
    target_sources(${COMPONENT_LIB} PRIVATE "ble_probe.c")
endif()
