#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/rainbow.vsh @ 17e92bf684
// 26.x not taken: 17e92bf684 26.x's screen triangle from gl_VertexIndex (GLSL 3.30); a quad here, as the cinematic aurora's
//
// Dynamic Surroundings rainbow and halo (RainbowRenderer, HaloRenderer): a quad over the whole screen, its corners
// given in clip space. On the far plane: tested less-or-equal against the depth buffer, it shows only where nothing but
// the sky was drawn, so the world and the clouds hide it. What turns a pixel back into a direction is InvViewProj,
// worked out in Java from GL's matrices as the world was drawn.

varying vec2 screenPos;

void main() {
    screenPos = gl_Vertex.xy;
    gl_Position = vec4(gl_Vertex.xy, 1.0, 1.0);
}
