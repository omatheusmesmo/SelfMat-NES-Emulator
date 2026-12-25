layout(set = 2, binding = 0) uniform sampler2D picture;
layout(set = 3, binding = 0) uniform Parameters {
    vec2 outputSize;
    float cornerRadius;
    float frame;
};
layout(location = 0) in vec4 color;
layout(location = 1) in vec2 coordinates;
layout(location = 0) out vec4 result;

const vec2 SOURCE = vec2(256.0, 240.0);

vec3 pixel(ivec2 position) {
    return texelFetch(picture, clamp(position, ivec2(0), ivec2(SOURCE) - 1), 0).rgb;
}

/* Keeps the pixels sharp at any size, with borders as soft as one pixel of the screen. */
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

float brightnessOf(vec3 light) {
    return dot(light, vec3(0.299, 0.587, 0.114));
}

/* Bends the picture like the glass of a television. */
vec2 curve(vec2 point) {
    vec2 centered = point * 2.0 - 1.0;
    centered *= 1.0 + centered.yx * centered.yx * vec2(0.016, 0.024);
    return centered * 0.5 + 0.5;
}

/* How much of the beam that draws a line reaches this point. Bright lines are wider. */
float beam(vec2 point, float brightness, float dark, float bright) {
    float fromLine = fract(point.y * SOURCE.y) - 0.5;
    return exp(-fromLine * fromLine * mix(dark, bright, brightness));
}

/* Lines and masks need a few screen pixels for each one of the console, or they turn into noise. */
float detail() {
    return smoothstep(2.0, 3.0, outputSize.y / SOURCE.y);
}

void finish(vec3 light, vec2 point) {
    vec2 halfSize = outputSize * 0.5;
    vec2 corner = abs(point * outputSize - halfSize) - halfSize + cornerRadius;
    float distance = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - cornerRadius;
    result = vec4(light, clamp(0.5 - distance, 0.0, 1.0)) * color;
}
