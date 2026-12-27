#include "pairing.h"
#include <string.h>

// 3×5 字模，每行三位。只画在本机屏幕上，网页和串口均不返回配对信息。
static const char chars[] = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. ";
static const char glyphs[][6] = {
    "75557","26227","71747","71717","55711","74717","74757","71111","75757","75717",
    "25755","65656","34443","65556","74647","74644","34553","55755","72227","11152",
    "55655","44447","57755","57775","25552","65644","25573","65655","34216","72222",
    "55557","55552","55775","55255","55222","71247","00700","00002","00000"
};

static void line(const char *s, int y, int scale, int color)
{
    size_t n = strlen(s);
    if (!n || n > 15) return;
    int x = (SIDE - (4*(int)n-1)*scale)/2;
    for (; *s; ++s, x += 4*scale) {
        const char *g = strchr(chars, *s);
        if (!g) continue;
        for (int i = 0; i < 5; ++i) {
            for (int j = 0; j < 3; ++j) {
                if ((glyphs[g-chars][i]-'0') & (4 >> j)) {
                    for (int k = 0; k < scale; ++k)
                        memset(pixels[y+i*scale+k]+x+j*scale, color, scale);
                }
            }
        }
    }
}

void bluetooth_screen(const char *name, const char *code)
{
    memset(pixels, 0, sizeof pixels);
    line(name, 12, 2, 14);
    line("BLUETOOTH", 39, 2, 16);
    line("PAIR CODE", 61, 1, 8);
    line(code, 76, 2, 14);
}

void waiting_screen(const pairing_t *keys, enum link_mode mode, const char *ip)
{
    enum { BG = 0, DIVIDER = 2, TEXT = 8, SUN = 14, GREEN = 16 };
    memset(pixels, BG, sizeof pixels);
    line("OPEN APP", 6, 2, GREEN);
    line(keys->name, 23, 2, SUN);
    memset(pixels[39]+8, DIVIDER, SIDE-16);
    if (mode == LINK_JOINING) {
        line("WI-FI", 54, 2, TEXT);
        line("CONNECTING", 73, 2, GREEN);
        return;
    }
    if (mode == LINK_AP) {
        line("WI-FI PASS", 45, 1, GREEN);
        line(keys->password, 54, 2, TEXT);
    } else {
        line("WI-FI OK", 49, 2, GREEN);
    }
    line("WEB IP", 70, 1, GREEN);
    line(ip, 79, 2, TEXT);
    line("WEB PIN", 95, 1, GREEN);
    line(keys->pin, 104, 2, SUN);
}

void pairing_screen(const pairing_t *keys, enum link_mode mode, const char *ip)
{
    enum { BG = 0, DIVIDER = 2, TEXT = 8, SUN = 14, GREEN = 16 };
    memset(pixels, BG, sizeof pixels);
    if (mode == LINK_JOINING) {
        line("WI-FI", 30, 2, SUN);
        line("CONNECTING", 54, 2, TEXT);
        line("20S", 80, 2, GREEN);
        return;
    }
    if (mode == LINK_AP) {
        line(keys->name, 6, 2, SUN);
        line("WI-FI PASS", 23, 1, GREEN);
        line(keys->password, 33, 2, TEXT);
    } else {
        line("WI-FI OK", 9, 2, GREEN);
        line("SAME NETWORK", 29, 2, TEXT);
    }
    memset(pixels[49]+8, DIVIDER, SIDE-16);
    line("HTTP IP", 55, 1, GREEN);
    line(ip, 65, 2, TEXT);
    memset(pixels[81]+8, DIVIDER, SIDE-16);
    line("WEB PIN", 87, 1, GREEN);
    line(keys->pin, 98, 2, SUN);
}
