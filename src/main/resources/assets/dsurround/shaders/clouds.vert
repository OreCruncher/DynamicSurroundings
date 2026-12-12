#version 120
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/clouds.vsh @ a67fcb1f85
// 26.x not taken: de723b88da 26.3's uniform blocks (DynamicTransforms, Projection): GLSL 1.20 uniforms and gl_ModelViewProjectionMatrix here
//
// Dynamic Surroundings clouds (see CloudRenderer), GLSL 1.20 from the 26.x line's: blocks of cloud, each vertex's
// color its shade, gray, and its alpha how much it hides. Positions are from the cloud grid's anchor; Offset moves them
// to be from the camera, where fog is measured from: across the ground only (see clouds.frag). A part of a cloud that
// is changing fades in or out over FadeTicks: UV0 is when its change began (x, in ticks, from when the blocks were
// built) and which way (y: 1 in, -1 out, 0 for a settled part, which doesn't fade).

attribute vec3 Position;
attribute vec2 UV0;
attribute vec4 Color;

// xyz from the grid's anchor to the camera, in blocks; w ticks since the blocks were built, with the part of a tick
uniform vec4 OffsetNow;
// rgb the light on the clouds' tops; w how many ticks a change fades over
uniform vec4 CloudColorFade;

// How far from the camera across the ground, for the fog and for fading out before the grid's edge
varying float flatDistance;
// Where it is, from the camera, for the light of lightning inside the clouds
varying vec3 cloudPos;
varying vec4 vertexColor;

void main() {
    vec3 pos = Position + OffsetNow.xyz;
    gl_Position = gl_ModelViewProjectionMatrix * vec4(pos, 1.0);
    flatDistance = length(pos.xz);
    cloudPos = pos;
    float fade = 1.0;
    if (UV0.y != 0.0) {
        float along = clamp((OffsetNow.w - UV0.x) / CloudColorFade.w, 0.0, 1.0);
        along = along * along * (3.0 - 2.0 * along);
        fade = UV0.y > 0.0 ? along : 1.0 - along;
    }
    vertexColor = vec4(Color.rgb, Color.a * fade);
}
