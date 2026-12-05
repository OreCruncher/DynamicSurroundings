#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/soft_particle.vsh @ d3c3c35165
// 26.x not taken: de723b88da newer Minecraft's rendering API
//
// Soft particles (MistPuffs, soft_particle.frag), ported from the 26.x line: vanilla's particle vertex, in GLSL 1.20,
// with the light worked out as vanilla's lightmap texture matrix does.

varying vec2 texCoord;
varying vec2 lightCoord;
varying vec4 vertexColor;

void main() {
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    gl_Position = gl_ProjectionMatrix * eye;
    gl_FogFragCoord = length(eye.xyz);
    texCoord = gl_MultiTexCoord0.xy;
    // As vanilla's lightmap texture matrix: a sixteenth of the packed light, at the middle of a texel
    lightCoord = (gl_MultiTexCoord1.xy + 8.0) / 256.0;
    vertexColor = gl_Color;
}
