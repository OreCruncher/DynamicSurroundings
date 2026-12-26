#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/apparition.fsh @ 6f9c6e1c
// 26.x not taken: abc49fff87 the biome's clothes and the profession's layered over the villager: 1.12.2's is one skin
// 26.x not taken: 17e35a5747 its color pass and fog: in apparition.frag, a program of its own here
//
// Dynamic Surroundings apparition's depth (see ApparitionRenderer): the 26.x line's apparition.fsh with DEPTH_ONLY,
// a program of its own here. It writes only the figure's depth, where enough of it shows, so the color pass after
// (apparition.frag) sees only its nearest faces. Colors aren't written.

uniform sampler2D Sampler0;

varying vec2 texCoord0;
varying vec4 vertexColor;

// Below this much showing, a part writes no depth: the faded legs don't hide what is behind them
const float DEPTH_CUTOFF = 0.12;
// What the game's cutout drawing leaves out of a skin
const float CUTOUT = 0.1;

void main() {
    vec4 texel = texture2D(Sampler0, texCoord0);
    float alpha = texel.a * vertexColor.a;
    if (texel.a < CUTOUT || alpha < DEPTH_CUTOFF) {
        discard;
    }
    gl_FragColor = vec4(0.0);
}
