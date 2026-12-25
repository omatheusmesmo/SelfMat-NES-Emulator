#version 450
#extension GL_GOOGLE_include_directive : require
#include "common.glsl"

/*
 * Redraws the pixels as shapes with smooth edges, following the idea of the xBR filters by Hyllian. For each corner of
 * a pixel it compares the colors around: when the two neighbors of that corner look like each other and unlike this
 * pixel, a diagonal edge passes there, and what is beyond it takes the color of the neighbor.
 */
const int RADIUS = 2;
const int SIZE = 2 * RADIUS + 1;

vec3 around[SIZE * SIZE];
mat2 turn;

/* A pixel near this one, in a view turned so that the corner being checked is always the bottom right one. */
vec3 near(int x, int y) {
    ivec2 position = ivec2(round(turn * vec2(x, y))) + RADIUS;
    return around[position.y * SIZE + position.x];
}

/* How different two colors look. The eye notices brightness more than color. */
float difference(vec3 one, vec3 other) {
    vec3 change = one - other;
    float brightness = brightnessOf(change);
    return abs(brightness) * 3.0 + abs(change.b - brightness) * 0.5 + abs(change.r - brightness) * 0.9;
}

bool same(vec3 one, vec3 other) {
    return difference(one, other) < 0.12;
}

void main() {
    vec2 position = coordinates * SOURCE;
    ivec2 center = ivec2(floor(position));
    vec2 inside = fract(position) - 0.5;
    float softness = 0.75 * SOURCE.y / outputSize.y;

    for (int y = 0; y < SIZE; y++) {
        for (int x = 0; x < SIZE; x++) {
            around[y * SIZE + x] = pixel(center + ivec2(x, y) - RADIUS);
        }
    }

    vec3 own = around[RADIUS * SIZE + RADIUS];
    vec3 light = own;
    for (int corner = 0; corner < 4; corner++) {
        turn = corner == 0 ? mat2(1, 0, 0, 1) : corner == 1 ? mat2(0, 1, -1, 0) : corner == 2 ? mat2(-1, 0, 0, -1) : mat2(0, -1, 1, 0);
        vec2 local = inside * turn;
        vec3 right = near(1, 0);
        vec3 below = near(0, 1);
        if (same(own, right) || same(own, below)) {
            continue;
        }
        float alongEdge = difference(own, near(1, -1)) + difference(own, near(-1, 1)) + difference(near(1, 1), near(0, 2))
                + difference(near(1, 1), near(2, 0)) + 4.0 * difference(below, right);
        float acrossEdge = difference(below, near(-1, 0)) + difference(below, near(1, 2)) + difference(right, near(2, 1))
                + difference(right, near(0, -1)) + 4.0 * difference(own, near(1, 1));
        if (alongEdge >= acrossEdge) {
            continue;
        }

        float towardsLeft = difference(right, near(-1, 1));
        float towardsTop = difference(below, near(1, -1));
        float beyond = local.x + local.y - 0.5;
        if (2.0 * towardsLeft <= towardsTop && !same(own, near(-1, 1)) && !same(near(-1, 0), near(-1, 1))) {
            beyond = max(beyond, (local.x + 2.0 * local.y - 0.5) / 1.5);
        }
        if (2.0 * towardsTop <= towardsLeft && !same(own, near(1, -1)) && !same(near(0, -1), near(1, -1))) {
            beyond = max(beyond, (2.0 * local.x + local.y - 0.5) / 1.5);
        }
        vec3 neighbor = difference(own, right) <= difference(own, below) ? right : below;
        light = mix(light, neighbor, smoothstep(-softness, softness, beyond));
    }
    finish(light, coordinates);
}
