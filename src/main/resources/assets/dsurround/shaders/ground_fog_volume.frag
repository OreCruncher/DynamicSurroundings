#version 120
// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/ground_fog_volume.fsh @ d3c3c35165

// Ground fog as a volume. Each pixel follows its line of sight from the camera to what it shows (from a copy of the
// scene's depth) and adds up the mist along the way, a few steps through the part of it low enough to be in the mist.
// The mist lies in the lowest MistDepth blocks over the ground, thickest at the ground; how thick depends on the
// column's biome (the grid's green), and drifting noise breaks it into patches and wisps. It is lit by the lightmap
// where the mist looked through lies, on the whole, and fades out where the distance fog takes over.
//
// Drawn at a share of the screen's size, to its own target (GroundFogVolume): a pixel for each Scale by Scale of the
// screen's (two by two at Fancy), following the line of sight to the first of them. The color is multiplied by the
// alpha already, for blending smoothly when the composite (ground_fog_composite) lays it over the scene.
//
// The grid: a texel a column, the camera's column at its middle. Red is the ground's height above a base below the
// camera in whole blocks, alpha the part of a block over; the ground is smoothed over a few blocks, so the mist banks
// up against a step and thins toward a ledge. Green is the mist's thickness, blue the block and sky light (16 each).
//
// 26.x's shader in GLSL 1.20: texelFetch and textureSize are reads at texel centers and sizes worked out, integer
// arithmetic is in floats, 26.x's noise2 is noise_rg (noise2 is a GLSL 1.20 built-in), the distance fog is the game's
// linear fog, and 1.12.2's depth runs the usual way (near 0, the sky 1). The scene's distance isn't written alongside:
// the smoothing and composite work it out again.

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

// From the screen to positions relative to the eye, as the world was drawn (view bobbing and all)
uniform mat4 InvViewProj;
uniform sampler2D FogGrid;
uniform sampler2D Lightmap;
uniform sampler2D NoiseSampler;

// The most steps along a line of sight, and the fewest: a short stretch through the mist (looking down into it close
// by) needs fewer, about STEPS_PER_BLOCK for each block of it
const int STEPS = 24;
const int MIN_STEPS = 8;
// The stretches of the steps the mist is lit in, each where its mist is on the whole
const int LIGHT_POINTS = 3;
const float STEPS_PER_BLOCK = 2.0;
// Once this much mist has been looked through (at Thickness), what is behind it is 99% hidden: the rest of the line
// of sight can't change the pixel
const float OPAQUE = 4.6;
const float MAX_DISTANCE = 48.0;
const vec3 MIST_COLOR = vec3(0.92, 0.93, 0.95);
// How far below the smoothed ground mist is still found: it may be a block above the ground itself (see
// GroundFogField.SMOOTH_ABOVE), so this much below it is still over the ground
const float UNDER_GROUND = 1.1;
// Where things are east-west and north-south is wrapped at this many blocks (GroundFogVolume.NOISE_WRAP)
const float WRAP = 4620.0;
// The noise texture's size, which it repeats at (GroundFogVolume.NOISE_SIZE): where things are is wrapped at a
// whole number of these cells for each noise (WRAP), so a wrap lands on the same noise
const float NOISE_SIZE = 60.0;
// How far, in blocks, the swirling pushes the wisps about
const float SWIRL = 3.0;
// How much the wisps change with height. Small: much more and they lean steeply, so the clear patches seem to move as
// the camera rises and falls through the mist (seen from above, the tops of the wisps; from inside, their lower parts)
const float WISP_LEAN = 0.1;
// Detail is only seen where the steps along the line of sight are short enough to follow it: a step longer than about
// half of it lands somewhere different in it for each pixel, which shows as a stipple. So each fades to its average
// between these step lengths, in blocks: the wisps (3.5 blocks across) and the tufts (1.75)
const vec2 WISP_FADE = vec2(1.5, 3.0);
const vec2 TUFT_FADE = vec2(0.75, 1.75);
// The wisps also fade to their average between these distances from the camera, in blocks. Seen from low down, the gaps
// between them are squashed into stripes further off; real mist reads as an even haze there
const vec2 WISP_DISTANCE = vec2(12.0, 30.0);
// The share of the mist left in a gap between the wisps: a thinner place rather than a hole
const float WISP_FLOOR = 0.25;
// The wisps' average, with that floor: what they are scaled by to leave the mist as thick on average as without it
const float WISP_MEAN = 0.5 * (1.0 + WISP_FLOOR);
// How much the tufts thin and thicken the mist, either way: they leave it as thick on average
const float FINE_DEPTH = 0.45;

// How the steps lengthen along the line of sight: how far along it, 0 to 1, a share of the steps reaches, as that share
// to the power 1.5. Over the furthest 48 blocks, the first step is under half a block and the last 3 blocks
float spread(float share) {
    return share * sqrt(share);
}

// How much of the mist this far off shows through the distance fog: all of it before the fog starts, none past where it
// ends
float fog_fade(float distance) {
    float fog = clamp((distance - FogRange.x) / (FogRange.y - FogRange.x), 0.0, 1.0);
    return 1.0 - smoothstep(0.0, 1.0, fog);
}

// Smooth value noise, 0 to 1, a cell to a texel of the noise texture, repeating every NOISE_SIZE cells (26.x's
// noise.glsl). The texture is read between texels in a straight line; moving the point within its cell along an S-curve
// first rounds that off, as working out the four corners would, in one read
float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return texture2D(NoiseSampler, (cell + f + 0.5) / NOISE_SIZE).r;
}

// Two independent smooth value noises at the same point, from the texture's red and green, for the price of one read
vec2 noise_rg(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return texture2D(NoiseSampler, (cell + f + 0.5) / NOISE_SIZE).rg;
}

// A column's light, from the lightmap
vec3 columnLight(vec2 cell) {
    cell = clamp(cell, vec2(0.0), vec2(GridSize - 1.0));
    float lightCoords = floor(texture2D(FogGrid, (cell + 0.5) / GridSize).b * 255.0 + 0.5);
    float block = floor(lightCoords / 16.0);
    float sky = lightCoords - block * 16.0;
    return texture2D(Lightmap, (vec2(block, sky) + 0.5) / 16.0).rgb;
}

// The light at a point, blended between the four nearest columns: one column's alone changes at each block's edge,
// which shows as straight-edged patches where the light changes (under trees, beside a wall). The block and sky light
// are packed together, so they can't be blended in the grid; their colors are
vec3 lightAt(vec2 xz) {
    vec2 q = xz - 0.5;
    vec2 cell = floor(q);
    vec2 f = q - cell;
    vec3 near = mix(columnLight(cell), columnLight(cell + vec2(1.0, 0.0)), f.x);
    vec3 far = mix(columnLight(cell + vec2(0.0, 1.0)), columnLight(cell + vec2(1.0, 1.0)), f.x);
    return mix(near, far, f.y);
}

// The mist at a point, in the grid's terms, fromCamera blocks along the line of sight, sampled for a step of stepLength
// blocks
float mist(vec3 p, float fromCamera, float stepLength) {
    if (p.x < 0.0 || p.z < 0.0 || p.x >= GridSize || p.z >= GridSize) {
        return 0.0;
    }
    // The ground and the thickness, blended smoothly between columns: the mist's top rounds off over a ledge rather
    // than showing each column's square corner. Below the blended ground (near the foot of a step) is at the ground:
    // nothing solid is reached, as the line of sight ends at the first block
    vec4 smoothed = texture2D(FogGrid, p.xz / GridSize);
    // No mist in this column (or the columns it is blended with): nothing more to work out
    if (smoothed.g <= 0.0) {
        return 0.0;
    }
    float above = p.y - (smoothed.r * 255.0 + smoothed.a);
    // The smoothed ground is never more than a block above the ground itself: further below it than that is in the
    // ground or under it (a cave, beneath an overhang), where the surface's mist doesn't reach
    if (above > MistDepth || above < -UNDER_GROUND) {
        return 0.0;
    }
    above = max(above, 0.0);
    // Thinning toward the edge of the area, from where the camera is
    float edge = clamp((EdgeFade.x - length(p.xz - CameraLocal.xz)) / EdgeFade.y, 0.0, 1.0);
    if (edge <= 0.0) {
        return 0.0;
    }
    // Thickest at the ground, thinning to nothing at the top: to the power 1.5
    float below = 1.0 - above / MistDepth;
    float profile = below * sqrt(below);
    // Large slow patches it gathers in, and wisps drifting and churning across them, a little different at each
    // height; both where the point is in the world, so they stay put as the camera moves
    vec2 at = p.xz + NoiseOrigin - Drift.xy;
    float patches = 0.35 + 0.65 * smoothstep(0.25, 0.75, noise(at / 11.0 + vec2(Drift.z * 0.02, 0.0)));
    float m = smoothed.g * edge * profile * patches;
    // Where the steps are too long for the wisps and tufts, or (the wisps) further off, they are only their average:
    // their noise needn't be read. Often, as the steps lengthen with distance
    float wispDetail = (1.0 - smoothstep(WISP_FADE.x, WISP_FADE.y, stepLength))
            * (1.0 - smoothstep(WISP_DISTANCE.x, WISP_DISTANCE.y, fromCamera));
    float tuftDetail = 1.0 - smoothstep(TUFT_FADE.x, TUFT_FADE.y, stepLength);
    if (wispDetail <= 0.0 && tuftDetail <= 0.0) {
        return m * 0.5;
    }
    // The wisps are pushed about by a slowly changing field, so they curl and eddy rather than only sliding along
    // Both of its directions from one read: two independent noises at the same point (noise_rg)
    vec2 swirl = noise_rg(at / 7.0 + vec2(Drift.z * 0.04, 0.0)) - 0.5;
    // Never clearing entirely between them, and scaled so the mist is as thick on average as without the floor. Half,
    // their average, where the steps are too long for them, and further off
    float wisp = 0.5;
    if (wispDetail > 0.0) {
        float wisps = noise((at + swirl * SWIRL) / 3.5 + vec2((p.y + BaseY) * WISP_LEAN, Drift.z * 0.09));
        wisp = mix(0.5, 0.5 * mix(WISP_FLOOR, 1.0, smoothstep(0.2, 0.8, wisps)) / WISP_MEAN, wispDetail);
    }
    m *= wisp;
    // Close by, small tufts within the wisps, churning faster and changing more with height, so the mist near the
    // camera has texture and keeps changing where it is rather than only sliding past
    if (m > 0.0 && tuftDetail > 0.0) {
        float tufts = noise((at + swirl * SWIRL) / 1.75 + vec2((p.y + BaseY) * 0.3, Drift.z * 0.25));
        m *= 1.0 + tuftDetail * FINE_DEPTH * (tufts * 2.0 - 1.0);
    }
    return m;
}

// The mist seen along the line of sight from the camera, the way dir goes for length_ blocks
vec4 mist_along(vec3 dir, float length_) {
    if (length_ <= 0.0) {
        return vec4(0.0);
    }
    vec3 start = CameraLocal;

    // Only the part of the line low enough to be in the mist
    float t0 = 0.0;
    float t1 = min(length_, MAX_DISTANCE);
    if (start.y > MistTop) {
        if (dir.y >= 0.0) {
            return vec4(0.0);
        }
        t0 = (MistTop - start.y) / dir.y;
    } else if (dir.y > 0.0) {
        t1 = min(t1, (MistTop - start.y) / dir.y);
    }
    if (t1 <= t0) {
        return vec4(0.0);
    }

    // Stepping through, offset a little per pixel so the steps don't show as bands: interleaved gradient noise, which
    // spreads the offsets evenly between neighboring pixels rather than at random, so it shows as less grain. The
    // steps lengthen with distance (spread): short close by, where the wisps and tufts are seen, and long further
    // off, where only the patches are. Steps too long for what they pass over show as a stipple
    float span = t1 - t0;
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float amount = 0.0;
    // Where the mist passed is, on the whole, in each of LIGHT_POINTS stretches of the steps: the points along the way,
    // each counted by how much mist is there, and how much mist that is
    vec3 mistSums[LIGHT_POINTS];
    float amounts[LIGHT_POINTS];
    for (int s = 0; s < LIGHT_POINTS; s++) {
        mistSums[s] = vec3(0.0);
        amounts[s] = 0.0;
    }
    float stepCount = clamp(ceil(span * STEPS_PER_BLOCK), float(MIN_STEPS), min(MaxSteps, float(STEPS)));
    // How far along the line, 0 to 1, this step begins: where the last ended
    float stepStart = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float fi = float(i);
        if (fi >= stepCount || amount * Thickness > OPAQUE) {
            break;
        }
        float t = t0 + span * spread((fi + jitter) / stepCount);
        float stepEnd = spread((fi + 1.0) / stepCount);
        float stepLength = span * (stepEnd - stepStart);
        stepStart = stepEnd;
        vec3 p = start + dir * t;
        float m = mist(p, t, stepLength);
        amount += m * stepLength;
        int stretch = int(min(floor(fi * float(LIGHT_POINTS) / stepCount), float(LIGHT_POINTS - 1)));
        for (int s = 0; s < LIGHT_POINTS; s++) {
            if (s == stretch) {
                mistSums[s] += p * (m * stepLength);
                amounts[s] += m * stepLength;
            }
        }
    }
    float alpha = 1.0 - exp(-amount * Thickness);
    if (alpha <= 0.002) {
        return vec4(0.0);
    }

    // Lit where the mist passed is on the whole, in each stretch, blended by how much each is seen: as much as it
    // hides, less what the mist in front of it hides. Not at any one point along the way: each pixel's steps are offset
    // a little differently, and where the light changes from block to block (around a torch) neighboring pixels would
    // be lit from different columns, which shows as a stipple. And not at one place for the whole line of sight: where
    // the light changes along it (from a torch's to the moon's), that shows as bands by distance
    vec3 light = vec3(0.0);
    float seen = 0.0;
    float hiddenBefore = 0.0;
    for (int s = 0; s < LIGHT_POINTS; s++) {
        if (amounts[s] > 0.0) {
            float shows = exp(-hiddenBefore * Thickness) * (1.0 - exp(-amounts[s] * Thickness));
            light += lightAt(mistSums[s].xz / amounts[s]) * shows;
            seen += shows;
        }
        hiddenBefore += amounts[s];
    }
    light /= max(seen, 1e-6);
    alpha *= fog_fade(t0 + (t1 - t0) * 0.5);
    return vec4(MIST_COLOR * light * alpha, alpha);
}

void main() {
    // The screen's pixel this one stands for: the first of its Scale by Scale (the smoothing and composite read the
    // same)
    vec2 pixel = screen_pixel(floor(gl_FragCoord.xy));
    float depth = depth_at(pixel);
    vec2 screenNdc = (pixel + 0.5) / FullSize * 2.0 - 1.0;
    // The way the line of sight goes, from a point on it on the far plane, and how far it goes: as far as can be
    // through the sky. Not from a point near the camera: view bobbing moves the eye a few hundredths of a block in the
    // projection, as much as the near plane is from it, which would turn the line wildly
    vec4 farPoint = InvViewProj * vec4(screenNdc, 1.0, 1.0);
    vec3 dir = normalize(farPoint.xyz / farPoint.w);
    float length_ = FAR_AWAY;
    if (depth < 1.0) {
        vec4 viewed = InvViewProj * vec4(screenNdc, depth * 2.0 - 1.0, 1.0);
        length_ = length(viewed.xyz / viewed.w);
    }
    gl_FragColor = mist_along(dir, length_);
}
