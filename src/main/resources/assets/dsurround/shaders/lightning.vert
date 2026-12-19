#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/lightning.vsh @ d3c3c35165
// 26.x not taken: de723b88da newer Minecraft's rendering API
//
// Dynamic Surroundings lightning, from the 26.x line's lightning.vsh: a channel's ribbon, or a patch of the cloud's glow
// around a strike. The texture coordinates are where in it the vertex is, from its middle: across the ribbon (y, -1 to
// 1), or across the patch (x and y), with the patch's noise cell added to x (see lightning_glow.frag). The vertex color
// is the light's, and its alpha half its brightness. Positions are from the camera.

varying vec2 texCoord0;
varying vec4 vertexColor;

void main() {
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
    texCoord0 = gl_MultiTexCoord0.xy;
    vertexColor = gl_Color;
}
