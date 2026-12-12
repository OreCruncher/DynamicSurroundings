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

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The steam puffs ({@link ParticleSteamCloud}), kept apart from vanilla's particles so they are drawn after the
 * translucent blocks. Faded puffs can't write depth, or each would hide the ones behind it in blocky patches; without
 * depth, drawn with vanilla's particles, the water drawn after them covered every puff in front of it. Drawn at
 * {@link RenderWorldLastEvent}, tested against the depth of what is solid (1.12.2's translucent blocks leave none).
 */
@SideOnly(Side.CLIENT)
public final class SteamClouds {

	// Puffs at once, at most: a vent of nine jets has some 200
	static final int MAX_PUFFS = 2048;

	private static final ResourceLocation PARTICLE_TEXTURES = new ResourceLocation("textures/particle/particles.png");
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Steam"));
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	private static final PassParticles<ParticleSteamCloud> PUFFS = new PassParticles<>("Steam", MAX_PUFFS,
			ParticleSteamCloud::world, ParticleSteamCloud::onUpdate, ParticleSteamCloud::isAlive,
			"Steam couldn't be drawn; steam jets show no clouds until the game restarts");

	private SteamClouds() {
	}

	/**
	 * Adds a puff, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final ParticleSteamCloud puff) {
		PUFFS.add(puff);
	}

	public static int count() {
		return PUFFS.size();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.END)
			PUFFS.tick();
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		final Entity camera = mc.getRenderViewEntity();
		if (PUFFS.isEmpty() || camera == null)
			return;
		RENDER_TIMER.begin();
		try {
			PassParticles.beginDraw(mc, false);
			mc.getTextureManager().bindTexture(PARTICLE_TEXTURES);

			// As vanilla's particle pass: it set Particle.interpPos this frame, and passes the turn in this order
			final float partialTicks = event.getPartialTicks();
			final float rotX = ActiveRenderInfo.getRotationX();
			final float rotZ = ActiveRenderInfo.getRotationZ();
			final float rotYZ = ActiveRenderInfo.getRotationYZ();
			final float rotXY = ActiveRenderInfo.getRotationXY();
			final float rotXZ = ActiveRenderInfo.getRotationXZ();
			// Puffs past the edges of the view are left out (the game's particle pass draws its own whole)
			final ViewSides sides = ViewSides.ofDrawing();
			QUADS.begin(PUFFS.size());
			for (int i = 0; i < PUFFS.size(); i++) {
				final ParticleSteamCloud puff = PUFFS.get(i);
				if (puff.inView(sides, partialTicks))
					puff.render(QUADS, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY);
			}
			QUADS.draw();
		} catch (final Throwable t) {
			PUFFS.failed(t);
		} finally {
			PassParticles.endDraw(mc, false);
			RENDER_TIMER.end();
		}
	}
}
