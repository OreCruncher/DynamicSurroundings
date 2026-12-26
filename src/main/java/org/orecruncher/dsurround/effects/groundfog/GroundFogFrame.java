// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/groundfog/GroundFogFrame.java @ 5666d29845

package org.orecruncher.dsurround.effects.groundfog;

import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;
import org.lwjgl.util.vector.Vector4f;
import org.orecruncher.dsurround.config.GroundFogQuality;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;

/**
 * The values the ground fog's passes share for a frame (the shaders' {@code Info}), and how the grid is laid out in its
 * texture, worked out with no GPU in sight: {@link GroundFogVolume} only uploads them (the matrix, then the vectors,
 * four floats each) and the texels.
 * <p>
 * 26.x's uniform block is an array of vec4s here (GLSL 1.20 has no blocks), which each shader names the parts of, as
 * the block's vec3s and vec2s are laid out with the floats after them in one vector. One more vector than 26.x's: the
 * distance fog's start and end, which 26.x's shader reads from the game's fog. 1.12.2's depth runs -1 to 1, always.
 * The matrices are relative to the place the world was drawn around (the viewer's position): the inverse is moved to
 * the eye, which the camera's own matrix puts above it, or behind it in third person, so lines of sight start there.
 */
public final class GroundFogFrame {

    /**
     * Vectors after the matrix
     */
    public static final int VECTORS = 8;

    // Where some of the values are, as indexes into vec4s, for tests
    static final int CAMERA = 12;
    static final int NOISE_ORIGIN = 16;
    static final int TOP = 19;
    static final int FADE = 24;
    static final int THICKNESS = 26;
    static final int FOG = 28;

    private final Matrix4f invViewProj;
    private final float[] vec4s;

    private GroundFogFrame(@Nonnull Matrix4f invViewProj, @Nonnull float[] vec4s) {
        this.invViewProj = invViewProj;
        this.vec4s = vec4s;
    }

    /**
     * Turns a pixel's place on the screen and its depth back into a place, from the eye
     */
    @Nonnull
    public Matrix4f invViewProj() {
        return this.invViewProj;
    }

    /**
     * The rest, four floats to a vector
     */
    @Nonnull
    public float[] vec4s() {
        return this.vec4s;
    }

    /**
     * @param originX    where the world was drawn around (the viewer's position)
     * @param baseY      the grid's base: heights in its texture are from here
     * @param highest    the highest ground under any mist (see {@link #texel})
     * @param projection the frame's projection, view bobbing in it
     * @param modelView  the camera's matrix: its rotation, and where the eye is from the origin
     * @param width      the size in pixels of the scene the mist is laid over
     * @param strength   how thick the mist is, 0 to 1, from the conditions
     * @param driftX     how far the mist's noise has drifted with the wind, in blocks
     * @param seconds    for the noise's slow churn
     * @param fogStart   where the distance fog starts, in blocks, and {@code fogEnd} where it hides everything
     * @return null if the matrices can't be inverted, or no line of sight reaches the mist: the camera more than the
     * march's reach above its top, or what of it is in reach out of view (looking up from above it)
     */
    public static GroundFogFrame of(GroundFogField field, double originX, double originY, double originZ, int baseY,
                                    float highest, Matrix4f projection, Matrix4f modelView, int width, int height,
                                    GroundFogQuality quality, float strength, float driftX, float driftZ, float seconds,
                                    float fogStart, float fogEnd) {
        var invView = Matrix4f.invert(modelView, null);
        var invProj = Matrix4f.invert(projection, null);
        var invViewProj = Matrix4f.invert(Matrix4f.mul(projection, modelView, null), null);
        if (invView == null || invProj == null || invViewProj == null)
            return null;
        // The eye, from the origin, and the inverse moved to start there
        var eye = new Vector3f(invView.m30, invView.m31, invView.m32);
        var toEye = new Matrix4f().translate(new Vector3f(-eye.x, -eye.y, -eye.z));
        invViewProj = Matrix4f.mul(toEye, invViewProj, null);
        double camX = originX + eye.x, camY = originY + eye.y, camZ = originZ + eye.z;

        float top = highest + GroundFogVolume.MIST_DEPTH;
        // Every line of sight would start its march past its end (ground_fog_volume.frag, from above the mist): nothing
        // to draw, and no three passes over the screen to draw it
        if (camY - top > GroundFogVolume.MAX_DISTANCE)
            return null;
        if (!inView(Matrix4f.mul(projection, modelView, null), eye, (float) (top - originY)))
            return null;
        // The mist thins to nothing a block inside the area's edge, from where the camera is: beyond that, the field has
        // no cells (see GroundFogField.prepare)
        float fadeWidth = field.radius() * GroundFogField.EDGE_FADE;

        var v = new float[VECTORS * 4];
        put(v, 0, invProj.m02, invProj.m12, invProj.m22, invProj.m32);
        put(v, 1, invProj.m03, invProj.m13, invProj.m23, invProj.m33);
        put(v, 2, width, height, quality.scale(), quality.maxSteps());
        // The camera, in the grid's terms: a block to a texel, heights from the base; and where the base is in the world,
        // so the noise stays put as the camera goes up and down. Not wrapped: heights are small, and a wrap would shift
        // the noise
        put(v, 3, (float) (camX - field.cellX(0)), (float) (camY - baseY), (float) (camZ - field.cellZ(0)), baseY);
        put(v, 4, Math.floorMod(field.cellX(0), GroundFogVolume.NOISE_WRAP), Math.floorMod(field.cellZ(0), GroundFogVolume.NOISE_WRAP),
                field.size(), top - baseY);
        put(v, 5, driftX, driftZ, seconds, GroundFogVolume.MIST_DEPTH);
        put(v, 6, field.radius() - 1F, fadeWidth, GroundFogVolume.THICKNESS * strength, 0F);
        put(v, 7, fogStart, Math.max(fogEnd, fogStart + 1F), 0F, 0F);
        return new GroundFogFrame(invViewProj, v);
    }

    /**
     * Whether any of the mist a line of sight can reach may be in view: the box from the march's reach below the eye
     * up to the mist's top, as far around the eye as the march reaches, not wholly outside one side of the view. A box
     * round a sphere, so it errs toward drawing.
     *
     * @param viewProj the frame's projection and the camera's matrix, from the origin
     * @param eye      the eye, from the origin
     * @param top      the mist's top, from the origin
     */
    static boolean inView(Matrix4f viewProj, Vector3f eye, float top) {
        float reach = GroundFogVolume.MAX_DISTANCE;
        float low = eye.y - reach;
        if (top <= low)
            return false;
        // Each side of the view (x, y, z each below -w or above w): the corners outside it
        int[] outside = new int[6];
        var corner = new Vector4f();
        for (int i = 0; i < 8; i++) {
            corner.set(eye.x + ((i & 1) == 0 ? -reach : reach), (i & 2) == 0 ? low : top,
                    eye.z + ((i & 4) == 0 ? -reach : reach), 1F);
            var clip = Matrix4f.transform(viewProj, corner, null);
            float w = clip.w;
            if (clip.x < -w) outside[0]++;
            if (clip.x > w) outside[1]++;
            if (clip.y < -w) outside[2]++;
            if (clip.y > w) outside[3]++;
            if (clip.z < -w) outside[4]++;
            if (clip.z > w) outside[5]++;
        }
        for (int count : outside)
            if (count == 8)
                return false;
        return true;
    }

    private static void put(float[] v, int vector, float x, float y, float z, float w) {
        int i = vector * 4;
        v[i] = x;
        v[i + 1] = y;
        v[i + 2] = z;
        v[i + 3] = w;
    }

    /**
     * The size of the mist's targets for a screen's size, drawn at a share of it: rounded up, so they cover it all.
     * The shaders work it out the same way.
     */
    public static int reduced(int size, int scale) {
        return Math.max(1, (size + scale - 1) / scale);
    }

    /**
     * The lowest the smoothed ground is anywhere in the grid
     */
    static float lowestGround(GroundFogField field) {
        int size = field.size();
        float lowest = Float.POSITIVE_INFINITY;
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++)
                lowest = Math.min(lowest, field.smoothHeight(i, j));
        return lowest;
    }

    /**
     * A column's texel in the grid's texture, as ABGR: red the smoothed ground's height above the base in whole blocks
     * and alpha the part of a block over, green the mist's thickness, blue the block and sky light
     */
    static int texel(GroundFogField field, int i, int j, int baseY) {
        float above = Mth.clamp(field.smoothHeight(i, j) - baseY, 0F, 255.99F);
        int r = Mth.floor(above);
        int a = Mth.clamp(Math.round((above - r) * 255F), 0, 255);
        int g = Mth.clamp(Math.round(field.density(i, j) * 255F), 0, 255);
        int light = field.light(i, j);
        // Block light and sky light, 0 to 15 each, together in a byte
        int b = ((light >> 4) & 0xF) << 4 | ((light >> 20) & 0xF);
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    /**
     * An ABGR texel as ARGB, as 1.12.2 uploads its textures (BGRA, a byte at a time from the lowest)
     */
    static int argb(int abgr) {
        return (abgr & 0xFF00FF00) | ((abgr >> 16) & 0xFF) | ((abgr & 0xFF) << 16);
    }

    /**
     * The highest ground under any mist in the grid, in blocks; negative infinity if there is no mist
     */
    static float highestUnderMist(GroundFogField field) {
        int size = field.size();
        float highest = Float.NEGATIVE_INFINITY;
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++)
                if (field.density(i, j) > 0F)
                    highest = Math.max(highest, field.smoothHeight(i, j));
        return highest;
    }
}
