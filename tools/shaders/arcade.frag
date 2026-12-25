#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/* An arcade monitor: flat glass, deep scanlines, a slot mask with staggered cells and a strong glow. */
void main() {
    vec3 light = pow(sharpSample(coordinates), vec3(1.15));
    light *= mix(1.0, beam(coordinates, brightnessOf(light), 13.0, 4.0) * 1.45, detail());

    ivec2 screen = ivec2(gl_FragCoord.xy);
    int stripe = screen.x % 3;
    bool gap = (screen.y + (screen.x / 3 % 2) * 2) % 4 == 0;
    vec3 mask = (vec3(stripe == 0, stripe == 1, stripe == 2) * 0.42 + 0.84) * (gap ? 0.86 : 1.04);
    light *= mix(vec3(1.0), mask, detail());

    vec3 glow = blur(coordinates);
    finish(light + glow * glow * 0.34, coordinates);
}
