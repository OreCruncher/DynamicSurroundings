// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/lightning/LightningRenderer.java @ d3c3c35165

package org.orecruncher.dsurround.effects.lightning;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;
import org.orecruncher.lib.random.XorShiftRandom;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;

/**
 * Draws the strikes: each channel a ribbon facing the camera with a white hot core, and the cloud lit around each
 * strike as patches of glow broken up by noise, both added to what is there. Drawn at the end of the world, after the
 * weather, tested against the depth of what is in front without writing any, so the land hides a strike and the sky
 * doesn't.
 * <p>
 * 26.x's renderer, through 1.12.2's Tessellator and two programs (OpenGL 2.1, GLSL 1.20), one for the channels and one
 * for the glow, where 26.x's one shader has a define. Without its parts for a shader pack: under an OptiFine shader pack
 * the game's own bolts are drawn instead. The depth test is less or equal, as 1.12.2's depth isn't reversed.
 */
public final class LightningRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Lightning"));

    /**
     * Half the width of the main channel's white core, close by, in blocks
     */
    static final float CORE_HALF_WIDTH = 0.25F;
    /**
     * The narrowest a core is drawn, as the angle across half of it (about a pixel at 1080p): far channels would
     * otherwise be thinner than a pixel and shimmer
     */
    static final float MIN_CORE_ANGLE = 0.0011F;
    /**
     * How much wider a ribbon is than its core: the glow around it. The shader's CORE_WIDTH is one over this.
     */
    static final float HALO = 8F;
    /**
     * Each branch's width against its parent's
     */
    static final float BRANCH_WIDTH = 0.6F;
    // Light less than this isn't drawn
    static final float MIN_LIGHT = 0.003F;
    // Colors (the core is white)
    private static final float CHANNEL_R = 0.62F, CHANNEL_G = 0.66F, CHANNEL_B = 1F;
    private static final float GLOW_R = 0.62F, GLOW_G = 0.64F, GLOW_B = 0.86F;
    /**
     * A cloud patch's noise cell goes in its UV's x, this many apart, so the shader can tell the cell from where in the
     * patch it is (-1 to 1): it rounds x over this. The shader's CELL_STEP.
     */
    static final float NOISE_CELL_STEP = 4F;
    /**
     * The noise texture's size, in cells, which it repeats at
     */
    static final int NOISE_SIZE = 128;
    private static final long NOISE_SEED = 0x6C69676EL;

    // Made on first use, on the render thread
    @Nullable
    private static DynamicTexture noise;
    // Once drawing fails, the game's own bolts are drawn and there is no lightning in the sky until the game restarts
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Lightning couldn't be drawn; lightning is the game's own until the game restarts");

    private LightningRenderer() {
    }

    /**
     * Whether lightning can be drawn: shaders are there, its programs compiled, drawing hasn't failed since, and no
     * OptiFine shader pack is in use (which draws the world its own way)
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.LIGHTNING_CHANNEL != null
                && Shaders.LIGHTNING_GLOW != null && !ShaderPacks.inUse();
    }

    /**
     * Draws the strikes, each as it is at {@code nowTicks}, relative to the camera at {@code camX}, {@code camY},
     * {@code camZ}, with the view's rotation in place (RenderWorldLastEvent)
     *
     * @param nowTicks the game time, in ticks, with the part of a tick
     * @param fogEnd   where the fog is thickest, in blocks, for how much of a far strike shows (see
     *                 {@link Strikes#visibility})
     * @return how many strikes were drawn, for the diagnostics
     */
    public static int draw(List<Strike> strikes, double camX, double camY, double camZ, double nowTicks, float fogEnd) {
        if (strikes.isEmpty() || !isUsable())
            return 0;
        int drawn = 0;
        RENDER_TIMER.begin();
        final Tessellator tessellator = Tessellator.getInstance();
        try {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(false);
            GlStateManager.disableAlpha();
            GlStateManager.disableCull();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            // Light, added to what is there
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            final BufferBuilder buffer = tessellator.getBuffer();

            final ShaderProgram channels = Shaders.LIGHTNING_CHANNEL;
            channels.use();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            drawn += drawChannels(buffer, strikes, camX, camY, camZ, nowTicks, fogEnd);
            tessellator.draw();
            channels.unUse();

            final ShaderProgram glow = Shaders.LIGHTNING_GLOW;
            GlStateManager.bindTexture(noiseTexture().getGlTextureId());
            glow.use();
            glow.set("NoiseSampler", 0);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            drawn += drawGlow(buffer, strikes, camX, camY, camZ, nowTicks, fogEnd);
            tessellator.draw();
            glow.unUse();
        } catch (final Throwable t) {
            SAFE.failed(t);
            drawn = 0;
        } finally {
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.bindTexture(0);
            RENDER_TIMER.end();
        }
        return drawn;
    }

    private static int drawChannels(BufferBuilder quads, List<Strike> strikes, double camX, double camY, double camZ,
                                    double nowTicks, float fogEnd) {
        int drawn = 0;
        for (var strike : strikes) {
            var shape = strike.shape();
            if (shape == null)
                continue;
            float age = strike.age(nowTicks);
            if (age < 0F || strike.isDone(age))
                continue;
            float ox = (float) (strike.x() - camX);
            float oy = (float) (strike.y() - camY);
            float oz = (float) (strike.z() - camZ);
            float seen = Strikes.visibility(strike.distance(), fogEnd);
            for (var channel : shape.channels())
                ribbon(quads, strike, channel, ox, oy, oz, age, seen);
            drawn++;
        }
        return drawn;
    }

    private static int drawGlow(BufferBuilder quads, List<Strike> strikes, double camX, double camY, double camZ,
                                double nowTicks, float fogEnd) {
        int drawn = 0;
        for (var strike : strikes) {
            float age = strike.age(nowTicks);
            if (age < 0F || strike.isDone(age))
                continue;
            boolean any = false;
            float ox = (float) (strike.x() - camX);
            float oy = (float) (strike.y() - camY);
            float oz = (float) (strike.z() - camZ);
            var glow = strike.glow();
            float seen = Strikes.visibility(strike.distance(), fogEnd);
            for (int p = 0; p < glow.count(); p++) {
                float a = alpha(strike.glowBrightness(p, age) * seen);
                if (a <= 0F)
                    continue;
                any = true;
                cloudPatch(quads, ox + glow.x(p), oy + glow.y(p), oz + glow.z(p), glow.radius(p), glow.noiseCell(p), a);
            }
            // Flashes in the cloud are only glow; the rest were counted with their channels
            if (any && strike.shape() == null)
                drawn++;
        }
        return drawn;
    }

    /**
     * A patch of lit cloud, lying flat along the cloud base: seen from below it narrows toward the horizon, as the
     * cloud deck does. UV0 is where in it a corner is, from its middle, -1 to 1 each way, with the patch's noise cell
     * times {@link #NOISE_CELL_STEP} added to x for the shader to take back out (see lightning_glow.frag).
     */
    private static void cloudPatch(BufferBuilder quads, float cx, float cy, float cz, float r, int noiseCell, float alpha) {
        float cell = noiseCell * NOISE_CELL_STEP;
        quads.pos(cx - r, cy, cz - r).tex(cell - 1F, -1F).color(GLOW_R, GLOW_G, GLOW_B, alpha).endVertex();
        quads.pos(cx + r, cy, cz - r).tex(cell + 1F, -1F).color(GLOW_R, GLOW_G, GLOW_B, alpha).endVertex();
        quads.pos(cx + r, cy, cz + r).tex(cell + 1F, 1F).color(GLOW_R, GLOW_G, GLOW_B, alpha).endVertex();
        quads.pos(cx - r, cy, cz + r).tex(cell - 1F, 1F).color(GLOW_R, GLOW_G, GLOW_B, alpha).endVertex();
    }

    /**
     * One channel as a ribbon: at each point, out to either side across the channel and the line of sight, so it
     * faces the camera however the channel turns. Positions are from the camera.
     */
    private static void ribbon(BufferBuilder quads, Strike strike, BoltShape.Channel channel, float ox, float oy, float oz,
                               float age, float seen) {
        int n = channel.size();
        if (n < 2)
            return;
        var arrival = channel.arrival();
        int depth = channel.depth();
        // Nothing of it lit yet
        if (strike.channelBrightness(depth, arrival[0], age) * seen < MIN_LIGHT)
            return;
        float width = CORE_HALF_WIDTH * (float) Math.pow(BRANCH_WIDTH, depth);

        float sideX = 0F, sideY = 0F, sideZ = 1F;
        float prevLx = 0F, prevLy = 0F, prevLz = 0F, prevRx = 0F, prevRy = 0F, prevRz = 0F, prevA = 0F;
        for (int i = 0; i < n; i++) {
            float px = ox + channel.x(i), py = oy + channel.y(i), pz = oz + channel.z(i);
            // Which way the channel runs here
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float tx = channel.x(b) - channel.x(a), ty = channel.y(b) - channel.y(a), tz = channel.z(b) - channel.z(a);
            // Across it and the line of sight; when looking straight along it, the last way across will do
            float cx = ty * pz - tz * py, cy = tz * px - tx * pz, cz = tx * py - ty * px;
            float cl = Mth.sqrt(cx * cx + cy * cy + cz * cz);
            if (cl > 1.0E-6F) {
                sideX = cx / cl;
                sideY = cy / cl;
                sideZ = cz / cl;
            }
            float distance = Mth.sqrt(px * px + py * py + pz * pz);
            // Branches narrow and fade toward their tips
            float along = (float) i / (n - 1);
            float taper = depth == 0 ? 1F : 1F - 0.6F * along;
            float fade = depth == 0 ? 1F : 1F - 0.85F * along;
            float half = Math.max(width * taper, distance * MIN_CORE_ANGLE) * HALO;
            float light = strike.channelBrightness(depth, arrival[i], age) * seen * fade;

            float lx = px - sideX * half, ly = py - sideY * half, lz = pz - sideZ * half;
            float rx = px + sideX * half, ry = py + sideY * half, rz = pz + sideZ * half;
            float alpha = alpha(light);
            if (i > 0 && (prevA > 0F || alpha > 0F)) {
                quads.pos(prevLx, prevLy, prevLz).tex(0F, -1F).color(CHANNEL_R, CHANNEL_G, CHANNEL_B, prevA).endVertex();
                quads.pos(prevRx, prevRy, prevRz).tex(0F, 1F).color(CHANNEL_R, CHANNEL_G, CHANNEL_B, prevA).endVertex();
                quads.pos(rx, ry, rz).tex(0F, 1F).color(CHANNEL_R, CHANNEL_G, CHANNEL_B, alpha).endVertex();
                quads.pos(lx, ly, lz).tex(0F, -1F).color(CHANNEL_R, CHANNEL_G, CHANNEL_B, alpha).endVertex();
            }
            prevLx = lx;
            prevLy = ly;
            prevLz = lz;
            prevRx = rx;
            prevRy = ry;
            prevRz = rz;
            prevA = alpha;
        }
    }

    /**
     * Light up to 2 goes in the vertex alpha, which holds 0 to 1: halved here, doubled again by the shader. Too faint
     * to see is 0.
     */
    static float alpha(float light) {
        return light < MIN_LIGHT ? 0F : Math.min(light * 0.5F, 1F);
    }

    /**
     * A random value a texel, read smoothly between texels and repeating, as 26.x's NoiseTexture
     */
    private static DynamicTexture noiseTexture() {
        if (noise == null) {
            noise = new DynamicTexture(NOISE_SIZE, NOISE_SIZE);
            final int[] pixels = noise.getTextureData();
            final Random reds = new XorShiftRandom(NOISE_SEED);
            final Random greens = new XorShiftRandom(NOISE_SEED ^ 0x9E3779B97F4A7C15L);
            for (int i = 0; i < pixels.length; i++)
                pixels[i] = 0xFF000000 | reds.nextInt(256) << 16 | greens.nextInt(256) << 8;
            noise.updateDynamicTexture();
            // Uploading leaves it nearest and repeating; the shader needs it read smoothly between texels
            GlStateManager.bindTexture(noise.getGlTextureId());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        }
        return noise;
    }
}
