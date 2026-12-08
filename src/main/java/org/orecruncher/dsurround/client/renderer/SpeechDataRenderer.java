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

package org.orecruncher.dsurround.client.renderer;

import javax.annotation.Nonnull;

import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySpeechData;
import org.orecruncher.dsurround.capabilities.speech.ISpeechData;
import org.orecruncher.dsurround.capabilities.speech.RenderContext;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.lib.Color;
import org.orecruncher.lib.WorldUtils;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.gfx.OpenGlState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

@EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public class SpeechDataRenderer {

	private static final Color B_COLOR = Color.getColor(TextFormatting.BLACK);
	private static final float B_COLOR_ALPHA = 0.5F; // 0.25F;
	private static final Color F_COLOR = Color.getColor(TextFormatting.GOLD);
	private static final float F_COLOR_ALPHA = 0.99F;
	private static final Color F_COLOR_DEPTH = Color.getColor(TextFormatting.GRAY);

	private static RenderManager getRenderManager() {
		return Minecraft.getMinecraft().getRenderManager();
	}

	private static double interpX() {
		return getRenderManager().viewerPosX;
	}

	private static double interpY() {
		return getRenderManager().viewerPosY;
	}

	private static double interpZ() {
		return getRenderManager().viewerPosZ;
	}

	private static boolean isThirdPersonView() {
		final GameSettings settings = getRenderManager().options;
		return settings != null && settings.thirdPersonView == 2;
	}

	private static void doRender(@Nonnull final Entity entity, @Nonnull final ISpeechData data,
			final float partialTicks) {
		final RenderContext ctx = data.getRenderContext();
		if (ctx == null || ctx.numberOfMessages == 0)
			return;

		final FontRenderer font = Minecraft.getMinecraft().fontRenderer;

		// Calculate scale and position
		final float pitch = getRenderManager().playerViewX * (isThirdPersonView() ? -1 : 1);
		final float yaw = -getRenderManager().playerViewY;
		final float locX = ((float) (entity.prevPosX + (entity.posX - entity.prevPosX) * partialTicks - interpX()));
		final float locY = ((float) (entity.prevPosY + (entity.posY - entity.prevPosY) * partialTicks - interpY()));
		final float locZ = ((float) (entity.prevPosZ + (entity.posZ - entity.prevPosZ) * partialTicks - interpZ()));

		final OpenGlState glState = OpenGlState.push();
		try {
			drawBubble(ctx, data, font, locX, locY + entity.height + 0.25F, locZ, yaw, pitch);
		} finally {
			OpenGlState.pop(glState);
		}
	}

	private static void drawBubble(@Nonnull final RenderContext ctx, @Nonnull final ISpeechData data,
			@Nonnull final FontRenderer font, final float x, final float y, final float z, final float yaw,
			final float pitch) {
		GlStateManager.translate(x, y, z);
		GL11.glNormal3f(0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
		final float scale = -1F;
		GlStateManager.scale(scale * 0.015D, scale * 0.015F, scale * 0.015D);

		GlStateManager.disableTexture2D();
		GlStateManager.depthMask(false);
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		GlStateManager.enableAlpha();

		// // Draw the background region
		final float red = B_COLOR.red;
		final float green = B_COLOR.green;
		final float blue = B_COLOR.blue;
		final float alpha = B_COLOR_ALPHA;

		final BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
		buffer.pos(ctx.left, ctx.top, 0.0D).color(red, green, blue, alpha).endVertex();
		buffer.pos(ctx.left, ctx.bottom, 0.0D).color(red, green, blue, alpha).endVertex();
		buffer.pos(ctx.right, ctx.top, 0.0D).color(red, green, blue, alpha).endVertex();
		buffer.pos(ctx.right, ctx.bottom, 0.0D).color(red, green, blue, alpha).endVertex();
		Tessellator.getInstance().draw();

		GlStateManager.enableTexture2D();
		GlStateManager.depthMask(true);
		GlStateManager.translate(0, 0, -0.05F);

		final ObjectArray<String> text = data.getText();
		int lines = ctx.numberOfMessages;
		for (int t = 0; t < ctx.numberOfMessages; t++) {
			final String str = text.get(t);
			final int offset = -lines * 9;
			final int margin = -font.getStringWidth(str) / 2;
			GlStateManager.disableDepth();
			GlStateManager.depthMask(false);
			font.drawString(str, margin, offset, F_COLOR_DEPTH.rgbWithAlpha(F_COLOR_ALPHA));
			GlStateManager.enableDepth();
			GlStateManager.depthMask(true);
			font.drawString(str, margin, offset, F_COLOR.rgbWithAlpha(F_COLOR_ALPHA));
			lines--;
		}
	}

	private static boolean canBeSeen(@Nonnull EntityPlayer player, @Nonnull Entity subject) {
		if (subject.isInvisibleToPlayer(player))
			return false;
		return player.canEntityBeSeen(subject);
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		// Bubbles come only from players' chat and entity chat: with both off there are none, and looking for them
		// walked every loaded entity every frame (0.05 ms a frame, as much as all the area block effects)
		if (!ModOptions.speechBubbles.enableSpeechBubbles && !ModOptions.speechBubbles.enableEntityChat)
			return;
		final EntityPlayer player = EnvironState.getPlayer();
		if (player != null && !SAFE.isFailed()) {
			RENDER_TIMER.begin();
			try {
				renderBubbles(player, event.getPartialTicks());
			} catch (final Throwable t) {
				SAFE.failed(t);
			} finally {
				RENDER_TIMER.end();
			}
		}
	}

	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Unable to draw speech bubbles; they are off until a restart");

	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Speech Bubbles"));

	private static void renderBubbles(@Nonnull final EntityPlayer player, final float partialTicks) {
		// 16 block range
		final int range = 16 * 16;
		final ObjectArray<Entity> entities = WorldUtils.gatherEntitiesInView(player, range, partialTicks);
		for (final Entity e : entities) {
			final ISpeechData data = CapabilitySpeechData.getCapability(e);
			// Something to say before whether it can be seen, a ray trace: asked of every entity in view first
			final RenderContext ctx = data == null ? null : data.getRenderContext();
			if (ctx != null && ctx.numberOfMessages > 0 && canBeSeen(player, e)) {
				doRender(e, data, partialTicks);
			}
		}
	}
}
