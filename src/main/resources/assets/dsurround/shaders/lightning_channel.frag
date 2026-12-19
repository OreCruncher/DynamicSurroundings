#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/lightning.fsh @ d3c3c35165
// 26.x not taken: cfed72ab50 the cloud half (NoiseSampler) is lightning_glow.frag here, a program of its own
//
// Dynamic Surroundings lightning's channels (see LightningRenderer), from the 26.x line's lightning.fsh with CORE
// defined: light falls off from the middle of a ribbon to nothing at its edge, with a white hot core along its middle.
// Drawn with additive blending.

varying vec2 texCoord0;
varying vec4 vertexColor;

// The core's half width, as a share of the ribbon's: one over LightningRenderer.HALO
const float CORE_WIDTH = 0.125;

void main() {
    float d = abs(texCoord0.y);
    if (d >= 1.0) {
        discard;
    }

    float brightness = vertexColor.a * 2.0;
    float halo = 1.0 - d;
    halo = halo * halo * halo * 0.6;
    float core = 1.0 - smoothstep(CORE_WIDTH * 0.5, CORE_WIDTH, d);
    vec3 light = (vertexColor.rgb * halo + vec3(core)) * brightness;

    // Too faint to show: left alone
    if (max(light.r, max(light.g, light.b)) < 0.004) {
        discard;
    }
    gl_FragColor = vec4(light, 0.0);
}
