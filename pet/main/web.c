#include "network.h"
#include "esp_http_server.h"
#include "esp_timer.h"
#include <string.h>

extern const char page[] asm("_binary_index_html_start");
static control_t *ctrl;
static const pairing_t *pair;
static SemaphoreHandle_t gate;

static esp_err_t home(httpd_req_t *req)
{
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    httpd_resp_set_hdr(req, "X-Frame-Options", "DENY");
    httpd_resp_set_hdr(req, "Referrer-Policy", "no-referrer");
    httpd_resp_set_hdr(req, "Content-Security-Policy",
        "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; "
        "connect-src 'self'; img-src data:; form-action 'none'; frame-ancestors 'none'");
    return httpd_resp_sendstr(req, page);
}

static esp_err_t fail(httpd_req_t *req, int code)
{
    const char *status = code == 400 ? "400 Bad Request" :
                         code == 401 ? "401 Unauthorized" :
                         code == 403 ? "403 Forbidden" :
                         code == 409 ? "409 Conflict" :
                         code == 429 ? "429 Too Many Requests" : "503 Service Unavailable";
    httpd_resp_set_status(req, status);
    httpd_resp_sendstr(req, "{\"ok\":false}");
    return ESP_FAIL; // 关闭连接，避免未读请求体影响下一次请求。
}

static int authorize(httpd_req_t *req)
{
    static int failures;
    static int64_t blocked_until;
    int64_t now = esp_timer_get_time()/1000;
    if (now < blocked_until) return 429;
    char pin[9] = {0};
    if (httpd_req_get_hdr_value_str(req, "X-Pin", pin, sizeof pin) == ESP_OK &&
        strlen(pin) == 8 && memcmp(pair->pin, pin, 8) == 0) {
        failures = 0;
        return 200;
    }
    if (++failures >= 5) {
        failures = 0;
        blocked_until = now + 30000;
        return 429;
    }
    return 401;
}

static esp_err_t api(httpd_req_t *req)
{
    httpd_resp_set_type(req, "application/json");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    int status = authorize(req);
    if (status != 200) return fail(req, status);

    // 读写套接字时不持有锁，慢客户端不会阻塞计时和绘图。
    char buf[512];
    if (req->method == HTTP_POST) {
        char type[48];
        if (httpd_req_get_hdr_value_str(req, "Content-Type", type, sizeof type) != ESP_OK ||
            strcmp(type, "application/json") || !req->content_len || req->content_len >= sizeof buf)
            return fail(req, 400);
        size_t used = 0;
        while (used < req->content_len) {
            int n = httpd_req_recv(req, buf + used, req->content_len - used);
            if (n <= 0) return ESP_FAIL;
            used += n;
        }
        if (memchr(buf, 0, used)) return fail(req, 400);
        buf[used] = 0;
    }
    if (!xSemaphoreTake(gate, pdMS_TO_TICKS(500))) return fail(req, 503);
    int64_t now = esp_timer_get_time()/1000;
    if (req->method == HTTP_POST) {
        status = control_command(ctrl, buf, now);
        memset(buf, 0, sizeof buf);
        strcpy(buf, "{\"ok\":true}");
    } else {
        int n = control_state(ctrl, now, buf, sizeof buf);
        if (n <= 0 || n >= sizeof buf) status = 503;
    }
    xSemaphoreGive(gate);
    if (status != 200) return fail(req, status);
    esp_err_t sent = httpd_resp_sendstr(req, buf);
    if (sent == ESP_OK && req->method == HTTP_GET && xSemaphoreTake(gate, pdMS_TO_TICKS(500))) {
        control_connected(ctrl, esp_timer_get_time()/1000);
        xSemaphoreGive(gate);
    }
    return sent;
}

void web_start(control_t *c, SemaphoreHandle_t lock, const pairing_t *keys)
{
    ctrl = c;
    pair = keys;
    gate = lock;
    httpd_config_t cfg = HTTPD_DEFAULT_CONFIG();
    cfg.stack_size = 6144;
    cfg.lru_purge_enable = true;
    cfg.recv_wait_timeout = 4;
    cfg.send_wait_timeout = 4;
    httpd_handle_t server = NULL;
    const httpd_uri_t routes[] = {
        {.uri = "/", .method = HTTP_GET, .handler = home},
        {.uri = "/api/state", .method = HTTP_GET, .handler = api},
        {.uri = "/api", .method = HTTP_POST, .handler = api},
    };
    ESP_ERROR_CHECK(httpd_start(&server, &cfg));
    for (size_t i = 0; i < sizeof routes/sizeof routes[0]; i++)
        ESP_ERROR_CHECK(httpd_register_uri_handler(server, &routes[i]));
}
