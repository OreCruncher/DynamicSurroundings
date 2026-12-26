#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/apparition.fsh @ 6f9c6e1c
// 26.x not taken: abc49fff87 the biome's clothes and the profession's layered over the villager: 1.12.2's is one skin
// 26.x not taken: 17e35a5747 newer Minecraft's uniform blocks and fog: the fixed-function fog, as soft_particle.frag
//
// Dynamic Surroundings apparition (see ApparitionRenderer), GLSL 1.20 from the 26.x line's, without its depth pass
// (apparition_depth.frag, 26.x's DEPTH_ONLY). A villager's skin, drawn as the game's cutout drawing leaves it; only its
// brightness is kept, turned pale, white in the light parts going to blue in the dark ones, and seen through. The shade
// is in the vertex color's red. Fog fades it as it does anything else, by the fog the game set up for the world (off by
// now: it is drawn after the world), its mode given.

uniform sampler2D Sampler0;
// The fog's mode: 1 linear, 2 exp, 3 exp2
uniform float FogMode;

varying vec2 texCoord0;
varying vec4 vertexColor;

// The pale colors it goes between, dark to light
const vec3 SHADOW = vec3(0.42, 0.55, 0.85);
const vec3 LIGHT = vec3(0.92, 0.96, 1.0);
// What the game's cutout drawing leaves out of a skin
const float CUTOUT = 0.1;

// How fogged it is, 0 to 1, as the fixed-function fog has it
float fogValue(float distance) {
    if (FogMode > 2.5) {
        return 1.0 - clamp(exp(-pow(gl_Fog.density * distance, 2.0)), 0.0, 1.0);
    } else if (FogMode > 1.5) {
        return 1.0 - clamp(exp(-gl_Fog.density * distance), 0.0, 1.0);
    }
    return clamp((distance - gl_Fog.start) / max(gl_Fog.end - gl_Fog.start, 0.0001), 0.0, 1.0);
}

void main() {
    vec4 texel = texture2D(Sampler0, texCoord0);
    float alpha = texel.a * vertexColor.a;
    if (texel.a < CUTOUT || alpha <= 0.004) {
        discard;
    }
    float brightness = dot(texel.rgb, vec3(0.299, 0.587, 0.114));
    vec3 color = mix(SHADOW, LIGHT, smoothstep(0.1, 0.75, brightness)) * vertexColor.r;
    float fog = fogValue(gl_FogFragCoord);
    color = mix(color, gl_Fog.color.rgb, fog);
    // Fog thins it too: far off, it is hardly there
    alpha *= 1.0 - fog;
    gl_FragColor = vec4(color * alpha, alpha);
}
