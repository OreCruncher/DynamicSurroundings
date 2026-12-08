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
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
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
	private static final List<FoamPatch> PATCHES = new ArrayList<>();
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	// Once drawing fails, no foam is kept or drawn until the game restarts
	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Water foam couldn't be drawn; waterfalls, boats and beaches have no foam until the game restarts");
	@Nullable
	private static World world;
	// The camera's look this frame, for leaving out patches behind it; not in third person
	private static boolean culling;
	private static double lookX, lookY, lookZ;
	// How far a patch's corners reach from its middle, at most: a patch drawn 1.7 times its size beside a boat is
	// under a block and a half across
	private static final double MOST_REACH = 2D;

	private FoamPatches() {
	}

	/**
	 * Adds a patch, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final FoamPatch patch) {
		final World current = Minecraft.getMinecraft().world;
		if (current == null || patch.world() != current || SAFE.isFailed())
			return;
		if (current != world) {
			PATCHES.clear();
			world = current;
		}
		if (PATCHES.size() < MAX_PATCHES)
			PATCHES.add(patch);
	}

	public static int count() {
		return PATCHES.size();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END)
			return;
		final Minecraft mc = Minecraft.getMinecraft();
		if (mc.world == null || mc.world != world) {
			PATCHES.clear();
			world = null;
			return;
		}
		if (mc.isGamePaused())
			return;
		PATCHES.removeIf(patch -> !TickGuard.ticked("Water foam", patch::tick) || !patch.isAlive());
	}

	/**
	 * Whether a patch, its middle at this place relative to the camera, is wholly behind the camera this frame, so
	 * isn't drawn: on a long beach in a storm, half the shore's patches are
	 */
	public static boolean isBehind(final double x, final double y, final double z) {
		return culling && x * lookX + y * lookY + z * lookZ < -MOST_REACH;
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (PATCHES.isEmpty() || mc.getRenderViewEntity() == null)
			return;
		RENDER_TIMER.begin();
		try {
			mc.entityRenderer.enableLightmap();
			mc.getTextureManager().bindTexture(FOAM_TEXTURE);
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
			culling = mc.gameSettings.thirdPersonView == 0;
			if (culling) {
				final Vec3d look = mc.getRenderViewEntity().getLook(partialTicks);
				lookX = look.x;
				lookY = look.y;
				lookZ = look.z;
			}
			QUADS.begin(PATCHES.size());
			for (int i = 0; i < PATCHES.size(); i++)
				PATCHES.get(i).render(QUADS, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ);
			QUADS.draw();
		} catch (final Throwable t) {
			SAFE.failed(t, PATCHES::clear);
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
