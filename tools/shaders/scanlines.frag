#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/* Sharp pixels with a dark line between the rows. */
void main() {
    float fromLine = abs(fract(coordinates.y * SOURCE.y) - 0.5);
    float line = 1.0 - 0.42 * smoothstep(0.22, 0.48, fromLine) * detail();
    finish(sharpSample(coordinates) * line * 1.08, coordinates);
}
