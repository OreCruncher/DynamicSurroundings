#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/soft_particle.fsh @ d3c3c35165
// 26.x not taken: af058cb2d9 Improved Transparency is newer Minecraft's; 1.12.2 has none
// 26.x not taken: de723b88da newer Minecraft's rendering API
//
// Soft particles (MistPuffs), ported from the 26.x line: a particle fades out as it nears whatever is behind it, so
// where it passes into the terrain it blends away instead of being cut off in a hard line. The scene's depth is a copy
// made at the end of the world (SceneDepth), which 1.12.2's translucent blocks leave no depth in: it fades into what is
// solid, not into the surface of water.

uniform sampler2D Sampler0;
uniform sampler2D Lightmap;
// The copy of the scene's depth
uniform sampler2D DepthSampler;
uniform vec2 ScreenSize;
// How far in front of what is behind it, in blocks, the particle is at full strength
uniform float SoftDistance;
// x: the fog's mode: 0 none, 1 linear, 2 exp, 3 exp2
uniform vec4 Fog;

varying vec2 texCoord;
varying vec2 lightCoord;
varying vec4 vertexColor;

// How far in front of the camera a depth is, in blocks, along the way it looks (26.x's view_distance; clip space depth
// runs -1 to 1 in 1.12.2)
float viewDistance(float depth) {
    float ndc = depth * 2.0 - 1.0;
    return gl_ProjectionMatrix[3][2] / (ndc + gl_ProjectionMatrix[2][2]);
}

void main() {
    vec4 texel = texture2D(Sampler0, texCoord);
    // Vanilla discards below 0.1 alpha after the particle's own alpha is applied; this tests the texture alone, and
    // only drops what is all but invisible. A faint particle fading out (mist) would otherwise vanish all at once when
    // it crossed 0.1, and the faint outer wisps of the mist sprites would be cut off.
    if (texel.a < 0.01)
        discard;
    vec4 color = texel * vertexColor * texture2D(Lightmap, lightCoord);

    float sceneDistance = viewDistance(texture2D(DepthSampler, gl_FragCoord.xy / ScreenSize).r);
    float particleDistance = viewDistance(gl_FragCoord.z);
    color.a *= clamp((sceneDistance - particleDistance) / SoftDistance, 0.0, 1.0);

    float visible = 1.0;
    if (Fog.x > 2.5)
        visible = exp(-pow(gl_Fog.density * gl_FogFragCoord, 2.0));
    else if (Fog.x > 1.5)
        visible = exp(-gl_Fog.density * gl_FogFragCoord);
    else if (Fog.x > 0.5)
        visible = (gl_Fog.end - gl_FogFragCoord) * gl_Fog.scale;
    color.rgb = mix(gl_Fog.color.rgb, color.rgb, clamp(visible, 0.0, 1.0));
    if (color.a < 0.004)
        discard;
    gl_FragColor = color;
}
