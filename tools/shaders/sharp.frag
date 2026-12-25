#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/* The plain picture. */
void main() {
    finish(sharpSample(coordinates), coordinates);
}
