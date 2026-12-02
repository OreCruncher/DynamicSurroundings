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
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.particles.WaterfallMist;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The mist where waterfalls land ({@link WaterfallMist}), drawn soft as the 26.x line's is: a puff fades out as it nears
 * what is behind it (soft_particle.frag, against the depth {@link SceneDepth} copies), so it blends into the rock
 * rather than cutting into it. Kept apart from vanilla's particles, as the steam and foam are, to be drawn after the
 * water (1.12.2 draws particles before it), at {@link RenderWorldLastEvent}, without writing depth: many faint puffs
 * overlap. Without shaders, or under an OptiFine shader pack, drawn plainly instead, cut off where they meet blocks, as
 * 26.x falls back to vanilla's particle shader.
 */
@SideOnly(Side.CLIENT)
public final class MistPuffs {

	// Puffs at once, at most: a waterfall keeps about 40
	static final int MAX_PUFFS = 4096;
	// How far in front of what is behind it, in blocks, a puff is at full strength: 26.x's for the mist, short, or a
	// puff near the rock would be mostly faded out
	static final float SOFT_DISTANCE = 0.4F;
	// The texture unit the depth copy is bound to (the sprites are on 0, the lightmap on 1)
	private static final int DEPTH_UNIT = 2;

	private static final ResourceLocation MIST_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/waterfall_mist.png");
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Waterfall Mist"));
	private static final List<WaterfallMist> PUFFS = new ArrayList<>();
	// Once drawing fails, no mist is kept or drawn until the game restarts
	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Waterfall mist couldn't be drawn; waterfalls have no mist until the game restarts");
	@Nullable
	private static World world;

	private MistPuffs() {
	}

	/**
	 * Adds a puff, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final WaterfallMist puff) {
		final World current = Minecraft.getMinecraft().world;
		if (current == null || puff.world() != current || SAFE.isFailed())
			return;
		if (current != world) {
			PUFFS.clear();
			world = current;
		}
		if (PUFFS.size() < MAX_PUFFS)
			PUFFS.add(puff);
	}

	public static int count() {
		return PUFFS.size();
	}

	/**
	 * Whether puffs are drawn soft: shaders work, and no shader pack draws the world its own way
	 */
	public static boolean isSoft() {
		return Shaders.areShadersSupported() && Shaders.SOFT_PARTICLE != null && !ShaderPacks.inUse();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END)
			return;
		final Minecraft mc = Minecraft.getMinecraft();
		if (mc.world == null || mc.world != world) {
			PUFFS.clear();
			world = null;
			return;
		}
		if (mc.isGamePaused())
			return;
		PUFFS.removeIf(puff -> {
			puff.tick();
			return !puff.isAlive();
		});
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (PUFFS.isEmpty() || mc.getRenderViewEntity() == null)
			return;
		final boolean soft = isSoft();
		final ShaderProgram program = Shaders.SOFT_PARTICLE;
		RENDER_TIMER.begin();
		try {
			if (soft) {
				final Framebuffer framebuffer = mc.getFramebuffer();
				GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
				SceneDepth.bind(event, framebuffer.framebufferWidth, framebuffer.framebufferHeight);
				GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
				program.use();
				program.set("Sampler0", 0);
				program.set("Lightmap", 1);
				program.set("DepthSampler", DEPTH_UNIT);
				program.set("ScreenSize", (float) framebuffer.framebufferWidth, (float) framebuffer.framebufferHeight);
				program.set("SoftDistance", SOFT_DISTANCE);
				program.set("Fog", fogMode(), 0F, 0F, 0F);
			}
			mc.entityRenderer.enableLightmap();
			mc.getTextureManager().bindTexture(MIST_TEXTURE);
			GlStateManager.enableDepth();
			GlStateManager.depthMask(false);
			GlStateManager.disableCull();
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003921569F);
			GlStateManager.color(1F, 1F, 1F, 1F);

			// The camera's left and up, as vanilla turns particles: left is (X, 0, Z), up is (YZ, XZ, XY)
			final float leftX = ActiveRenderInfo.getRotationX(), leftZ = ActiveRenderInfo.getRotationZ();
			final float upX = ActiveRenderInfo.getRotationYZ(), upY = ActiveRenderInfo.getRotationXZ(),
					upZ = ActiveRenderInfo.getRotationXY();
			final float partialTicks = event.getPartialTicks();
			final RenderManager view = mc.getRenderManager();
			final Tessellator tessellator = Tessellator.getInstance();
			final BufferBuilder buffer = tessellator.getBuffer();
			buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
			for (int i = 0; i < PUFFS.size(); i++)
				PUFFS.get(i).render(buffer, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ, leftX, 0F,
						leftZ, upX, upY, upZ);
			tessellator.draw();
			if (soft)
				program.unUse();
		} catch (final Throwable t) {
			SAFE.failed(t, PUFFS::clear);
		} finally {
			if (soft) {
				GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
				GlStateManager.bindTexture(0);
				GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
			}
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
			GlStateManager.enableCull();
			GlStateManager.disableBlend();
			GlStateManager.depthMask(true);
			mc.entityRenderer.disableLightmap();
			RENDER_TIMER.end();
		}
	}

	/**
	 * The fog as the fixed-function pipeline has it now: 0 none, 1 linear, 2 exp, 3 exp2
	 */
	private static float fogMode() {
		if (!GL11.glIsEnabled(GL11.GL_FOG))
			return 0F;
		switch (GL11.glGetInteger(GL11.GL_FOG_MODE)) {
		case GL11.GL_EXP:
			return 2F;
		case GL11.GL_EXP2:
			return 3F;
		default:
			return 1F;
		}
	}
}
