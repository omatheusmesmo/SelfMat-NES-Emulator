#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/*
 * A television connected with a composite cable. Brightness and color share one wire: the color is a wave on top of
 * the brightness, whose period is 12 samples while a pixel of the console lasts 8. The television separates them
 * again as well as it can, which is where the fringes on the edges come from.
 */
const float SAMPLES_PER_PIXEL = 8.0;
const int SAMPLES_PER_WAVE = 12;
const float WAVE = 6.2831853 / float(SAMPLES_PER_WAVE);

/* By columns: what red, green and blue add to the brightness and to the two parts of the color, and back. */
const mat3 TO_SIGNAL = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);
const mat3 FROM_SIGNAL = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);

vec3 throughTheCable(vec2 point) {
    int line = int(floor(point.y * SOURCE.y));
    float center = point.x * SOURCE.x * SAMPLES_PER_PIXEL;
    float start = floor(center) - float(SAMPLES_PER_WAVE);
    /* The wave does not fit a whole number of times in a line, so it moves by a third of it, and so does every other frame. */
    float shift = float((line + int(frame)) % 3) * float(SAMPLES_PER_WAVE) / 3.0;

    vec3 sum = vec3(0.0);
    vec3 weights = vec3(0.0);
    for (int i = 0; i <= 2 * SAMPLES_PER_WAVE; i++) {
        float at = start + float(i);
        vec3 source = TO_SIGNAL * pixel(ivec2(floor(at / SAMPLES_PER_PIXEL), line));
        float angle = (at + shift) * WAVE;
        vec2 wave = vec2(cos(angle), sin(angle));
        float signal = source.x + dot(source.yz, wave);

        /* Averaging exactly one wave removes the color from the brightness. */
        float fromCenter = abs(at + 0.5 - center) / float(SAMPLES_PER_WAVE);
        float brightnessWeight = clamp((0.5 - fromCenter) * float(SAMPLES_PER_WAVE) + 0.5, 0.0, 1.0);
        vec3 weight = vec3(brightnessWeight, vec2(max(0.0, 1.0 - fromCenter)));
        sum += signal * vec3(1.0, 2.0 * wave) * weight;
        weights += weight;
    }
    return clamp(FROM_SIGNAL * (sum / weights), 0.0, 1.0);
}

void main() {
    vec2 point = curve(coordinates);
    vec3 light = throughTheCable(point);
    light *= mix(1.0, beam(point, brightnessOf(light), 6.0, 2.2) * 1.2, detail());
    finish(light + blur(point) * 0.12, point);
}
