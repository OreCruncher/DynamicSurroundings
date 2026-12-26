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

package org.orecruncher.dsurround.lib;

import java.nio.FloatBuffer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;

import org.orecruncher.dsurround.effects.IdleRelease;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A copy of the depth of the framebuffer being drawn into, as a texture, for effects drawn at the end of the world that
 * look at what is behind them (point lights, soft particles): copied once a frame, whichever asks first, and shared.
 * 1.12.2's translucent blocks leave no depth, so it holds what is solid. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class SceneDepth {

	private static int texture = -1;
	private static int width;
	private static int height;
	// What the copy was made for: the frame's RenderWorldLastEvent, a new one each frame
	@Nullable
	private static Object copiedFor;
	// Let go once unused for a while (the mist and the lights gone from view, or off): made again at the next bind
	private static final IdleRelease.Use USE = IdleRelease.register(SceneDepth::release);

	private SceneDepth() {
	}

	/**
	 * Binds the copy to the current texture unit, copying the depth first if this frame hasn't yet. (A blit into a
	 * texture of the framebuffer's own format measured no faster.)
	 *
	 * @param frame something new each frame and the same through it (the frame's RenderWorldLastEvent)
	 */
	public static void bind(@Nonnull final Object frame, final int frameWidth, final int frameHeight) {
		if (texture < 0)
			texture = GlStateManager.generateTexture();
		USE.used();
		GlStateManager.bindTexture(texture);
		if (frame == copiedFor && frameWidth == width && frameHeight == height)
			return;
		if (frameWidth != width || frameHeight != height) {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, frameWidth, frameHeight, 0,
					GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (FloatBuffer) null);
			width = frameWidth;
			height = frameHeight;
		}
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, frameWidth, frameHeight);
		copiedFor = frame;
	}

	private static void release() {
		if (texture >= 0) {
			GlStateManager.deleteTexture(texture);
			texture = -1;
			width = height = 0;
			copiedFor = null;
		}
	}
}
