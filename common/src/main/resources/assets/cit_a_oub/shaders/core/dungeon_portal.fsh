#version 330
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

vec4 sampleFrame(sampler2D strip, ivec2 pixel, float frame) {
    int index = int(frame);
    vec4 a = texelFetch(strip, pixel + ivec2(0, 16 * index), 0);
    vec4 b = texelFetch(strip, pixel + ivec2(0, 16 * ((index + 1) & 7)), 0);
    return mix(a, b, fract(frame));
}

vec3 ripple(vec3 base, ivec2 pixel, float frame) {
    if (pixel.y >= 8) return base;
    float angle = (float(pixel.x) + 0.5) * 0.39269908;
    float distance = float(pixel.y);
    float phase = frame * 0.78539816;
    float weight = 1.0 - smoothstep(0.0, 7.0, distance);
    float shift = (1.5 * sin(angle - phase) + 0.75 * sin(2.0 * angle + phase + distance * 0.5)) * weight;
    pixel.y = int(clamp(round(distance + shift), 0.0, 15.0));
    vec4 edge = sampleFrame(Sampler1, pixel, frame);
    return mix(base, edge.rgb, edge.a);
}

void main() {
    // Zero marks the inward-facing black backing. Surface values encode four exposed edges.
    int edges = int(round(vertexColor.r * 255.0)) - 1;
    if (edges < 0) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    float frame = fract(GameTime * 250.0) * 8.0;
    ivec2 p = clamp(ivec2(texCoord0 * 16.0), ivec2(0), ivec2(15));
    vec4 veil = sampleFrame(Sampler0, p, frame);
    vec3 color = veil.rgb * veil.a;
    if ((edges & 1) != 0) color = ripple(color, p, frame);
    if ((edges & 2) != 0) color = ripple(color, ivec2(p.y, 15 - p.x), frame);
    if ((edges & 4) != 0) color = ripple(color, 15 - p, frame);
    if ((edges & 8) != 0) color = ripple(color, ivec2(15 - p.y, p.x), frame);
    fragColor = vec4(color, 1.0);
}
