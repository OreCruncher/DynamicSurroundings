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
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The foam on the water around where waterfalls land ({@link WaterFoam}), kept apart from vanilla's particles so it is
 * drawn after the water, as the steam is ({@link SteamClouds}): 1.12.2 draws particles before the translucent blocks,
 * and the water would cover the foam resting on it, as the 26.x line's game doesn't. Drawn at
 * {@link RenderWorldLastEvent} without writing depth, tested against what is solid (1.12.2's water leaves no depth, so
 * the foam shows on it), from both sides, as particles are.
 */
@SideOnly(Side.CLIENT)
public final class FoamPatches {

	// Patches at once, at most: a 10 block waterfall keeps some 45 (up to 5 every 4 ticks, each living 1 to 2.5 seconds),
	// a long beach in a storm a thousand or more
	static final int MAX_PATCHES = 4096;

	private static final ResourceLocation FOAM_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/water_foam.png");
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Water Foam"));
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	private static final PassParticles<FoamPatch> PATCHES = new PassParticles<>("Water foam", MAX_PATCHES,
			FoamPatch::world, FoamPatch::tick, FoamPatch::isAlive,
			"Water foam couldn't be drawn; waterfalls, boats and beaches have no foam until the game restarts");
	// The sides of the view this frame, for leaving out patches past them; null where they make no view
	@Nullable
	private static ViewSides sides;
	// How far a patch's corners reach from its middle, at most: a patch drawn 1.7 times its size beside a boat is
	// under a block and a half across
	private static final float MOST_REACH = 2F;

	private FoamPatches() {
	}

	/**
	 * Adds a patch, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final FoamPatch patch) {
		PATCHES.add(patch);
	}

	public static int count() {
		return PATCHES.size();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.END)
			PATCHES.tick();
	}

	/**
	 * Whether a patch, its middle at this place relative to the camera, is wholly past the sides of the view this
	 * frame, so isn't drawn: on a long beach in a storm, most of the shore's patches are
	 */
	public static boolean outOfView(final double x, final double y, final double z) {
		final ViewSides view = sides;
		return view != null && !view.contain((float) x, (float) y, (float) z, MOST_REACH);
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (PATCHES.isEmpty() || mc.getRenderViewEntity() == null)
			return;
		RENDER_TIMER.begin();
		try {
			PassParticles.beginDraw(mc, true);
			mc.getTextureManager().bindTexture(FOAM_TEXTURE);
			final float partialTicks = event.getPartialTicks();
			final RenderManager view = mc.getRenderManager();
			sides = ViewSides.ofDrawing();
			QUADS.begin(PATCHES.size());
			for (int i = 0; i < PATCHES.size(); i++)
				PATCHES.get(i).render(QUADS, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ);
			QUADS.draw();
		} catch (final Throwable t) {
			PATCHES.failed(t);
		} finally {
			PassParticles.endDraw(mc, true);
			RENDER_TIMER.end();
		}
	}
}
