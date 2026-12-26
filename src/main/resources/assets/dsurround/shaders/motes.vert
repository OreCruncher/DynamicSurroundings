#version 130
// This file is part of Dynamic Surroundings, licensed under the MIT License (MIT). Copyright (c) OreCruncher
// 26.x source: common/src/main/resources/assets/dsurround/shaders/core/precipitation_gpu.vsh @ 9c8a959433
// 26.x not taken: 532bff1f0f rain, snow and puffs of dust, here drops.vert's (rain, snow) or the CPU's (puffs)
// 26.x not taken: 532bff1f0f the record from a texel buffer by the vertex's index: an instanced attribute here
//
// A dust storm's motes with their grains made on the GPU (GpuMotes): each mote's record is uploaded once a tick and
// drawn instanced, 64 vertices a mote, and this makes each of its DustMotes.GRAINS grains for the frame's camera and
// partial tick, as DropRenderer.buildMotes does on the CPU (whose math this follows step for step; keep them alike,
// DustMotesTests holds the constants to the Java). GLSL 1.30, past this line's OpenGL 2.1 for the integer hash:
// GpuMotes asks for it first, and the motes are written on the CPU without it. The fixed-function matrices and fog
// are still there, as the context isn't a core one.

// Which grain and corner of its mote this vertex is: the same 64 for every mote
#define GRAIN gl_Vertex.x
#define CORNER gl_Vertex.y

// The mote, once for all its vertices. xyz: where it was last tick, from the anchor the motes were packed around;
// w: ticks old
in vec4 Mote0;
// xyz: how far it has moved since; w: ticks under cover (0 in the open)
in vec4 Mote1;
// x: its lifetime in ticks; y: its fixed random number, 0 to 1 (its seed, DustMotes.seed); z: packed light, brightened
// (DustMotes.brightened), and w: the dust's color, 0xRRGGBB, both as whole numbers (PackedDrops.whole)
in vec4 Mote2;

// xyz: the anchor from the camera; w: the partial tick
uniform vec4 Offset;
// The camera's left and up, as particles are turned
uniform vec3 Left;
uniform vec3 Up;
// Where the camera's eye is, relative to the viewer's feet that positions are relative to
uniform vec3 Eye;
// x: the field's radius; y: how wide a pixel is a block from the camera (0 if not known)
uniform vec4 Field;

out vec2 lightCoord;
out vec4 vertexColor;

// DustMotes' and DropRenderer's, and PrecipitationField's
const int GRAINS = 16;
const float CLUSTER_RADIUS = 0.8;
const float CLUSTER_REACH = CLUSTER_RADIUS * 1.7321;
const float MOTE_MIN_HALF_SIZE = 0.006;
const float MOTE_HALF_SIZE_RANGE = 0.006;
const float MOTE_ALPHA = 0.9;
const float MOTE_NEAR_HIDDEN = 0.2;
const float MOTE_NEAR_FADE = 0.3;
const float MOTE_FADE = 10.0;
const float DUST_COVER_TICKS = 30.0;
const float EDGE_FADE = 2.0;
// DustMotes.SHADES and WEIGHTS
const vec3 SHADES[5] = vec3[5](vec3(1.0), vec3(0.75), vec3(0.63), vec3(0.25), vec3(0.32, 0.29, 0.16));
const uint WEIGHTS[5] = uint[5](28u, 38u, 21u, 4u, 27u);
const uint WEIGHT_TOTAL = 118u;

// DustMotes.hash
uint hash(uint seed, uint grain, uint value) {
    uint x = (seed * uint(GRAINS) + grain) * 5u + value;
    x ^= x >> 16u;
    x *= 0x7FEB352Du;
    x ^= x >> 15u;
    x *= 0x846CA68Bu;
    x ^= x >> 16u;
    return x;
}

// DustMotes.unit
float unit(uint h) {
    return float(h & 0xFFFFFFu) / 16777216.0;
}

// DustMotes.shadeFor
int shadeFor(uint h) {
    uint roll = h % WEIGHT_TOTAL;
    for (int shade = 0; shade < 4; shade++) {
        if (roll < WEIGHTS[shade])
            return shade;
        roll -= WEIGHTS[shade];
    }
    return 4;
}

void hide() {
    // Not drawn: the whole quad is clipped
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    gl_FogFragCoord = 0.0;
    lightCoord = vec2(0.0);
    vertexColor = vec4(0.0);
}

void main() {
    float partialTick = Offset.w;
    uint grain = uint(GRAIN + 0.5);
    int corner = int(CORNER + 0.5);
    vec3 p = Mote0.xyz + partialTick * Mote1.xyz + Offset.xyz;

    // PrecipitationField.fade, for a mote, and the field's edge
    float age = Mote0.w + partialTick;
    float fade = clamp(min(age, Mote2.x - age) / MOTE_FADE, 0.0, 1.0);
    if (Mote1.w > 0.0)
        fade *= clamp(1.0 - (Mote1.w - 1.0 + partialTick) / DUST_COVER_TICKS, 0.0, 1.0);
    fade *= clamp((Field.x - length(p.xz)) / EDGE_FADE, 0.0, 1.0);

    uint seed = uint(Mote2.y * 16777216.0);
    float halfSize = MOTE_MIN_HALF_SIZE + MOTE_HALF_SIZE_RANGE * unit(hash(seed, grain, 4u));
    // Grains under half a pixel across where the mote is are left out, as the CPU leaves them out
    float smallest = Field.y * max(0.0, length(p - Eye) - CLUSTER_REACH) * 0.25;
    vec3 g = p + (vec3(unit(hash(seed, grain, 0u)), unit(hash(seed, grain, 1u)), unit(hash(seed, grain, 2u))) * 2.0
            - 1.0) * CLUSTER_RADIUS;
    // DropRenderer.moteNearFade: grains close by are not drawn
    fade *= clamp((length(g - Eye) - MOTE_NEAR_HIDDEN) / MOTE_NEAR_FADE, 0.0, 1.0);
    if (fade <= 0.0 || halfSize < smallest) {
        hide();
        return;
    }

    // An upright square grain facing the camera, in a shade of the dust's color (DropRenderer.billboard)
    int dust = int(Mote2.w);
    vec3 tint = vec3(float((dust >> 16) & 0xFF), float((dust >> 8) & 0xFF), float(dust & 0xFF)) / 255.0;
    vec3 a = Left * halfSize;
    vec3 b = Up * halfSize;
    vec3 position;
    if (corner == 0)
        position = g - a - b;
    else if (corner == 1)
        position = g - a + b;
    else if (corner == 2)
        position = g + a + b;
    else
        position = g + a - b;

    vec4 eye = gl_ModelViewMatrix * vec4(position, 1.0);
    gl_Position = gl_ProjectionMatrix * eye;
    gl_FogFragCoord = length(eye.xyz);
    int light = int(Mote2.z);
    // As vanilla's lightmap texture matrix: a sixteenth of the packed light, at the middle of a texel
    lightCoord = (vec2(float(light & 0xFFFF), float(light >> 16)) + 8.0) / 256.0;
    vertexColor = vec4(tint * SHADES[shadeFor(hash(seed, grain, 3u))], MOTE_ALPHA * fade);
}
