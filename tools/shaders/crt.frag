#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/*
 * A television: a light curve, scanlines whose beam widens with brightness, a faint aperture grille, some bloom and
 * darker corners.
 */
void main() {
    vec2 point = curve(coordinates);
    vec3 light = sharpSample(point);

    light *= mix(1.0, beam(point, brightnessOf(light), 7.0, 2.4) * 1.22, detail());
    int stripe = int(gl_FragCoord.x) % 3;
    vec3 grille = vec3(stripe == 0, stripe == 1, stripe == 2) * 0.2 + 0.93;
    light *= mix(vec3(1.0), grille, detail());
    light += blur(point) * 0.16;

    vec2 fromCenter = coordinates * 2.0 - 1.0;
    light *= 1.0 - 0.16 * dot(fromCenter * fromCenter, fromCenter * fromCenter);
    finish(light, point);
}
