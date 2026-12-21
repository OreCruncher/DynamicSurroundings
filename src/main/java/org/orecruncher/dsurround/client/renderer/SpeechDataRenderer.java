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

import java.util.ArrayList;
import java.util.List;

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
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.Color;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.gfx.OpenGlState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public class SpeechDataRenderer {

	private static final Color B_COLOR = Color.getColor(TextFormatting.BLACK);
	private static final float B_COLOR_ALPHA = 0.5F; // 0.25F;
	private static final Color F_COLOR = Color.getColor(TextFormatting.GOLD);
	private static final float F_COLOR_ALPHA = 0.99F;
	private static final Color F_COLOR_DEPTH = Color.getColor(TextFormatting.GRAY);
	private static final int TEXT = F_COLOR.rgbWithAlpha(F_COLOR_ALPHA);
	private static final int TEXT_BEHIND = F_COLOR_DEPTH.rgbWithAlpha(F_COLOR_ALPHA);

	// Within 16 blocks
	private static final double RANGE_SQ = 16 * 16;

	// The entities with something to say. Bubbles were looked for by walking every loaded entity each frame, testing
	// each within range against the view (a new Frustum, the matrices read back from GL) before asking whether it had
	// anything to say, and every living entity's speech data was ticked: now only these. Client thread only
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "those with messages showing: dropped when silent, dead or in another world")
	private static final List<Entity> SPEAKERS = new ArrayList<>();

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

	// Drawn with the bubble's matrix pushed; the state, set as it needs, is put back once for all of them
	private static void drawBubble(@Nonnull final Entity entity, @Nonnull final ISpeechData data,
			@Nonnull final RenderContext ctx, final float partialTicks) {
		final FontRenderer font = Minecraft.getMinecraft().fontRenderer;
		final float pitch = getRenderManager().playerViewX * (isThirdPersonView() ? -1 : 1);
		final float yaw = -getRenderManager().playerViewY;
		final float x = (float) (entity.prevPosX + (entity.posX - entity.prevPosX) * partialTicks - interpX());
		final float y = (float) (entity.prevPosY + (entity.posY - entity.prevPosY) * partialTicks - interpY())
				+ entity.height + 0.25F;
		final float z = (float) (entity.prevPosZ + (entity.posZ - entity.prevPosZ) * partialTicks - interpZ());

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x, y, z);
			GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
			GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
			GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
			final float scale = -1F;
			GlStateManager.scale(scale * 0.015D, scale * 0.015F, scale * 0.015D);

			GlStateManager.disableTexture2D();
			GlStateManager.depthMask(false);
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
			GlStateManager.enableAlpha();

			// The background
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

			// Each line twice: gray through whatever is in front, then gold where nothing is
			final ObjectArray<String> text = data.getText();
			int lines = ctx.numberOfMessages;
			for (int t = 0; t < ctx.numberOfMessages; t++) {
				final String str = text.get(t);
				final int offset = -lines * 9;
				final int margin = -ctx.lineWidths[t] / 2;
				GlStateManager.disableDepth();
				GlStateManager.depthMask(false);
				font.drawString(str, margin, offset, TEXT_BEHIND);
				GlStateManager.enableDepth();
				GlStateManager.depthMask(true);
				font.drawString(str, margin, offset, TEXT);
				lines--;
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}

	private static boolean canBeSeen(@Nonnull EntityPlayer player, @Nonnull Entity subject) {
		if (subject.isInvisibleToPlayer(player))
			return false;
		return player.canEntityBeSeen(subject);
	}

	/**
	 * Puts the entity among those with something to say, as a line is added to its speech data
	 * ({@link CapabilitySpeechData#addMessage}). Client thread only
	 */
	public static void speaking(@Nonnull final Entity entity) {
		// By identity: Entity's equals is its id, which an entity of another world can share
		for (int i = 0; i < SPEAKERS.size(); i++)
			if (SPEAKERS.get(i) == entity)
				return;
		SPEAKERS.add(entity);
	}

	/**
	 * Takes the lines that have had their time off the speakers, and the speakers with none left, dead or not in the
	 * player's world off the list
	 */
	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END || SPEAKERS.isEmpty())
			return;
		final World world = Minecraft.getMinecraft().world;
		final int tick = EnvironState.getTickCounter();
		for (int i = SPEAKERS.size() - 1; i >= 0; i--) {
			final Entity entity = SPEAKERS.get(i);
			final ISpeechData data = entity.world == world && entity.isEntityAlive()
					? CapabilitySpeechData.getCapability(entity)
					: null;
			if (data != null)
				data.onUpdate(tick);
			final RenderContext ctx = data == null ? null : data.getRenderContext();
			if (ctx == null || ctx.numberOfMessages == 0)
				SPEAKERS.remove(i);
		}
	}

	@SubscribeEvent
	public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
		if (event.getWorld().isRemote)
			SPEAKERS.clear();
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		// Both off, the bubbles showing go at once
		if (!ModOptions.speechBubbles.enableSpeechBubbles && !ModOptions.speechBubbles.enableEntityChat)
			SPEAKERS.clear();
		if (SPEAKERS.isEmpty() || SAFE.isFailed() || !Minecraft.isGuiEnabled())
			return;
		final EntityPlayer player = EnvironState.getPlayer();
		if (player == null)
			return;
		RENDER_TIMER.begin();
		OpenGlState glState = null;
		try {
			Frustum frustum = null;
			for (int i = 0; i < SPEAKERS.size(); i++) {
				final Entity e = SPEAKERS.get(i);
				if (e.world != player.world || !e.isEntityAlive() || player.getDistanceSq(e) > RANGE_SQ)
					continue;
				final ISpeechData data = CapabilitySpeechData.getCapability(e);
				final RenderContext ctx = data == null ? null : data.getRenderContext();
				if (ctx == null || ctx.numberOfMessages == 0)
					continue;
				if (!e.ignoreFrustumCheck) {
					// Made once a speaker is near: making one reads the view's matrices back from GL
					if (frustum == null) {
						frustum = new Frustum();
						frustum.setPosition(interpX(), interpY(), interpZ());
					}
					if (!frustum.isBoundingBoxInFrustum(e.getEntityBoundingBox()))
						continue;
				}
				// The ray trace last
				if (!canBeSeen(player, e))
					continue;
				if (glState == null)
					glState = OpenGlState.push();
				drawBubble(e, data, ctx, event.getPartialTicks());
			}
		} catch (final Throwable t) {
			SAFE.failed(t);
		} finally {
			if (glState != null) {
				// The text left its own color set, as vanilla's nameplates put back white after theirs
				GlStateManager.color(1F, 1F, 1F, 1F);
				OpenGlState.pop(glState);
			}
			RENDER_TIMER.end();
		}
	}

	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Unable to draw speech bubbles; they are off until a restart");

	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Speech Bubbles"));
}
