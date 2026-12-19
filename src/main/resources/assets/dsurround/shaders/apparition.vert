#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/apparition.vsh @ 6f9c6e1c
// 26.x not taken: de723b88da newer Minecraft's shader includes (transforms, projection): GLSL 1.20's built-in matrices
// 26.x not taken: 17e35a5747 newer Minecraft's uniform blocks and fog distances: GLSL 1.20, the fixed-function fog
//
// Dynamic Surroundings apparition (see ApparitionRenderer), GLSL 1.20 from the 26.x line's: the villager model, written
// with its skin's coordinates. The vertex color's red is how a face is shaded by which way it looks, and its alpha how
// much shows there: the fade toward the legs and how see-through it is. Positions are from the camera.

varying vec2 texCoord0;
varying vec4 vertexColor;

void main() {
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
    texCoord0 = gl_MultiTexCoord0.xy;
    vertexColor = gl_Color;
    gl_FogFragCoord = length((gl_ModelViewMatrix * gl_Vertex).xyz);
}
