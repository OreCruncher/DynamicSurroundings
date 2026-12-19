#version 120
// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/ground_fog_screen.vsh @ d3c3c35165

// The ground fog's passes: a quad over the whole of what is drawn to, its corners in clip space (GroundFogVolume). The
// matrices they need are worked out in Java.

void main() {
    gl_Position = vec4(gl_Vertex.xy, 0.0, 1.0);
}
