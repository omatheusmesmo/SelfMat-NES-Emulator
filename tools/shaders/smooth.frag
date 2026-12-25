#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"
#include "shapes.glsl"

void main() {
    finish(smoothShapes(coordinates), coordinates);
}
