#version 450

/*
 * Draws the console picture as a CRT would: sharp pixels, a light curve, scanlines whose beam widens with
 * brightness, a faint aperture grille, some bloom and rounded corners.
 */
layout(set = 2, binding = 0) uniform sampler2D picture;
layout(set = 3, binding = 0) uniform Parameters {
    vec2 outputSize;
    float cornerRadius;
    float strength;
};
layout(location = 0) in vec4 color;
layout(location = 1) in vec2 coordinates;
layout(location = 0) out vec4 result;

const vec2 SOURCE = vec2(256.0, 240.0);

vec2 curve(vec2 point) {
    vec2 centered = point * 2.0 - 1.0;
    centered *= 1.0 + centered.yx * centered.yx * vec2(0.016, 0.024) * strength;
    return centered * 0.5 + 0.5;
}

vec3 sharpSample(vec2 point) {
    vec2 position = point * SOURCE;
    vec2 scale = max(outputSize / SOURCE, vec2(1.0));
    vec2 distance = fract(position) - 0.5;
    vec2 flatRange = 0.5 - 0.5 / scale;
    vec2 blend = (distance - clamp(distance, -flatRange, flatRange)) * scale + 0.5;
    return texture(picture, (floor(position) + blend) / SOURCE).rgb;
}

vec3 blur(vec2 point) {
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            sum += texture(picture, point + vec2(x, y) * 1.8 / SOURCE).rgb;
        }
    }
    return sum / 9.0;
}

float roundedEdge(vec2 point) {
    vec2 halfSize = outputSize * 0.5;
    vec2 corner = abs(point * outputSize - halfSize) - halfSize + cornerRadius;
    float distance = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - cornerRadius;
    return clamp(0.5 - distance, 0.0, 1.0);
}

void main() {
    vec2 point = curve(coordinates);
    vec3 light = sharpSample(point);

    float brightness = dot(light, vec3(0.299, 0.587, 0.114));
    float fromLine = fract(point.y * SOURCE.y) - 0.5;
    float beam = exp(-fromLine * fromLine * mix(7.0, 2.4, brightness));
    float visibleLines = smoothstep(2.0, 3.0, outputSize.y / SOURCE.y) * strength;
    light *= mix(1.0, beam * 1.22, visibleLines);

    int stripe = int(gl_FragCoord.x) % 3;
    vec3 grille = vec3(stripe == 0, stripe == 1, stripe == 2) * 0.2 + 0.93;
    light *= mix(vec3(1.0), grille, visibleLines);
    light += blur(point) * 0.16 * strength;

    vec2 fromCenter = coordinates * 2.0 - 1.0;
    light *= 1.0 - 0.16 * strength * dot(fromCenter * fromCenter, fromCenter * fromCenter);

    result = vec4(light, roundedEdge(point)) * color;
}
