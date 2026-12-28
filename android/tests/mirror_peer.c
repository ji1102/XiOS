#include "link.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#ifdef _WIN32
#include <fcntl.h>
#include <io.h>
#endif

int main(int argc, char **argv)
{
    assert(argc == 2);
    FILE *f = fopen(argv[1],"rb");
    assert(f);
    fseek(f,0,SEEK_END);
    long size = ftell(f);
    assert(size > 0 && size < 800*1024);
    rewind(f);
    uint8_t *atlas = malloc(size);
    assert(atlas && fread(atlas,1,size,f) == (size_t)size);
    fclose(f);
#ifdef _WIN32
    _setmode(_fileno(stdin),_O_BINARY);
    _setmode(_fileno(stdout),_O_BINARY);
#endif
    control_t c = {.pet = {.settings = DEFAULT_SETTINGS,.rev=42,.bond={6,7,8}}};
    uint8_t packet[16] = {2};
    assert(link_tool(&c,25,packet,16) == 503);
    control_connected(&c,100);
    const uint8_t invalid[16] = {0,6,4,2,0,0,0,0,6,11,2,1,1,1,1,1};
    for (int i=1; i<16; i++) if (invalid[i]) {
        packet[i] = invalid[i];
        assert(link_tool(&c,100,packet,16) == 400 && !c.mirror.active);
        packet[i] = 0;
    }
    c.asleep = true;
    assert(link_tool(&c,105,packet,16) == 200 && c.asleep);
    packet[10] = 1;
    assert(link_tool(&c,110,packet,16) == 200 && !c.asleep);
    c.tool.kind = TOOL_COIN;
    packet[10] = 0;
    assert(link_tool(&c,111,packet,16) == 200 && c.tool.kind == TOOL_COIN);
    c.tool.kind = TOOL_CLEAR;
    putchar(palette_size);
    for (int i=0;i<palette_size;i++) {
        putchar(palette[i]>>16);
        putchar((palette[i]>>8)&255);
        putchar(palette[i]&255);
    }
    fflush(stdout);
    uint8_t original[16], updated[16];
    link_garden(&c,original);
    while (fread(packet,1,16,stdin) == 16) {
        assert(link_tool(&c,200,packet,16) == 200);
        assert(c.mirror.active && c.mirror.spirit == packet[1] && c.mirror.adult == packet[2]);
        assert(c.mirror.close == (uint32_t)(packet[4]+256*packet[5]) && c.mirror.flowers == packet[8]);
        assert(c.mirror.sleeping == !!packet[3] && c.mirror.pose == packet[9]);
        link_garden(&c,updated);
        assert(!memcmp(original,updated,16) && !c.save_bond && !c.save_settings);
        for (int step=0;step<24;step++) {
            mirror_scene(&c.mirror,&c.pet,200+125*step,atlas);
            assert(fwrite(pixels,1,sizeof pixels,stdout) == sizeof pixels);
        }
        fflush(stdout);
    }
    free(atlas);
}
