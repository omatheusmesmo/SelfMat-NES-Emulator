#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/* The liquid crystal screen of a handheld: cells of red, green and blue inside a dark grid. */
void main() {
    vec2 cell = fract(coordinates * SOURCE);
    vec3 light = pixel(ivec2(coordinates * SOURCE));

    vec3 fromStripe = abs(cell.xxx - vec3(1.0, 3.0, 5.0) / 6.0);
    vec3 stripes = 1.0 - smoothstep(0.10, 0.34, fromStripe) * 0.42;
    vec2 border = smoothstep(vec2(0.0), vec2(0.14), cell) * smoothstep(vec2(0.0), vec2(0.14), 1.0 - cell);
    float grid = mix(0.62, 1.0, border.x * border.y);
    vec3 lit = (light * 0.97 + 0.03) * stripes * grid * 1.36;
    finish(mix(light, lit, detail()), coordinates);
}
