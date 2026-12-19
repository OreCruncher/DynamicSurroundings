// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/rainbow/RainbowRenderer.java @ 17e92bf684
// 26.x not taken: 17e92bf684 newer Minecraft's pipelines, uniform buffer and textures, drawn in the sky pass: OpenGL 2.1 here, on the far plane after the world (SkyPass), as the cinematic aurora is
// 26.x not taken: 48e34397ec its pipelines, uniform block, buffers and texture views: OpenGL 2.1 uniforms, SkyPass's quad and a DynamicTexture here

package org.orecruncher.dsurround.effects.rainbow;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.SkyPass;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.OpenGlState;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.FloatBuffer;
import java.util.concurrent.CompletableFuture;

/**
 * Draws a rainbow, as the 26.x line's: a pass over the whole screen that takes each pixel's angle from the point
 * opposite the sun and adds the light the rain sends back at that angle ({@link RainbowSpectrum}, a texture of two rows:
 * the primary bow and the secondary). The light adds to the sky behind it and covers part of it, so the bow shows
 * strongly against a dark storm and keeps its colors against a bright sky. On the far plane after the world
 * ({@link SkyPass}), so the world and the clouds hide it. Pixels further from the point opposite the sun than the
 * secondary bow do no more than find that out. See shaders/rainbow.frag. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class RainbowRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Rainbow"));

    private static final RenderFailSafe SAFE = new RenderFailSafe("The rainbow couldn't be drawn; rainbows are off until a restart");

    // Worked out on another thread the first time it's asked for: it takes a moment
    @Nullable
    private static CompletableFuture<RainbowSpectrum> spectrum;
    @Nullable
    private static DynamicTexture texture;

    private RainbowRenderer() {
    }

    /**
     * Starts working out the rainbow's colors, if they aren't yet, so they are ready by the first rainbow
     */
    public static void prepare() {
        if (spectrum == null)
            spectrum = CompletableFuture.supplyAsync(RainbowSpectrum::create);
    }

    /**
     * Whether rainbows can be drawn: shaders, the program compiled, drawing hasn't failed, and no shader pack is in use
     */
    public static boolean isAvailable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.RAINBOW != null && !ShaderPacks.inUse();
    }

    /**
     * Draws the rainbow, at RenderWorldLastEvent, as strong as given (0 draws nothing); nothing until its colors are
     * worked out
     *
     * @param celestialAngle the sun's celestial angle in degrees (noon 0, midnight 180)
     * @see RainbowFrame#of
     */
    public static void render(float celestialAngle, float strength, float secondary, float skyLight, float time,
                              float seed, boolean blocky, boolean moonbow) {
        if (strength <= 0F || !isAvailable())
            return;
        prepare();
        if (!spectrum.isDone())
            return;
        RENDER_TIMER.begin();
        OpenGlState state = null;
        try {
            final FloatBuffer inverse = SkyPass.inverseViewProjection();
            if (inverse == null)
                return;
            final RainbowFrame frame = RainbowFrame.of(celestialAngle, strength, secondary, skyLight, time, seed, blocky,
                    moonbow);
            state = SkyPass.begin();
            GlStateManager.bindTexture(texture(spectrum.join()).getGlTextureId());
            // The rows' colors between texels; the angle along them clamped at the ends
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
            final ShaderProgram program = Shaders.RAINBOW;
            program.use();
            try {
                final int id = program.getProgramId();
                SkyPass.matrix(id, "InvViewProj", inverse);
                SkyPass.vectors(id, "Antisolar", frame.vec4s, 0, 1);
                SkyPass.vectors(id, "Across", frame.vec4s, 1, 1);
                SkyPass.vectors(id, "Sunlight", frame.vec4s, 2, 1);
                SkyPass.vectors(id, "Patches", frame.vec4s, 3, 1);
                final int sampler = ARBShaderObjects.glGetUniformLocationARB(id, "SpectrumSampler");
                if (sampler >= 0)
                    ARBShaderObjects.glUniform1iARB(sampler, 0);
                SkyPass.quad();
            } finally {
                program.unUse();
            }
        } catch (final Throwable t) {
            SAFE.failed(t);
        } finally {
            if (state != null) {
                GlStateManager.bindTexture(0);
                SkyPass.end(state);
            }
            RENDER_TIMER.end();
        }
    }

    // The colors as a texture: a row for each bow, the square root of each channel for more precision in its faint
    // parts (the shader squares it back)
    @Nonnull
    private static DynamicTexture texture(@Nonnull final RainbowSpectrum colors) {
        if (texture == null) {
            final DynamicTexture made = new DynamicTexture(RainbowSpectrum.SIZE, 2);
            final int[] pixels = made.getTextureData();
            writeRow(pixels, 0, colors.primary());
            writeRow(pixels, 1, colors.secondary());
            made.updateDynamicTexture();
            texture = made;
        }
        return texture;
    }

    // ARGB, as DynamicTexture holds its pixels
    private static void writeRow(@Nonnull final int[] pixels, final int row, @Nonnull final float[] rgb) {
        for (int i = 0; i < RainbowSpectrum.SIZE; i++) {
            final int r = channel(rgb[i * 3]);
            final int g = channel(rgb[i * 3 + 1]);
            final int b = channel(rgb[i * 3 + 2]);
            pixels[row * RainbowSpectrum.SIZE + i] = 0xFF000000 | r << 16 | g << 8 | b;
        }
    }

    static int channel(final float linear) {
        return Mth.clamp(Math.round((float) Math.sqrt(Math.max(linear, 0F)) * 255F), 0, 255);
    }
}
