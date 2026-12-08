/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.client.fx.particle;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.client.fx.particle.mote.RippleStyle;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.effects.particles.WaterRippleParticle;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The rings on the water where something strikes it or moves through it ({@link WaterRippleParticle}), kept apart from
 * vanilla's particles so they are drawn after the water, as the foam is ({@link FoamPatches}): 1.12.2 draws particles
 * before the translucent blocks, and the water would cover a ring resting on it. Drawn at {@link RenderWorldLastEvent}
 * without writing depth, from both sides, in the rain ripples' style, each ring with the style's texture it was made
 * in.
 */
@SideOnly(Side.CLIENT)
public final class WaterRings {

	// Rings at once, at most
	static final int MAX_RINGS = 2048;

	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Water Rings"));
	private static final List<WaterRippleParticle> RINGS = new ArrayList<>();
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	// Once drawing fails, no rings are kept or drawn until the game restarts
	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Water rings couldn't be drawn; there are none until the game restarts");
	@Nullable
	private static World world;

	private WaterRings() {
	}

	/**
	 * Adds a ring, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final WaterRippleParticle ring) {
		final World current = Minecraft.getMinecraft().world;
		if (current == null || ring.world() != current || SAFE.isFailed())
			return;
		if (current != world) {
			RINGS.clear();
			world = current;
		}
		if (RINGS.size() < MAX_RINGS)
			RINGS.add(ring);
	}

	public static int count() {
		return RINGS.size();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END)
			return;
		final Minecraft mc = Minecraft.getMinecraft();
		if (mc.world == null || mc.world != world) {
			RINGS.clear();
			world = null;
			return;
		}
		if (mc.isGamePaused())
			return;
		RINGS.removeIf(ring -> !TickGuard.ticked("Water rings", ring::tick) || !ring.isAlive());
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (RINGS.isEmpty() || mc.getRenderViewEntity() == null)
			return;
		RENDER_TIMER.begin();
		try {
			mc.entityRenderer.enableLightmap();
			GlStateManager.enableDepth();
			GlStateManager.depthMask(false);
			GlStateManager.disableCull();
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003921569F);
			GlStateManager.color(1F, 1F, 1F, 1F);

			final float partialTicks = event.getPartialTicks();
			final RenderManager view = mc.getRenderManager();
			// Rings past the edges of the view are left out
			final ViewSides sides = ViewSides.ofDrawing();
			// A draw for each style there are rings in (almost always one: the style changes only in the options)
			for (final RippleStyle style : RippleStyle.values()) {
				boolean begun = false;
				for (int i = 0; i < RINGS.size(); i++) {
					final WaterRippleParticle ring = RINGS.get(i);
					if (ring.style() != style
							|| !ring.inView(sides, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ))
						continue;
					if (!begun) {
						mc.getTextureManager().bindTexture(style.getTexture());
						QUADS.begin(RINGS.size());
						begun = true;
					}
					ring.render(QUADS, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ);
				}
				if (begun)
					QUADS.draw();
			}
		} catch (final Throwable t) {
			SAFE.failed(t, RINGS::clear);
		} finally {
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
			GlStateManager.enableCull();
			GlStateManager.disableBlend();
			GlStateManager.depthMask(true);
			mc.entityRenderer.disableLightmap();
			RENDER_TIMER.end();
		}
	}
}
