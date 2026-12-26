// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/PrecipitationRenderer.java @ fca3d872e7
// 26.x not taken: b8cc8697bf only its view culling is this file; the drops' packing and building are DropRenderer's
// 26.x not taken: 2ba736fe38 the renderer's building off thread, which is ParticleWeather's and DropRenderer's
// 26.x not taken: fca3d872 the quads built in shares are DropRenderer's and DustQuads' here; this file is the view's culling
// 26.x not taken: 532bff1f the motes' building is DropRenderer's and DustMotes' here
// 26.x package: not followed (26.x's Sides is nested in PrecipitationRenderer; here other effects use it as well)

package org.orecruncher.dsurround.effects;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.FloatBuffer;

/**
 * The left, right, bottom and top edges of the view, as planes facing in, relative to the position the world is
 * drawn around (the viewer's, {@code RenderManager.viewerPos}): from the projection and camera matrices the world is
 * drawn with, so the eye's height, a third person camera, view bobbing and the tilt of being hurt are in them. The
 * 26.x line's {@code PrecipitationRenderer.Sides}, from OpenGL's matrices rather than JOML's, and a class of its own:
 * the effects drawn in passes of their own (mist puffs, steam, rings) cull with it too, where 26.x's go through the
 * game's particle engine, which culls them.
 */
public final class ViewSides {

    /**
     * How much wider than the projection the view is taken to be, as a share of its distance (about 3
     * degrees), as 26.x's: what is drawn moves a little with the frame's partial tick after it is checked
     */
    static final float SLACK = 0.05F;

    // Each plane's normal and distance, four floats a plane
    private final float[] planes;

    private ViewSides(final float[] planes) {
        this.planes = planes;
    }

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    /**
     * The sides of the view from the matrices set now: call it while the world is drawn. Render thread only.
     */
    @Nullable
    public static ViewSides ofDrawing() {
        final float[] projection = new float[16], modelView = new float[16];
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, MATRIX);
        MATRIX.get(projection);
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        MATRIX.get(modelView);
        return of(projection, modelView);
    }

    /**
     * From a camera's coordinates to clip space: the projection times the camera matrix, each as OpenGL keeps it
     * (column by column), into {@code clip}
     */
    @Nonnull
    public static float[] clip(final float[] projection, final float[] modelView, @Nonnull final float[] clip) {
        for (int col = 0; col < 4; col++)
            for (int row = 0; row < 4; row++) {
                float sum = 0F;
                for (int k = 0; k < 4; k++)
                    sum += projection[k * 4 + row] * modelView[col * 4 + k];
                clip[col * 4 + row] = sum;
            }
        return clip;
    }

    /**
     * The sides of the view from a projection and camera matrix, each as OpenGL keeps it (column by column); null
     * if they make no view
     */
    @Nullable
    public static ViewSides of(final float[] projection, final float[] modelView) {
        final float[] c = clip(projection, modelView, new float[16]);
        final float[] planes = new float[16];
        // Left (w + x), right (w - x), bottom (w + y), top (w - y): rows of the clip matrix
        final int[] rows = {0, 0, 1, 1};
        final float[] signs = {1F, -1F, 1F, -1F};
        for (int i = 0; i < 4; i++) {
            float nx = c[3] + signs[i] * c[rows[i]];
            float ny = c[7] + signs[i] * c[4 + rows[i]];
            float nz = c[11] + signs[i] * c[8 + rows[i]];
            float d = c[15] + signs[i] * c[12 + rows[i]];
            final float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (!(length > 0F) || Float.isInfinite(length) || Float.isNaN(d))
                return null;
            planes[i * 4] = nx / length;
            planes[i * 4 + 1] = ny / length;
            planes[i * 4 + 2] = nz / length;
            planes[i * 4 + 3] = d / length;
        }
        return new ViewSides(planes);
    }

    /**
     * Whether something reaching no further than {@code margin} from a point relative to the position is inside all
     * four sides
     */
    public boolean contain(final float x, final float y, final float z, final float margin) {
        final float reach = -(margin + SLACK * (Math.abs(x) + Math.abs(y) + Math.abs(z)));
        final float[] p = this.planes;
        for (int i = 0; i < p.length; i += 4) {
            if (p[i] * x + p[i + 1] * y + p[i + 2] * z + p[i + 3] < reach)
                return false;
        }
        return true;
    }
}
