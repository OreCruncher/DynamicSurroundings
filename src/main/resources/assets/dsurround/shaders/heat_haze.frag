#version 120
// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// Heat haze: the scene drawn again from a copy of itself (SceneColor), each pixel read from a little way off, mostly
// up and down, by noise rising through it. The air between the camera and what a pixel shows bends its light, so the
// further it is the more it wavers: nothing within NEAR blocks, half of it by about FALLOFF more. The noise is laid
// over the directions around the camera (a cell every 2 degrees), not the screen, so it stays put as the view turns
// rather than looking stuck to the glass. A pixel whose bent read lands on something well nearer (a post in front of
// lava) keeps its own color, so the far side doesn't bleed over the edges of what is in front of it.
//
// Two kinds of hot air: the dimension's, everywhere (the Nether), and the layer over hot surfaces around the camera
// (lava, magma: HeatField, a texel a column in HeatGrid). The line of sight is marched through that layer, the part of
// it between the lowest surface and the top of the air over the highest, and bends by how much hot air it passed:
// looking across a lava lake wavers more than looking down into a pool. Under a lavafall the hot air reaches down the
// whole fall, to where it lands, so the air beside the falling lava wavers too.
//
// 1.12.2's depth runs the usual way (near 0, the sky 1); translucent blocks leave none, so water bends as what is
// under it does.

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D NoiseSampler;
// The hot surfaces: red the heat, green the surface's height and blue the bottom of the hot air (lower than the
// surface under a lavafall) above GridBase, in HeightRange blocks
uniform sampler2D HeatGrid;
// From the screen back into the world, relative to the viewer's feet, as the world was drawn
uniform mat4 InvViewProj;
// The screen's size in pixels; seconds of the haze's own clock; the most a pixel is read from away, as a share of the
// screen's height
uniform vec4 Info;
#define ScreenSize Info.xy
#define Seconds Info.z
#define Amplitude Info.w
// The dimension's strength, whether there are hot surfaces, how high their hot air reaches, the grid's height range;
// the grid's corner (relative to the viewer's feet), cells along a side, its radius; its base height, and the heights
// the hot air lies between (relative to the viewer's feet)
uniform vec4 Heat[3];
#define DimStrength Heat[0].x
#define HasSurfaces Heat[0].y
#define Layer Heat[0].z
#define HeightRange Heat[0].w
#define GridCorner Heat[1].xy
#define GridSize Heat[1].z
#define GridRadius Heat[1].w
#define GridBase Heat[2].x
#define SlabBottom Heat[2].y
#define SlabTop Heat[2].z

// The noise texture repeats at this many cells (HeatHazeRenderer.NOISE_SIZE)
const float NOISE_SIZE = 60.0;
const float PI = 3.14159265;
// Cells around the horizon: a whole number of the noise's repeats, so where the angle wraps can't be seen
const float CELLS_AROUND = 180.0;
// Cells a second the shimmer rises
const float RISE = 1.6;
// Nothing nearer than this bends, in blocks; past it the bending grows toward all of it over about FALLOFF more
const float NEAR = 1.5;
const float FALLOFF = 24.0;
// How far the sky is, which has no distance
const float FAR_AWAY = 1.0e4;
// A bent read landing on something nearer than this share of the pixel's own distance is an edge: not taken
const float EDGE = 0.85;
// Reads along the line of sight through the hot air over the surfaces
const int SURFACE_STEPS = 16;
// Blocks of the hottest air for the bending to reach most of all of it
const float SURFACE_PATH = 6.0;
// Over a hot surface it bends more than the dimension's air at most: a patch of lava needs more to be seen than air
// wavering everywhere (seen in game, 2026-12-08: lava looked right at 100% strength where the Nether did at 40%)
const float SURFACE_BOOST = 3.75;

// Smooth value noise in two channels, from one read (effects/NoiseTexture)
vec2 noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return texture2D(NoiseSampler, (cell + f + 0.5) / NOISE_SIZE).rg;
}

vec3 unproject(vec2 uv, float depth) {
    vec4 p = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// How far a pixel's line of sight goes, from the near plane (as good as the eye) to what it shows
float distance_to(vec2 uv, float depth) {
    if (depth >= 1.0) {
        return FAR_AWAY;
    }
    return length(unproject(uv, depth) - unproject(uv, 0.0));
}

// How hot the air is at a point (relative to the viewer's feet): the column's heat, all of it from the bottom of its
// hot air up to its surface, thinning to nothing LAYER blocks over the surface and a little under the bottom, and
// toward the grid's edge
float hot_air(vec3 p) {
    vec3 cell = texture2D(HeatGrid, (p.xz - GridCorner) / GridSize).rgb;
    float above = p.y - (GridBase + cell.y * HeightRange);
    float layer = clamp(1.0 - above / Layer, 0.0, 1.0);
    float under = clamp((p.y - (GridBase + cell.z * HeightRange)) / 0.3 + 1.0, 0.0, 1.0);
    float edge = 1.0 - smoothstep(GridRadius * 0.7, GridRadius, length(p.xz));
    return cell.x * layer * layer * under * edge;
}

// How much the hot air over the surfaces bends a line of sight from the eye, dist blocks long: the part of it in the
// heights the air lies between and within the grid, marched
float surface_amount(vec3 near, vec3 dir, float dist) {
    float t0 = 0.0;
    float t1 = min(dist, GridRadius * 1.5);
    if (abs(dir.y) > 1.0e-4) {
        float a = (SlabBottom - near.y) / dir.y;
        float b = (SlabTop - near.y) / dir.y;
        t0 = max(t0, min(a, b));
        t1 = min(t1, max(a, b));
    } else if (near.y < SlabBottom || near.y > SlabTop) {
        return 0.0;
    }
    if (t1 <= t0) {
        return 0.0;
    }
    float step = (t1 - t0) / float(SURFACE_STEPS);
    float sum = 0.0;
    for (int k = 0; k < SURFACE_STEPS; k++) {
        sum += hot_air(near + dir * (t0 + (float(k) + 0.5) * step));
    }
    return 1.0 - exp(-sum * step / SURFACE_PATH);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float depth = texture2D(DepthSampler, uv).r;
    vec3 near = unproject(uv, 0.0);
    vec3 dir = normalize(unproject(uv, 1.0) - near);
    float dist = depth >= 1.0 ? FAR_AWAY : length(unproject(uv, depth) - near);

    // The dimension's: looking steeply up or down, through less of the layer of hot air
    float amount = DimStrength * (1.0 - exp(-max(dist - NEAR, 0.0) / FALLOFF)) * (1.0 - 0.6 * abs(dir.y));
    if (HasSurfaces > 0.5) {
        amount = max(amount, surface_amount(near, dir, dist) * SURFACE_BOOST);
    }
    // Less than a twentieth of a pixel: the scene is already there
    if (amount * Amplitude * ScreenSize.y < 0.05) {
        discard;
    }

    vec2 p = vec2(atan(dir.z, dir.x) / (2.0 * PI), asin(clamp(dir.y, -1.0, 1.0)) / PI * 0.5) * CELLS_AROUND;
    vec2 broad = noise(p + vec2(0.0, -Seconds * RISE)) - 0.5;
    vec2 fine = noise(p * 2.0 + vec2(Seconds * 0.4 + 17.0, -Seconds * RISE * 2.3)) - 0.5;
    vec2 n = broad * 1.3 + fine * 0.7;
    // Mostly up and down, as hot air rises; the sideways part a share of the screen's height too
    vec2 offset = vec2(n.x * 0.5 * ScreenSize.y / ScreenSize.x, n.y) * Amplitude * amount;

    vec2 bent = clamp(uv + offset, 0.5 / ScreenSize, 1.0 - 0.5 / ScreenSize);
    float bentDepth = texture2D(DepthSampler, bent).r;
    if (bentDepth < depth && distance_to(bent, bentDepth) < dist * EDGE) {
        bent = uv;
    }
    gl_FragColor = vec4(texture2D(SceneSampler, bent).rgb, 1.0);
}
