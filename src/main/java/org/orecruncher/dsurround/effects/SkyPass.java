// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Matrix4f;
import org.orecruncher.lib.gfx.OpenGlState;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.FloatBuffer;

/**
 * What the passes drawn over the sky (the rainbow, the halo) share, as the cinematic aurora draws: a quad over the whole
 * screen on the far plane, tested less-or-equal against the depth buffer so it shows only where nothing but the sky was
 * drawn (the world and the clouds hide it), its light laid "over" what is there (premultiplied: added, covering part of
 * it). The shader turns a pixel back into a direction with the inverse of GL's projection and modelview as the world
 * was drawn, taken here at RenderWorldLastEvent. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class SkyPass {

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer VECTORS = BufferUtils.createFloatBuffer(64);

    private SkyPass() {
    }

    /**
     * From the screen back to directions from the camera: the inverse of GL's projection and modelview now, as the
     * world was drawn (view bobbing and all), or null if it has none
     */
    @Nullable
    public static FloatBuffer inverseViewProjection() {
        final Matrix4f projection = glMatrix(GL11.GL_PROJECTION_MATRIX);
        final Matrix4f view = glMatrix(GL11.GL_MODELVIEW_MATRIX);
        final Matrix4f inverse = Matrix4f.mul(projection, view, null);
        if (inverse.invert() == null)
            return null;
        MATRIX.clear();
        inverse.store(MATRIX);
        MATRIX.flip();
        return MATRIX;
    }

    /**
     * One of GL's matrices as set now ({@code GL_PROJECTION_MATRIX}, {@code GL_MODELVIEW_MATRIX})
     */
    @Nonnull
    public static Matrix4f glMatrix(final int which) {
        MATRIX.clear();
        GL11.glGetFloat(which, MATRIX);
        final Matrix4f m = new Matrix4f();
        m.load(MATRIX);
        return m;
    }

    /**
     * Sets the state for the pass, saving what was set first: pass the result to {@link #end}
     */
    @Nonnull
    public static OpenGlState begin() {
        final OpenGlState state = OpenGlState.push();
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.ONE);
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(false);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
        return state;
    }

    /**
     * Puts back what {@link #begin} saved
     */
    public static void end(@Nonnull final OpenGlState state) {
        GlStateManager.depthMask(true);
        OpenGlState.pop(state);
    }

    /**
     * Draws the quad, its corners in clip space (the shaders put it on the far plane)
     */
    public static void quad() {
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buffer.pos(-1, -1, 0).endVertex();
        buffer.pos(1, -1, 0).endVertex();
        buffer.pos(1, 1, 0).endVertex();
        buffer.pos(-1, 1, 0).endVertex();
        tessellator.draw();
    }

    /**
     * Sets a uniform matrix
     */
    public static void matrix(final int program, @Nonnull final String name, @Nonnull final FloatBuffer matrix) {
        final int location = ARBShaderObjects.glGetUniformLocationARB(program, name);
        if (location >= 0)
            ARBShaderObjects.glUniformMatrix4ARB(location, false, matrix);
    }

    /**
     * Sets a uniform matrix
     */
    public static void matrix(final int program, @Nonnull final String name, @Nonnull final Matrix4f matrix) {
        final int location = ARBShaderObjects.glGetUniformLocationARB(program, name);
        if (location < 0)
            return;
        MATRIX.clear();
        matrix.store(MATRIX);
        MATRIX.flip();
        ARBShaderObjects.glUniformMatrix4ARB(location, false, MATRIX);
    }

    /**
     * Sets {@code count} vec4 uniforms, at most 16 (an array's elements, or one), from the vector at {@code first} of the values
     */
    public static void vectors(final int program, @Nonnull final String name, @Nonnull final float[] values,
                               final int first, final int count) {
        final int location = ARBShaderObjects.glGetUniformLocationARB(program, name);
        if (location < 0)
            return;
        VECTORS.clear();
        VECTORS.put(values, first * 4, count * 4);
        VECTORS.flip();
        ARBShaderObjects.glUniform4ARB(location, VECTORS);
    }
}
