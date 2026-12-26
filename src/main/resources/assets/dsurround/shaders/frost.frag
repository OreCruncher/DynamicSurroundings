#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/window_frost.fsh @ c09f9a08b1
// 26.x not taken: 3b48d7343b newer Minecraft's fog uniforms; GLSL 1.20's gl_Fog here
// 26.x not taken: 6a57d07729 newer Minecraft's fog and color uniforms (above)
// 26.x not taken: 00f03910ff its depth copy test against stained glass; an ordinary depth test here
//
// Frost on windows (FrostRenderer, frost.vert), ported from the 26.x line: shows the texels of the frost texture that
// have frosted by how far the frost has grown at this point (the vertex color's alpha). Premultiplied, drawn "over".
//
// Along the frame (FrameFrost) the vertex color says more: blue, how thickly the frost is packed, the haze turning
// solid toward 1; green, the height over the window's bottom edge in the sill snow's heights, over SNOW_RANGE; red, how
// far from the window's sides, as a share of the width the snow rises over into the corners. The snow's top is worked
// out here, rising into the corners and wavering along the sill, so its line is smooth whatever the grid. The overall
// style's corners are (1, 1, 0): no snow, nothing packed.

uniform sampler2D Sampler0;
uniform sampler2D Lightmap;
// x: the fog's mode: 0 none, 1 linear, 2 exp, 3 exp2
uniform vec4 Fog;

varying vec2 texCoord;
varying vec2 lightCoord;
varying vec4 vertexColor;

// How solid the haze, the brightest crystals and the frost packed against a frame are
const float HAZE_ALPHA = 0.3;
const float CRYSTAL_ALPHA = 0.85;
const float PACKED_ALPHA = 0.9;
// The frost's color, before light: a little blue
const vec3 FROST_TINT = vec3(0.88, 0.94, 1.0);
// The snow on the sill: how solid, its color before light, and how much darker it is where it meets the sill
const float SNOW_ALPHA = 0.96;
const vec3 SNOW_TINT = vec3(0.95, 0.97, 1.0);
const float SNOW_SHADE = 0.8;
// As FrameFrost's: the most snow heights the green channel holds, how much higher the snow rises into the corners, and
// how much its top rises and falls along the sill, in its heights
const float SNOW_RANGE = 4.0;
const float SNOW_RISE = 1.6;
const float SNOW_WOBBLE = 0.25;
// Frost fades out toward the edge of its range (FrostField.RANGE)
const float FADE_DISTANCE = 32.0;

// How the snow's top rises and falls along the sill, about -1 to 1: two waves, a block's few bumps and finer ones
float wobble(float along) {
    return 0.6 * sin(along * 37.0) + 0.4 * sin(along * 91.0 + 1.3);
}

void main() {
    vec4 frost = texture2D(Sampler0, texCoord);

    // The frost
    float grown = vertexColor.a;
    float thick = vertexColor.b;
    float soft = fwidth(frost.a) + 0.02;
    float cover = 1.0 - smoothstep(grown - soft, grown + soft, frost.a);
    // Where nothing has grown yet, no frost at all, however soft the edge
    cover *= smoothstep(0.0, 0.05, grown);
    float haze = mix(HAZE_ALPHA, PACKED_ALPHA, thick);
    float frostAlpha = cover * mix(haze, max(haze, CRYSTAL_ALPHA), smoothstep(0.3, 1.0, frost.r));
    vec3 frostColor = FROST_TINT * mix(0.75, 1.0, max(frost.r, 0.7 * thick));

    // The snow on the sill
    float height = vertexColor.g * SNOW_RANGE;
    float corner = 1.0 - vertexColor.r;
    float top = 1.0 + SNOW_RISE * corner * corner + SNOW_WOBBLE * wobble(texCoord.x);
    float edge = fwidth(height) + 0.03;
    float snowAlpha = SNOW_ALPHA * (1.0 - smoothstep(top - edge, top + edge, height));
    vec3 snowColor = SNOW_TINT * mix(SNOW_SHADE, 1.0, smoothstep(0.0, top, height)) * mix(0.92, 1.0, frost.r);

    // Snow over frost
    float alpha = snowAlpha + frostAlpha * (1.0 - snowAlpha);
    if (alpha <= 0.0)
        discard;
    vec3 color = (snowColor * snowAlpha + frostColor * frostAlpha * (1.0 - snowAlpha)) / alpha;
    float visible = 1.0;
    if (Fog.x > 2.5)
        visible = exp(-pow(gl_Fog.density * gl_FogFragCoord, 2.0));
    else if (Fog.x > 1.5)
        visible = exp(-gl_Fog.density * gl_FogFragCoord);
    else if (Fog.x > 0.5)
        visible = (gl_Fog.end - gl_FogFragCoord) * gl_Fog.scale;
    alpha *= clamp(visible, 0.0, 1.0);
    alpha *= 1.0 - smoothstep(FADE_DISTANCE * 0.75, FADE_DISTANCE, gl_FogFragCoord);
    if (alpha <= 0.004)
        discard;
    color *= texture2D(Lightmap, lightCoord).rgb;
    gl_FragColor = vec4(color * alpha, alpha);
}
