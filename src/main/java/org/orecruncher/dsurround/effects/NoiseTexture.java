// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/NoiseTexture.java @ d3c3c35165
// 26.x not taken: 49a920d08e NativeImage is newer Minecraft's; the texture is made with OpenGL here

package org.orecruncher.dsurround.effects;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;
import org.orecruncher.lib.random.XorShiftRandom;

import java.util.Random;

/**
 * Noise textures for shaders: a random value a texel, in red (and another in green), read smoothly between texels and
 * repeating. A shader reads smooth value noise from one with a single read, in place of working out the four corners
 * of its cell:
 * <pre>
 * float noise(vec2 p) {
 *     vec2 cell = floor(p);
 *     vec2 f = fract(p);
 *     f = f * f * (3.0 - 2.0 * f);
 *     return texture2D(NoiseSampler, (cell + f + 0.5) / NOISE_SIZE).r;
 * }
 * </pre>
 * Made on the render thread. The values come from OreLib's {@code XorShiftRandom}, not 26.x's generator: the same
 * kind of noise, other numbers.
 */
public final class NoiseTexture {

    // Mixed into the seed for the second channel's values, so they have nothing to do with the first's
    private static final long GREEN_SEED = 0x9E3779B97F4A7C15L;

    private NoiseTexture() {
    }

    /**
     * A noise texture {@code size} texels each way, the same each time for a seed, read smoothly between texels and
     * repeating. Green holds a second noise, independent of red, for a shader wanting two at the same point from one
     * read.
     */
    public static DynamicTexture create(int size, long seed) {
        var noise = new DynamicTexture(size, size);
        final int[] pixels = noise.getTextureData();
        final Random reds = new XorShiftRandom(seed);
        final Random greens = new XorShiftRandom(seed ^ GREEN_SEED);
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = 0xFF000000 | reds.nextInt(256) << 16 | greens.nextInt(256) << 8;
        noise.updateDynamicTexture();
        // Uploading leaves it nearest and repeating; shaders need it read smoothly between texels
        GlStateManager.bindTexture(noise.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        return noise;
    }
}
