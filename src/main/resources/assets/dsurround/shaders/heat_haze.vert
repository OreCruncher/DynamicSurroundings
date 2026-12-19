#version 120
// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// The heat haze's pass: a quad over the whole screen, its corners in clip space (HeatHazeRenderer)

void main() {
    gl_Position = vec4(gl_Vertex.xy, 0.0, 1.0);
}
