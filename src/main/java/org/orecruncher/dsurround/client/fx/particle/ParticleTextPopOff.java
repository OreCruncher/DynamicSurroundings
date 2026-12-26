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

import org.orecruncher.lib.Color;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleTextPopOff extends ParticleBase {

	protected static final float GRAVITY = 0.8F;
	protected static final float SIZE = 3.0F;
	protected static final int LIFESPAN = 12;
	protected static final double BOUNCE_STRENGTH = 1.5F;
	protected static final int SHADOW_COLOR = Color.BLACK.rgbWithAlpha(1F);

	protected int renderColor = Color.WHITE.rgbWithAlpha(1F);

	protected String text;
	protected float drawX;
	protected float drawY;

	public ParticleTextPopOff(final World world, final String text, final Color color, final double x, final double y,
			final double z) {
		this(world, text, color, x, y, z, 0.001D, 0.05D * BOUNCE_STRENGTH, 0.001D);
	}

	public ParticleTextPopOff(final World world, final String text, final Color color, final double x, final double y,
			final double z, final double dX, final double dY, final double dZ) {
		super(world, x, y, z, dX, dY, dZ);

		this.renderColor = color.rgbWithAlpha(1F);
		this.motionX = dX;
		this.motionY = dY;
		this.motionZ = dZ;
		final float dist = MathHelper
				.sqrt(this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ);
		this.motionX = (this.motionX / dist * 0.12D);
		this.motionY = (this.motionY / dist * 0.12D);
		this.motionZ = (this.motionZ / dist * 0.12D);
		this.particleTextureJitterX = 1.5F;
		this.particleTextureJitterY = 1.5F;
		this.particleGravity = GRAVITY;
		this.particleScale = SIZE;
		this.particleMaxAge = LIFESPAN;

		setText(text);
	}

	public ParticleTextPopOff setText(@Nonnull final String text) {
		this.text = text;
		this.drawX = -MathHelper.floor(this.font.getStringWidth(this.text) / 2.0F) + 1;
		this.drawY = -MathHelper.floor(this.font.FONT_HEIGHT / 2.0F) + 1;
		return this;
	}

	public ParticleTextPopOff setColor(@Nonnull final Color color) {
		this.renderColor = color.rgbWithAlpha(1F);
		return this;
	}

	@Override
	public void renderParticle(@Nonnull BufferBuilder worldRendererIn, @Nonnull Entity entityIn, float partialTicks, float rotationX,
							   float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {

		final float pitch = this.manager.playerViewX * (isThirdPersonView() ? -1 : 1);
		final float yaw = -this.manager.playerViewY;

		final float locX = ((float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpX()));
		final float locY = ((float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpY()));
		final float locZ = ((float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpZ()));

		this.particleScale = scaleAt((this.particleAge + partialTicks) / 20F);

		// The text changes only the matrix, the color, the alpha test (drawString turns it on) and the bound texture:
		// the matrix and the color put back here, not the whole state, which read some 20 values back from GL for
		// every number on screen
		GlStateManager.pushMatrix();
		GlStateManager.translate(locX, locY, locZ);
		GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
		GlStateManager.scale(-1.0F, -1.0F, 1.0F);
		GlStateManager.scale(this.particleScale * 0.008D, this.particleScale * 0.008D, this.particleScale * 0.008D);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 0.003662109F);
		this.font.drawString(this.text, this.drawX, this.drawY, SHADOW_COLOR, false);
		GlStateManager.translate(-0.3F, -0.3F, -0.001F);
		this.font.drawString(this.text, this.drawX, this.drawY, this.renderColor, false);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, OpenGlHelper.lastBrightnessX,
				OpenGlHelper.lastBrightnessY);
		// The text left its own color set, as vanilla's nameplates put back white after theirs
		GlStateManager.color(1F, 1F, 1F, 1F);
		GlStateManager.popMatrix();
	}

	// It grows to three times its size, then shrinks, by its age rather than each frame drawn (which ran twice as fast
	// at 144 frames a second as at 60): at the rates it had at 60, x1.08 a frame growing and x0.96 shrinking
	private static final float GROW_RATE = (float) (Math.log(1.08) * 60);
	private static final float SHRINK_RATE = (float) (-Math.log(0.96) * 60);
	private static final float GROW_SECONDS = (float) (Math.log(3) / GROW_RATE);

	/**
	 * Its size {@code seconds} after it appeared
	 */
	static float scaleAt(final float seconds) {
		if (seconds < GROW_SECONDS)
			return SIZE * (float) Math.exp(GROW_RATE * seconds);
		return SIZE * 3F * (float) Math.exp(-SHRINK_RATE * (seconds - GROW_SECONDS));
	}

	/**
	 * Not what makes it write its depth: on layer 3 it is drawn by ParticleManager.renderLitParticles, which never reads
	 * this (only renderParticles' layers 0 to 2 turn the depth mask off by it), with the depth mask already on after the
	 * entities. So it writes its depth, and the water drawn after the particles stays behind a number rather than over
	 * it. Kept false so it says the same should it ever move to a lower layer. The letters are solid and the space
	 * around them is dropped by the alpha test, so it hides only what the letters cover anyway.
	 */
	@Override
	public boolean shouldDisableDepth() {
		return false;
	}

	@Override
	public int getFXLayer() {
		return 3;
	}
}
