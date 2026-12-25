#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"
#include "shapes.glsl"

/* How far a shape takes to round off, in pixels of the console. */
const float ROUNDNESS = 1.6;
const int RINGS = 3;
const int DIRECTIONS = 12;
const vec3 LAMP = normalize(vec3(-0.55, -0.75, 0.8));

/*
 * Makes the smooth shapes look like clay under a lamp at the top left. The bright side of each edge falls away towards
 * the dark one, which gets the shadow. Flat areas keep their color.
 */
void main() {
    vec3 own = smoothShapes(coordinates);
    float height = brightnessOf(own);
    vec2 slope = vec2(0.0);
    float shadow = 0.0;
    float total = 0.0;
    for (int ring = 1; ring <= RINGS; ring++) {
        float reach = ROUNDNESS * float(ring) / float(RINGS);
        float weight = 1.0 - 0.25 * float(ring - 1);
        for (int i = 0; i < DIRECTIONS; i++) {
            float angle = 6.2831853 * float(i) / float(DIRECTIONS);
            vec2 direction = vec2(cos(angle), sin(angle));
            float fall = height - brightnessOf(texture(picture, coordinates + direction * reach / SOURCE).rgb);
            slope += direction * smoothstep(0.03, 0.35, fall) * weight;
            shadow += max(dot(direction, LAMP.xy), 0.0) * smoothstep(0.05, 0.5, -fall) * weight;
            total += weight;
        }
    }
    vec3 surface = normalize(vec3(slope * 2.4 / total, 0.6));
    float lit = dot(surface, LAMP) / LAMP.z;
    float shine = pow(max(reflect(-LAMP, surface).z, 0.0), 24.0) - pow(reflect(-LAMP, vec3(0.0, 0.0, 1.0)).z, 24.0);
    vec3 light = own * mix(1.0, lit, 0.5) * (1.0 - min(shadow * 1.4 / total, 0.45)) + max(shine, 0.0) * 0.22 * height;
    finish(light, coordinates);
}
