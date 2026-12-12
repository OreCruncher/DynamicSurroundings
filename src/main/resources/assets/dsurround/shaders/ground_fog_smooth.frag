#version 120
// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/ground_fog_smooth.fsh @ d3c3c35165

// Smooths the ground fog drawn at a share of the screen's size (ground_fog_volume), at that size: each pixel blends the
// three by three around it, the nearest counting the most. That smooths away the stipple of each one's steps being
// offset a little differently. Only those that followed a line of sight to about as far as this one's are counted: the
// others saw something else (a tree in front, the sky beside a hill), so blending them in would smear the mist across
// the edge. The composite (ground_fog_composite) then lays it over the scene at full size.
//
// How far each of its pixels' lines of sight went is worked out from the scene's depth (mist_distance), where 26.x's
// march writes it alongside the mist. GLSL 1.20: reads at texel centers, integer arithmetic in floats.

// --- shared: the same in ground_fog_volume.frag, ground_fog_smooth.frag and ground_fog_composite.frag
// (26.x's include/ground_fog.glsl; GroundFogVolumeTests checks they match)

// The frame's values (GroundFogFrame), four to a vector: 26.x's uniform block GroundFogInfo
uniform vec4 Info[8];
// Two rows of the projection's inverse: for a pixel at (x, y, depth) on the screen, how far along the view it is
#define DepthRowZ Info[0]
#define DepthRowW Info[1]
// The screen's size in pixels, which the scene's depth is
#define FullSize Info[2].xy
// The screen's pixels each way for each of the mist's (GroundFogQuality): 1 at the screen's size, 2 at half, 3 at a
// third
#define Scale Info[2].z
// The most steps along a line of sight, for the quality: no more than STEPS
#define MaxSteps Info[2].w
// The camera in the grid's terms: a block to a texel, heights above the grid's base
#define CameraLocal Info[3].xyz
// Where the grid's base is in the world, for noise that stays put as the camera goes up and down
#define BaseY Info[3].w
// Where the grid's first column is in the world, wrapped at WRAP, so the noise stays put as the grid moves
#define NoiseOrigin Info[4].xy
#define GridSize Info[4].z
// The top of the mist anywhere, above the base: nothing is looked for above it
#define MistTop Info[4].w
// How far the mist has drifted, in blocks, and a time in seconds for it to churn
#define Drift Info[5].xyz
#define MistDepth Info[5].w
// Where the mist has thinned to nothing, in blocks from the camera across the ground, and over how many blocks before
// that it thins
#define EdgeFade Info[6].xy
// How quickly the mist hides what is behind it, for each block of it at full thickness looked through
#define Thickness Info[6].z
// Where the distance fog starts and where it hides everything, in blocks
#define FogRange Info[7].xy

// The scene's depth (SceneDepth), a texel a screen pixel
uniform sampler2D DepthSampler;

// How far nothing is: the sky, whose depth is 1 (far), can't be turned into a distance
const float FAR_AWAY = 1.0e6;

// The size of the mist's targets, at a share of the screen's: rounded up (GroundFogFrame.reduced)
vec2 mist_size() {
    return max(ceil(FullSize / Scale), vec2(1.0));
}

// The scene's depth at a screen pixel (whole numbers, within the screen)
float depth_at(vec2 pixel) {
    return texture2D(DepthSampler, (pixel + 0.5) / FullSize).r;
}

// How far along the view the line of sight through a screen pixel goes, in blocks, from the scene's depth there:
// enough to tell whether two pixels looked about as far
float distance_from_depth(float depth, vec2 pixel) {
    if (depth >= 1.0) {
        return FAR_AWAY;
    }
    vec2 uv = (pixel + 0.5) / FullSize;
    vec4 screen = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return min(-dot(DepthRowZ, screen) / dot(DepthRowW, screen), FAR_AWAY);
}

// The same for any screen pixel, reading its depth
float distance_at(vec2 pixel) {
    pixel = clamp(pixel, vec2(0.0), FullSize - 1.0);
    return distance_from_depth(depth_at(pixel), pixel);
}

// The screen pixel one of the mist's stands for: the first of its Scale by Scale (the march looked along its line)
vec2 screen_pixel(vec2 mistPixel) {
    return min(mistPixel * Scale, FullSize - 1.0);
}

// How far along the view one of the mist's pixels' line of sight went: worked out again from the depth, where 26.x's
// march writes it to a target of its own (OpenGL 2.1 has no float targets to count on)
float mist_distance(vec2 mistPixel) {
    return distance_at(screen_pixel(mistPixel));
}
// --- end shared

uniform sampler2D MistSampler;

void main() {
    vec2 at = floor(gl_FragCoord.xy);
    vec2 size = mist_size();

    // The mist around this pixel. Where there is none (the sky, above the mist, a biome without it), nothing is drawn,
    // and how far each looked needn't be worked out: much of the screen, often
    vec4 mists[9];
    vec2 taps[9];
    float anyMist = 0.0;
    for (int k = 0; k < 9; k++) {
        float row = floor(float(k) / 3.0);
        vec2 offset = vec2(float(k) - row * 3.0 - 1.0, row - 1.0);
        taps[k] = clamp(at + offset, vec2(0.0), size - 1.0);
        mists[k] = texture2D(MistSampler, (taps[k] + 0.5) / size);
        anyMist = max(anyMist, mists[k].a);
    }
    if (anyMist <= 0.002) {
        discard;
    }

    // How far each one's line of sight went, and how much further or nearer than this one's, and the least of those
    float here = mist_distance(at);
    float distances[9];
    float differences[9];
    float least = 1e30;
    for (int k = 0; k < 9; k++) {
        distances[k] = mist_distance(taps[k]);
        differences[k] = abs(distances[k] - here);
        least = min(least, differences[k]);
    }

    // How much the distance changes from one to the next here, along a surface: the least change between neighboring
    // ones, so the edge of something in front doesn't count. A surface seen at a slant (the ground, far off) changes a
    // lot from one to the next, and all of it should be blended
    float acrossX = 1e30;
    float acrossY = 1e30;
    for (int j = 0; j < 3; j++) {
        for (int i = 0; i < 2; i++) {
            acrossX = min(acrossX, abs(distances[j * 3 + i + 1] - distances[j * 3 + i]));
            acrossY = min(acrossY, abs(distances[(i + 1) * 3 + j] - distances[i * 3 + j]));
        }
    }
    // The furthest a counted one is, a step each way, times that, and a little more for the depth's precision
    float tolerance = 1.5 * (acrossX + acrossY) + 0.02 * here + 0.05;

    // Counted by how much further from this one's distance than the closest each is. Usually the closest is this one,
    // and those that looked elsewhere drop out. Where none is as far (a strip too thin to be drawn at this size), the
    // closest few are blended
    vec4 sum = vec4(0.0);
    float weights = 0.0;
    for (int k = 0; k < 9; k++) {
        float row = floor(float(k) / 3.0);
        vec2 offset = vec2(float(k) - row * 3.0 - 1.0, row - 1.0);
        float w = exp(-dot(offset, offset) * 0.6) * exp(-(differences[k] - least) / tolerance);
        sum += mists[k] * w;
        weights += w;
    }
    vec4 mist = sum / weights;
    if (mist.a <= 0.002) {
        discard;
    }

    gl_FragColor = mist;
}
