#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/clouds.fsh @ a67fcb1f85
// 26.x not taken: 1345f070d1 newer Minecraft's uniforms (CloudColor, FogColor, FogStart, Light0...): gl_Fog and uniform arrays here
//
// Dynamic Surroundings clouds (see CloudRenderer), GLSL 1.20 from the 26.x line's. The vertex's shade times the light
// on the clouds, which changes with the time of day and the weather without the blocks being built again. Fog is
// measured across the ground only, not up: rain's fog would otherwise fog a deck overhead into a pale sheet. The fog is
// the fixed-function pipeline's, as the game sets it up for its clouds (to the render distance): far off they fade out
// into it, rather than only taking on its color, as the sky behind them, looking up, isn't the fog's color. They fade a
// little over CloudsEnd too, and are gone before the edge of the cloud grid, wherever the fog is. Lightning lights them
// from inside: up to eight points of light (CloudLights), each brightening the cloud around it, most where it is and
// none past its reach. Drawn "over" (premultiplied): the cloud's color by how much of it there is, and the flash's light
// added on top whatever the fog has left of the cloud.

// Kept the same as in clouds.vert
uniform vec4 CloudColorFade;
// x how far from the camera, across the ground, the clouds begin to fade out before the grid's edge, y where they are
// gone; z how far they have faded out over (26.x's cloud fog end)
uniform vec4 EdgeFade;
// The fog's mode: 0 none, 1 linear, 2 exp, 3 exp2
uniform float FogMode;
uniform float LightPower[8];
uniform vec4 Lights[8];

varying float flatDistance;
varying vec3 cloudPos;
varying vec4 vertexColor;

// The color of lightning's light in the cloud: LightningRenderer's glow
const vec3 GLOW = vec3(0.62, 0.64, 0.86);

// How much of one light reaches here
float lightFrom(vec4 point, float power) {
    if (power <= 0.0) {
        return 0.0;
    }
    float near = clamp(1.0 - length(cloudPos - point.xyz) / point.w, 0.0, 1.0);
    return power * near * near;
}

// How fogged it is at a distance, 0 to 1, as the fixed-function fog has it
float fogValue(float distance) {
    if (FogMode > 2.5) {
        return 1.0 - clamp(exp(-pow(gl_Fog.density * distance, 2.0)), 0.0, 1.0);
    } else if (FogMode > 1.5) {
        return 1.0 - clamp(exp(-gl_Fog.density * distance), 0.0, 1.0);
    } else if (FogMode > 0.5) {
        return clamp((distance - gl_Fog.start) / max(gl_Fog.end - gl_Fog.start, 0.0001), 0.0, 1.0);
    }
    return 0.0;
}

void main() {
    vec4 color = vec4(vertexColor.rgb * CloudColorFade.rgb, vertexColor.a);
    float lit = 0.0;
    for (int i = 0; i < 8; i++) {
        lit += lightFrom(Lights[i], LightPower[i]);
    }

    // The fog, across the ground: it fades them and takes on their color
    float weather = smoothstep(0.0, 1.0, fogValue(flatDistance));
    float far = (1.0 - clamp(flatDistance / EdgeFade.z, 0.0, 1.0)) * (1.0 - smoothstep(EdgeFade.x, EdgeFade.y, flatDistance));
    color.a *= (1.0 - weather) * far;
    color.rgb = mix(color.rgb, gl_Fog.color.rgb, weather);

    vec3 light = GLOW * lit * far;
    if (color.a <= 0.0 && max(light.r, max(light.g, light.b)) < 0.002) {
        discard;
    }
    gl_FragColor = vec4(color.rgb * color.a + light, color.a);
}
