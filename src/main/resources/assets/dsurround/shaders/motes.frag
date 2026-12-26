#version 130
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
//
// A dust storm's motes made on the GPU (GpuMotes, motes.vert): untextured grains lit by the lightmap and fogged as
// vanilla's fixed-function pipeline does, as drops.frag draws the rain

uniform sampler2D Lightmap;
// x: the fog's mode: 0 none, 1 linear, 2 exp, 3 exp2
uniform vec4 Fog;

in vec2 lightCoord;
in vec4 vertexColor;

void main() {
    vec4 color = vertexColor;
    color.rgb *= texture(Lightmap, lightCoord).rgb;
    if (color.a < 0.0039)
        discard;
    float visible = 1.0;
    if (Fog.x > 2.5)
        visible = exp(-pow(gl_Fog.density * gl_FogFragCoord, 2.0));
    else if (Fog.x > 1.5)
        visible = exp(-gl_Fog.density * gl_FogFragCoord);
    else if (Fog.x > 0.5)
        visible = (gl_Fog.end - gl_FogFragCoord) * gl_Fog.scale;
    color.rgb = mix(gl_Fog.color.rgb, color.rgb, clamp(visible, 0.0, 1.0));
    gl_FragColor = color;
}
