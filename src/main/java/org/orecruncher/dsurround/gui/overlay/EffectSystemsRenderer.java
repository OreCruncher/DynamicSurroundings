// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/EffectSystemsRenderer.java @ c5c3773e2e

package org.orecruncher.dsurround.gui.overlay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleSystem;
import org.orecruncher.dsurround.client.handlers.ParticleSystemHandler;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the particle systems the mod is running (waterfalls, steps, jets of steam, fire, dust, bubbles), in the world,
 * for {@link DiagnosticsOverlay}'s EFFECTS mode. Each one's block gets a translucent box and an outline in its kind's
 * color, and above it a label: the kind's name, then what the system says about itself. Labels show through walls,
 * and only systems near the camera get one; further away they are too small to read.
 * <p>
 * 26.x's emits gizmos; 1.12.2 has none, so it draws them itself at {@link RenderWorldLastEvent}.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public final class EffectSystemsRenderer {

    private static final double LABEL_RANGE_SQ = 24 * 24;
    // A label's text, in blocks a pixel of the font: as the game's name tags
    private static final float LABEL_SCALE = 0.016666668F * 1.6F;
    // Between label lines, in blocks: a little more than a line of text at LABEL_SCALE
    private static final double LABEL_LINE_SPACING = 0.25D;
    // Above the top of the block, in blocks
    private static final double LABEL_HEIGHT = 0.3D;
    // So the box shows over the block's own faces rather than flickering with them
    private static final double BOX_INFLATE = 0.005D;
    private static final float BOX_ALPHA = 0x40 / 255F;
    private static final int LABEL_BACKGROUND = 0x40000000;

    private static final RenderFailSafe SAFE = new RenderFailSafe("The diagnostics overlay's tracked effects failed to draw; they are off until the game restarts");
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew for each system drawn")
    private static final List<String> LINES = new ArrayList<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew each time drawn")
    private static final List<ParticleSystem> SYSTEMS = new ArrayList<>();

    private EffectSystemsRenderer() {
    }

    @SubscribeEvent
    public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (SAFE.isFailed() || mc.world == null || mc.getRenderViewEntity() == null
                || !OverlayManager.DIAGNOSTICS.isShowingEffects())
            return;

        SYSTEMS.clear();
        ParticleSystemHandler.forEachSystem(SYSTEMS::add);
        if (SYSTEMS.isEmpty())
            return;

        final RenderManager view = mc.getRenderManager();
        final double camX = view.viewerPosX;
        final double camY = view.viewerPosY;
        final double camZ = view.viewerPosZ;

        try {
            GlStateManager.pushMatrix();
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.disableCull();
            GlStateManager.glLineWidth(1F);

            for (final ParticleSystem system : SYSTEMS) {
                final int rgb = system.getDiagnosticColor();
                final float r = (rgb >> 16 & 0xFF) / 255F;
                final float g = (rgb >> 8 & 0xFF) / 255F;
                final float b = (rgb & 0xFF) / 255F;
                final AxisAlignedBB box = new AxisAlignedBB(system.getPos()).grow(BOX_INFLATE).offset(-camX, -camY, -camZ);
                RenderGlobal.renderFilledBox(box, r, g, b, BOX_ALPHA);
                RenderGlobal.drawSelectionBoundingBox(box, r, g, b, 1F);
            }

            GlStateManager.enableTexture2D();
            GlStateManager.enableCull();

            // Labels near the camera: the kind's name on top, then its description of itself
            for (final ParticleSystem system : SYSTEMS) {
                final double x = system.getPos().getX() + 0.5D;
                final double z = system.getPos().getZ() + 0.5D;
                final double top = system.getPos().getY() + 1D;
                final double dx = x - camX;
                final double dy = top - camY;
                final double dz = z - camZ;
                if (dx * dx + dy * dy + dz * dz > LABEL_RANGE_SQ)
                    continue;

                LINES.clear();
                LINES.add(system.getDiagnosticName());
                system.describe(LINES::add);

                double y = top + LABEL_HEIGHT + (LINES.size() - 1) * LABEL_LINE_SPACING;
                for (final String text : LINES) {
                    drawLabel(mc, view, text, x - camX, y - camY, z - camZ, 0xFF000000 | system.getDiagnosticColor());
                    y -= LABEL_LINE_SPACING;
                }
            }
        } catch (final Throwable t) {
            SAFE.failed(t, SYSTEMS::clear);
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
            SYSTEMS.clear();
        }
    }

    /**
     * Text facing the camera, centered on the point, drawn over everything (through walls), on a faint background,
     * as the game's name tags are
     */
    private static void drawLabel(@Nonnull final Minecraft mc, @Nonnull final RenderManager view, @Nonnull final String text,
            final double x, final double y, final double z, final int color) {
        final FontRenderer font = mc.fontRenderer;
        final boolean frontView = mc.gameSettings.thirdPersonView == 2;
        GlStateManager.pushMatrix();
        try {
            drawFacing(view, font, frontView, text, x, y, z, color);
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.popMatrix();
        }
    }

    private static void drawFacing(@Nonnull final RenderManager view,
            @Nonnull final FontRenderer font, final boolean frontView, @Nonnull final String text, final double x,
            final double y, final double z, final int color) {
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-view.playerViewY, 0F, 1F, 0F);
        GlStateManager.rotate((frontView ? -1F : 1F) * view.playerViewX, 1F, 0F, 0F);
        GlStateManager.scale(-LABEL_SCALE, -LABEL_SCALE, LABEL_SCALE);
        GlStateManager.disableDepth();

        final int half = font.getStringWidth(text) / 2;
        GlStateManager.disableTexture2D();
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        final float a = (LABEL_BACKGROUND >>> 24) / 255F;
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(-half - 1, -1, 0D).color(0F, 0F, 0F, a).endVertex();
        buffer.pos(-half - 1, 8, 0D).color(0F, 0F, 0F, a).endVertex();
        buffer.pos(half + 1, 8, 0D).color(0F, 0F, 0F, a).endVertex();
        buffer.pos(half + 1, -1, 0D).color(0F, 0F, 0F, a).endVertex();
        tessellator.draw();
        GlStateManager.enableTexture2D();

        font.drawString(text, -half, 0, color);
    }
}
