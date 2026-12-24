// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.effects.IdleRelease;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;

/**
 * A copy of the color of the framebuffer being drawn into, as a texture, for a pass that redraws the scene from it
 * (the heat haze, which bends it): unlike {@link SceneDepth}'s, copied each time it is asked for, as the effects drawn
 * before the pass change the color. Read smoothly between texels and held at the edges. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class SceneColor {

    private static int texture = -1;
    private static int width;
    private static int height;
    // Let go once unused for a while (no heat haze about, or off): made again at the next copy
    private static final IdleRelease.Use USE = IdleRelease.register(SceneColor::release);

    private SceneColor() {
    }

    /**
     * Copies what the bound framebuffer holds now and binds the copy to the current texture unit
     */
    public static void copyAndBind(int frameWidth, int frameHeight) {
        if (texture < 0)
            texture = GlStateManager.generateTexture();
        USE.used();
        GlStateManager.bindTexture(texture);
        if (frameWidth != width || frameHeight != height) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, frameWidth, frameHeight, 0, GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            width = frameWidth;
            height = frameHeight;
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, frameWidth, frameHeight);
    }

    private static void release() {
        if (texture >= 0) {
            GlStateManager.deleteTexture(texture);
            texture = -1;
            width = height = 0;
        }
    }
}
