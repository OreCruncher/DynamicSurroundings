// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/frost/FrostRenderer.java @ c09f9a08b1
// 26.x not taken: de723b88da newer Minecraft's render passes and depth copy; an ordinary depth test here

package org.orecruncher.dsurround.effects.frost;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.ARBShaderObjects;
import org.orecruncher.dsurround.config.WindowFrostStyle;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;

/**
 * Draws the frost on windows (ported from the 26.x line): each frosted face as a grid of small quads just off the
 * glass, with the frost texture laid across it in the world's coordinates, so a window of many blocks shows one
 * pattern. Each corner of the grid carries how far the frost has grown there, in its alpha: more near the window's
 * edges, where frost starts, and its bottom, where it gathers, than in its middle. The shader ({@code frost.vert} and
 * {@code frost.frag}) shows the texels of the {@link FrostTexture} that have frosted by then. That is the overall
 * style; along the frame, with snow on the sill, the grid is finer and its corners carry more (see {@link FrameFrost}).
 * Positions are relative to the camera. Render thread only.
 * <p>
 * The quads are built once a client tick ({@link #prepare}), when the frost changes, relative to a block near the
 * player, and each frame moves them to the camera: a face partly frosted is up to 16 quads, and built every frame, one
 * vertex element at a time, a wall of them cost 0.2-0.37 ms of CPU a frame. Written with a {@link QuadWriter}; the
 * 26.x line's builds them every frame.
 */
public final class FrostRenderer {

    // The size of a cell of the grid a face is drawn as, in blocks; finer along the frame, whose band is narrow
    static final float CELL = 0.25F;
    static final float FRAME_CELL = 0.125F;
    // How many blocks the texture covers each way
    static final float TEXTURE_BLOCKS = 4F;
    // How far frost grows past what the face has, at a window's edge, and how far short of it at its middle
    static final float EDGE_AHEAD = 0.6F;
    static final float MIDDLE_BEHIND = 0.6F;
    // The bottom edge counts as nearer than it is: frost gathers at the bottom of a window
    static final float BOTTOM_NEARER = 0.6F;
    // Faces with less frost than this aren't drawn
    static final float MIN_SHOWN = 0.01F;

    private final RenderFailSafe safe = new RenderFailSafe("Window frost couldn't be drawn; it is off from now on");
    private int fog = -1, sampler, lightmap;
    // The quads built by prepare, relative to the origin
    private final QuadWriter quads = new QuadWriter(QuadWriter.Format.PARTICLE);
    private int faces;
    private int originX, originY, originZ;

    /**
     * Whether the frost can be drawn: shaders work here, its shader compiled, and drawing it hasn't failed
     */
    public boolean isAvailable() {
        return !this.safe.isFailed() && Shaders.areShadersSupported() && Shaders.FROST != null;
    }

    /**
     * Builds the quads of the faces within range of a viewer, in a style, for the frames until the next call: after the
     * frost has changed, once a client tick
     */
    public void prepare(@Nonnull final FrostField field, final double viewerX, final double viewerY,
            final double viewerZ, @Nonnull final WindowFrostStyle style) {
        this.originX = Mth.floor(viewerX);
        this.originY = Mth.floor(viewerY);
        this.originZ = Mth.floor(viewerZ);
        this.quads.begin();
        this.faces = build(field, this.quads, viewerX, viewerY, viewerZ, this.originX, this.originY, this.originZ,
                style == WindowFrostStyle.FRAME);
    }

    /**
     * Forgets the quads built: nothing is drawn until the next {@link #prepare}
     */
    public void clearQuads() {
        this.quads.begin();
        this.faces = 0;
    }

    /**
     * Draws the quads built by {@link #prepare} around the camera, with the frost texture bound to the first texture
     * unit, the lightmap to the second, and the blend and depth set
     *
     * @return how many faces were drawn
     */
    @SideOnly(Side.CLIENT)
    public int draw(final double camX, final double camY, final double camZ) {
        if (this.quads.isEmpty())
            return 0;
        final ShaderProgram program = Shaders.FROST;
        try {
            program.use();
            if (this.fog < 0)
                locate(program.getProgramId());
            ARBShaderObjects.glUniform4fARB(this.fog, GlFogState.shaderMode(), 0F, 0F, 0F);
            ARBShaderObjects.glUniform1iARB(this.sampler, 0);
            ARBShaderObjects.glUniform1iARB(this.lightmap, 1);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(this.originX - camX, this.originY - camY, this.originZ - camZ);
                this.quads.draw();
            } finally {
                // Or everything drawn after it would be moved by its origin, and the stack left a level deeper
                GlStateManager.popMatrix();
            }
            program.unUse();
            return this.faces;
        } catch (final Throwable t) {
            this.safe.failed(t);
            return 0;
        }
    }

    private void locate(final int program) {
        this.fog = ARBShaderObjects.glGetUniformLocationARB(program, "Fog");
        this.sampler = ARBShaderObjects.glGetUniformLocationARB(program, "Sampler0");
        this.lightmap = ARBShaderObjects.glGetUniformLocationARB(program, "Lightmap");
    }


    /**
     * Writes the quads of the faces within range of a viewer, relative to an origin, in the particle format, to be
     * drawn with the frost's shader and texture, overall or along the frame
     *
     * @return how many faces were written
     */
    static int build(@Nonnull final FrostField field, @Nonnull final QuadWriter out, final double viewerX,
            final double viewerY, final double viewerZ, final int originX, final int originY, final int originZ,
            final boolean frame) {
        float range = FrostField.RANGE;
        float rangeSq = range * range;
        int[] drawn = {0};
        field.forEachFace(face -> {
            if (face.shown < MIN_SHOWN)
                return;
            final double dx = face.x + 0.5D - viewerX, dy = face.y + 0.5D - viewerY, dz = face.z + 0.5D - viewerZ;
            if (dx * dx + dy * dy + dz * dz > rangeSq)
                return;
            if (frame && FrameFrost.isClear(face))
                return;
            drawFace(out, face, frame, originX, originY, originZ);
            drawn[0]++;
        });
        return drawn[0];
    }

    static void drawFace(@Nonnull final QuadWriter buffer, @Nonnull final FrostFace face, final boolean frame,
            final int baseX, final int baseY, final int baseZ) {
        // Fully frosted, the frost is the same all over, so one quad does: a window frosts fully on cold nights. Along
        // the frame, the middle never frosts
        boolean uniform = !frame && isUniform(face);
        final float cell = frame ? FRAME_CELL : CELL;
        final int cellsU = uniform ? 1 : Math.max(1, Mth.ceil((float) (face.u1 - face.u0) / cell));
        int cellsV = uniform ? 1 : Math.max(1, Mth.ceil((face.v1 - face.v0) / cell));
        final double stepU = (face.u1 - face.u0) / cellsU;
        float stepV = (face.v1 - face.v0) / cellsV;
        // The texture's origin: on a whole number of its repeats, and moved along by an amount of the window's own, so
        // windows side by side don't show the same frost
        final boolean alongX = face.side.getAxis() == EnumFacing.Axis.Z;
        int blockU = alongX ? face.x : face.z;
        float originU = TEXTURE_BLOCKS * Mth.floor(blockU / TEXTURE_BLOCKS);
        float originV = TEXTURE_BLOCKS * Mth.floor(face.y / TEXTURE_BLOCKS);
        int planeBlock = alongX ? face.z : face.x;
        final float offsetU = shift(planeBlock, face.side.getHorizontalIndex());
        final float offsetV = shift(planeBlock, face.side.getHorizontalIndex() + 4);
        final int light = QuadWriter.packedLight(face.light);

        for (int j = 0; j < cellsV; j++) {
            float va = face.v0 + j * stepV, vb = va + stepV;
            for (int i = 0; i < cellsU; i++) {
                final double ua = face.u0 + i * stepU, ub = ua + stepU;
                corner(buffer, face, frame, alongX, ua, va, originU, originV, offsetU, offsetV, baseX, baseY, baseZ, light);
                corner(buffer, face, frame, alongX, ub, va, originU, originV, offsetU, offsetV, baseX, baseY, baseZ, light);
                corner(buffer, face, frame, alongX, ub, vb, originU, originV, offsetU, offsetV, baseX, baseY, baseZ, light);
                corner(buffer, face, frame, alongX, ua, vb, originU, originV, offsetU, offsetV, baseX, baseY, baseZ, light);
            }
        }
    }

    private static void corner(@Nonnull final QuadWriter buffer, @Nonnull final FrostFace face, final boolean frame,
            final boolean alongX, final double u, final float v, final float originU, final float originV,
            final float offsetU, final float offsetV, final int baseX, final int baseY, final int baseZ,
            final int light) {
        final double x = (alongX ? u : face.plane) - baseX;
        final double y = v - baseY;
        final double z = (alongX ? face.plane : u) - baseZ;
        final float texU = (float) (u - originU) / TEXTURE_BLOCKS + offsetU;
        float texV = (originV - v) / TEXTURE_BLOCKS + offsetV;
        final int color = frame ? FrameFrost.color(face, u, v) : overallColor(face, u, v);
        buffer.vertex((float) x, (float) y, (float) z, texU, texV, color, light);
    }

    /**
     * A grid corner's color in the overall style: far from the sides, no snow, not packed (see {@link FrameFrost}), and
     * how far the frost has grown there
     */
    static int overallColor(@Nonnull final FrostFace face, final double u, final float v) {
        return QuadWriter.color(1F, 1F, 0F, grown(face, u, v));
    }

    /**
     * Whether the frost has grown as far as it goes everywhere on a face (see {@link #grown})
     */
    static boolean isUniform(@Nonnull final FrostFace face) {
        return face.shown >= 1F;
    }

    /**
     * How far the frost has grown at a point on a face, 0 to 1: the frost the face has, ahead of that at the window's
     * edges and behind it in its middle
     */
    static float grown(@Nonnull final FrostFace face, final double u, final float v) {
        final float across = (float) Math.min(u - face.edgeU0, face.edgeU1 - u);
        final float edge = Math.min(across, Math.min((v - face.edgeV0) * BOTTOM_NEARER, face.edgeV1 - v));
        float edgeness = 1F - Mth.clamp(edge / FrostFaces.EDGE_REACH, 0F, 1F);
        return Mth.clamp(
                face.shown * (1F + EDGE_AHEAD * edgeness) - MIDDLE_BEHIND * (1F - edgeness) * (1F - face.shown), 0F,
                1F);
    }

    /**
     * An amount, 0 to 1, of a window's own: the same for every face in the plane of the glass
     */
    private static float shift(int plane, int salt) {
        long h = (plane * 0x9E3779B97F4A7C15L) ^ (salt * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFF) / 65536F;
    }
}
