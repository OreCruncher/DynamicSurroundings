// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/ApparitionRenderer.java @ ceef98f5d4
// 26.x not taken: abc49fff87 the biome's clothes, the profession's over them and the hat drawn apart: 1.12.2's villager is one skin
// 26.x not taken: 17e35a5747 newer Minecraft's render pipelines: OpenGL 2.1 programs, the model walked by ApparitionModel
// 26.x not taken: ceef98f5 the model set held weakly: this line builds its villager model once and keeps no model set

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderException;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Draws apparitions: the game's villager model, posed by us (where it faces, where its head turns), written into a
 * {@link QuadWriter} by {@link ApparitionModel}, so no entity is involved. Its texture is the villager's skin
 * ({@link ApparitionLook}). Pale and see-through, white going to blue, from that skin's brightness alone (a resource
 * pack's villagers are used), shaded a little by which way each face looks, and fading out from the waist down to
 * nothing at the knees.
 * <p>
 * Two passes, as the clouds have: the figure's depth first, where it shows enough, then its color against that depth,
 * so only its nearest faces are seen and parts behind one another (an arm over the body) don't pile up. Drawn at
 * {@code RenderWorldLastEvent}, after the weather; off while an OptiFine shader pack is in use. The 26.x line's, on
 * OpenGL 2.1: {@code shaders/apparition.vert} with {@code apparition_depth.frag} (26.x's {@code DEPTH_ONLY}) and
 * {@code apparition.frag}, the depth test less or equal (1.12.2's depth isn't reversed), the fog the fixed-function
 * fog's settings, as the game left them for the world.
 */
public final class ApparitionRenderer {

    // How see-through it is at most, and how much a face's direction shades it
    static final float OPACITY = 0.62F;
    private static final float SHADE = 0.3F;

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Apparitions"));

    private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.POSITION_TEX_COLOR);
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Apparitions couldn't be drawn; there are none until the game restarts");
    // Made on first use, on the render thread
    @Nullable
    private static ApparitionModel model;

    private ApparitionRenderer() {
    }

    /**
     * Whether they can be drawn: shaders are there, their programs compiled, the model's faces can be read, drawing
     * hasn't failed since, and no OptiFine shader pack is in use
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.APPARITION != null
                && Shaders.APPARITION_DEPTH != null && ApparitionModel.isAvailable() && !ShaderPacks.inUse();
    }

    /**
     * Draws them, each as it is this frame, relative to the camera at {@code camX}, {@code camY}, {@code camZ}, with
     * the view's rotation in place (RenderWorldLastEvent)
     */
    public static void draw(List<Apparition.Pose> poses, double camX, double camY, double camZ) {
        if (poses.isEmpty() || !isUsable())
            return;
        RENDER_TIMER.begin();
        RENDER_TIMER.count(poses.size());
        try {
            if (model == null)
                model = new ApparitionModel();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.disableAlpha();
            GlStateManager.disableLighting();
            // The model's faces are wound for culling (ApparitionModelTests), though the game draws it without
            GlStateManager.enableCull();
            float fogMode = fogMode();
            for (var pose : poses)
                draw(pose, camX, camY, camZ, fogMode);
        } catch (final Throwable t) {
            SAFE.failed(t);
        } finally {
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.depthMask(true);
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            RENDER_TIMER.end();
        }
    }

    private static void draw(Apparition.Pose pose, double camX, double camY, double camZ, float fogMode) throws ShaderException {
        if (pose.alpha() <= 0F)
            return;
        float fx = (float) (pose.x() - camX), fy = (float) (pose.y() - camY), fz = (float) (pose.z() - camZ);
        float alpha = pose.alpha() * OPACITY;
        var quads = QUADS;
        quads.begin(54);
        model.write(fx, fy, fz, pose.bodyYaw(), pose.headYaw(), pose.headPitch(), (x, y, z, u, v, nx, ny, nz) -> {
            float shade = 1F - SHADE + SHADE * (0.5F + 0.5F * ny);
            quads.vertex(x, y, z, u, v, QuadWriter.color(shade, 0F, 0F, alpha * Apparition.fade(y - fy)));
        });
        if (quads.isEmpty())
            return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(pose.look().skin());

        // Its depth, where enough of it shows
        final ShaderProgram depth = Shaders.APPARITION_DEPTH;
        GlStateManager.colorMask(false, false, false, false);
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        depth.use();
        depth.set("Sampler0", 0);
        quads.draw();
        depth.unUse();

        // Its color, against that depth: only its nearest faces, laid "over" what is there (premultiplied)
        final ShaderProgram color = Shaders.APPARITION;
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        color.use();
        color.set("Sampler0", 0);
        color.set("FogMode", fogMode);
        quads.draw();
        color.unUse();
    }

    /**
     * The fog the game set up for the world: 1 linear, 2 exp, 3 exp2. It has turned the fog off by the time the world's
     * last effects are drawn, but left its settings, which the shader reads.
     */
    private static float fogMode() {
        switch (GlFogState.mode()) {
            case GL11.GL_EXP:
                return 2F;
            case GL11.GL_EXP2:
                return 3F;
            default:
                return 1F;
        }
    }
}
