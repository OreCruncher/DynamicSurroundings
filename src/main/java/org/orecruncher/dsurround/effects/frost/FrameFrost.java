// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/frost/FrameFrost.java @ c09f9a08b1

package org.orecruncher.dsurround.effects.frost;

import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;

/**
 * Frost along a window's frame ({@code WindowFrostStyle.FRAME}), from the 26.x line: packed thick where the glass meets
 * the frame, its crystals reaching in, deepest in the corners and at the bottom, while the middle stays clear however
 * cold it gets; and snow banked on the sill, rising into the corners.
 * <p>
 * How far in from the frame a point is comes from its distances to the window's four edges, joined by a soft minimum:
 * near a corner two edges are close, so a corner counts as nearer than either, and the clear middle is rounded rather
 * than a cross. The frost reaches in a share of the window's smaller half, at most {@link #FRAME_DEPTH}, further the
 * more frost there is. The soft minimum is concave over a face (each distance is linear across it), so its least is at
 * one of the face's corners: {@link #isClear} needs only those.
 * <p>
 * Each grid corner's color carries what the shader needs to draw the frost and the snow there (see
 * {@code frost.frag}): red, how far it is from the window's sides, as a share of {@link #SNOW_SIDE_WIDTH}; green, its
 * height over the window's bottom edge, in the snow's heights, over {@link #SNOW_RANGE}; blue, how thickly the frost
 * is packed there; alpha, how far it has grown, as in the overall style. The snow's line is worked out in the shader
 * from those, so it is smooth however coarse the grid. Pure, for tests.
 */
final class FrameFrost {

    // How far in from the frame the frost reaches at most, in blocks, and as a share of the window's smaller half
    static final float FRAME_DEPTH = 0.6F;
    static final float FRAME_SHARE = 0.4F;
    // The share of its reach the frost has with hardly any frost on the window: it starts as a band, not a line
    static final float REACH_START = 0.3F;
    // How soft the minimum of the edges is, in blocks: how round the clear middle's corners are
    static final float SOFTNESS = 0.1F;
    // The bottom edge counts as nearer than it is: frost gathers at the bottom of a window
    static final float BOTTOM_NEARER = 0.75F;
    // How far the frost has grown at the frame with the most frost, past 1 where it is packed thick
    static final float FRAME_PEAK = 1.5F;
    // How far past full growth the frost is packed as thick as it goes
    static final float THICK_RANGE = 0.5F;
    // The snow on the sill: how high it lies with the most frost, in blocks; how much higher it rises into the
    // corners, in its heights, over how far from the window's sides; how much its top rises and falls along the sill,
    // in its heights (as the shader's wobble goes); and the most heights the green channel holds. The shader has the
    // same numbers (a test checks)
    static final float SILL_HEIGHT = 0.1F;
    static final float SNOW_RISE = 1.6F;
    static final float SNOW_SIDE_WIDTH = 0.35F;
    static final float SNOW_WOBBLE = 0.25F;
    static final float SNOW_RANGE = 4F;
    // Less snow than this, in blocks, is none
    static final float MIN_SNOW = 0.004F;

    private FrameFrost() {
    }

    /**
     * How far in from the frame the frost reaches on a face's window, in blocks
     */
    static float reach(@Nonnull final FrostFace face) {
        final float halfU = (float) (face.edgeU1 - face.edgeU0) / 2F;
        final float halfV = (face.edgeV1 - face.edgeV0) / 2F;
        final float most = Math.min(FRAME_DEPTH, FRAME_SHARE * Math.min(halfU, halfV));
        return most * (REACH_START + (1F - REACH_START) * face.shown);
    }

    /**
     * How far in from the frame a point on a face is, in blocks: the soft minimum of its distances to the window's
     * edges, the bottom's shortened
     */
    static float depth(@Nonnull final FrostFace face, final double u, final float v) {
        final float left = (float) (u - face.edgeU0);
        final float right = (float) (face.edgeU1 - u);
        final float bottom = (v - face.edgeV0) * BOTTOM_NEARER;
        final float top = face.edgeV1 - v;
        final float least = Math.min(Math.min(left, right), Math.min(bottom, top));
        final double sum = Math.exp((least - left) / SOFTNESS) + Math.exp((least - right) / SOFTNESS)
                + Math.exp((least - bottom) / SOFTNESS) + Math.exp((least - top) / SOFTNESS);
        return Math.max(0F, least - SOFTNESS * (float) Math.log(sum));
    }

    /**
     * How far the frost has grown at a point, before it is clamped: past 1 where it is packed thick
     */
    private static float growth(final FrostFace face, final double u, final float v) {
        final float reach = reach(face);
        if (reach <= 0F)
            return 0F;
        return FRAME_PEAK * Mth.sqrt(face.shown) * (1F - depth(face, u, v) / reach);
    }

    /**
     * How far the frost has grown at a point on a face, 0 to 1
     */
    static float grown(@Nonnull final FrostFace face, final double u, final float v) {
        final float growth = growth(face, u, v);
        return growth > 0F ? Math.min(growth, 1F) : 0F;
    }

    /**
     * How thickly the frost is packed at a point, 0 to 1: the haze there turns solid toward 1
     */
    static float thickness(@Nonnull final FrostFace face, final double u, final float v) {
        return Mth.clamp((growth(face, u, v) - 1F) / THICK_RANGE, 0F, 1F);
    }

    /**
     * How high the snow on a face's sill lies, in blocks, away from the corners
     */
    static float snowHeight(@Nonnull final FrostFace face) {
        return SILL_HEIGHT * face.shown;
    }

    /**
     * The height of a point over the window's bottom edge, in snow heights, over {@link #SNOW_RANGE}: 1 where there is
     * no snow
     */
    static float snowLevel(@Nonnull final FrostFace face, final float v) {
        final float height = snowHeight(face);
        if (height < MIN_SNOW)
            return 1F;
        return Mth.clamp((v - face.edgeV0) / height / SNOW_RANGE, 0F, 1F);
    }

    /**
     * How far a point is from the window's sides, as a share of {@link #SNOW_SIDE_WIDTH}: where the snow rises
     */
    static float sideShare(@Nonnull final FrostFace face, final double u) {
        final float side = (float) Math.min(u - face.edgeU0, face.edgeU1 - u);
        return Mth.clamp(side / SNOW_SIDE_WIDTH, 0F, 1F);
    }

    /**
     * Whether nothing of the frost or the snow shows on a face: in the middle of a large window
     */
    static boolean isClear(@Nonnull final FrostFace face) {
        final float reach = reach(face);
        final float nearest = Math.min(Math.min(depth(face, face.u0, face.v0), depth(face, face.u1, face.v0)),
                Math.min(depth(face, face.u0, face.v1), depth(face, face.u1, face.v1)));
        if (nearest < reach)
            return false;
        final float height = snowHeight(face);
        return height < MIN_SNOW || face.v0 - face.edgeV0 >= height * (1F + SNOW_RISE + SNOW_WOBBLE);
    }

    /**
     * The color of a grid corner, for the shader
     */
    static int color(@Nonnull final FrostFace face, final double u, final float v) {
        return QuadWriter.color(sideShare(face, u), snowLevel(face, v), thickness(face, u, v), grown(face, u, v));
    }
}
