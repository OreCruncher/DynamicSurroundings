#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/lightning.fsh @ d3c3c35165
//
// Dynamic Surroundings lightning's glow in the cloud (see LightningRenderer), from the 26.x line's lightning.fsh
// without CORE: light falls off from the middle of a patch of cloud to nothing at its edge, broken up by noise into
// the cloud's own texture. Drawn with additive blending.

// A random value a texel, read smoothly between texels and repeating (LightningRenderer's noise texture)
uniform sampler2D NoiseSampler;

varying vec2 texCoord0;
varying vec4 vertexColor;

// A patch's noise cell is added to the x texture coordinate this many apart: LightningRenderer.NOISE_CELL_STEP
const float CELL_STEP = 4.0;
// LightningRenderer.NOISE_SIZE
const float NOISE_SIZE = 128.0;

// Smooth value noise, 0 to 1, a cell to a texel of the noise texture (the 26.x line's noise.glsl)
float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return texture2D(NoiseSampler, (cell + f + 0.5) / NOISE_SIZE).r;
}

void main() {
    // Where in the patch, from its middle; and its noise cell
    float cell = floor(texCoord0.x / CELL_STEP + 0.5);
    vec2 local = vec2(texCoord0.x - cell * CELL_STEP, texCoord0.y);
    float d = length(local);
    if (d >= 1.0) {
        discard;
    }

    float brightness = vertexColor.a * 2.0;
    // Lumpy cloud: two octaves, each patch from its own part of the texture. Thick parts catch the light, thin parts
    // barely show.
    vec2 p = local * 3.0 + vec2(cell * 7.3, cell * 3.1);
    float n = noise(p) * 0.65 + noise(p * 2.1 + 17.0) * 0.35;
    float lumps = smoothstep(0.2, 0.85, n);
    float falloff = 1.0 - d;
    falloff *= falloff;
    vec3 light = vertexColor.rgb * falloff * mix(0.15, 1.5, lumps) * brightness;

    // Too faint to show: left alone
    if (max(light.r, max(light.g, light.b)) < 0.004) {
        discard;
    }
    gl_FragColor = vec4(light, 0.0);
}
