// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FireflyDot.java @ bc471c30c7

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.IntBinaryOperator;

/**
 * Where the firefly texture is lit, so a firefly can be drawn as a small bright dot in the middle of its halo, as the
 * 26.x line draws the game's. 1.12.2 has no firefly texture: ours is 8 by 8 with one lit pixel, in a corner, as newer
 * Minecraft's is; drawn whole, the dot would sit off to one side of the halo. Read from the texture, so a resource
 * pack's firefly is found too; read again after resources reload. Client thread. Public, as the firefly is a 1.12.2
 * mote in another package (MoteFireFly).
 */
@SideOnly(Side.CLIENT)
public final class FireflyDot {

    public static final ResourceLocation TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
            "textures/particles/firefly.png");
    // Fainter than this isn't part of the dot
    private static final int MIN_ALPHA = 16;

    /**
     * The lit part of the texture, as fractions of it, square about its middle so it isn't stretched
     */
    public static final class Bounds {
        public static final Bounds WHOLE = new Bounds(0F, 0F, 1F, 1F);

        public final float u0;
        public final float v0;
        public final float u1;
        public final float v1;

        Bounds(final float u0, final float v0, final float u1, final float v1) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }

        /**
         * Its width as a share of the texture's
         */
        public float size() {
            return this.u1 - this.u0;
        }

        @Override
        public boolean equals(final Object o) {
            if (!(o instanceof Bounds))
                return false;
            final Bounds b = (Bounds) o;
            return b.u0 == this.u0 && b.v0 == this.v0 && b.u1 == this.u1 && b.v1 == this.v1;
        }

        @Override
        public int hashCode() {
            return ((Float.hashCode(this.u0) * 31 + Float.hashCode(this.v0)) * 31 + Float.hashCode(this.u1)) * 31
                    + Float.hashCode(this.v1);
        }

        @Override
        public String toString() {
            return "Bounds[" + this.u0 + ", " + this.v0 + ", " + this.u1 + ", " + this.v1 + "]";
        }
    }

    @Nullable
    private static volatile Bounds bounds;
    private static boolean listening;

    private FireflyDot() {
    }

    /**
     * The lit part of the firefly texture; the whole of it if it can't be read or nothing in it is lit
     */
    public static Bounds bounds() {
        var found = bounds;
        if (found == null) {
            listen();
            found = read();
            bounds = found;
        }
        return found;
    }

    // Read again once resources reload (a resource pack's firefly)
    private static void listen() {
        if (listening)
            return;
        listening = true;
        final IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        if (manager instanceof IReloadableResourceManager)
            ((IReloadableResourceManager) manager).registerReloadListener(resources -> bounds = null);
    }

    private static Bounds read() {
        try (IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(TEXTURE);
             InputStream stream = resource.getInputStream()) {
            final BufferedImage image = TextureUtil.readBufferedImage(stream);
            // ARGB: alpha is the top byte
            return find(image.getWidth(), image.getHeight(), (x, y) -> image.getRGB(x, y) >>> 24);
        } catch (IOException | RuntimeException e) {
            ModBase.log().error(String.format("Unable to read %s; fireflies are drawn with all of it", TEXTURE), e);
            return Bounds.WHOLE;
        }
    }

    /**
     * The smallest square about the lit pixels' middle that holds them all, as fractions of the texture; the whole
     * texture if none is lit
     */
    static Bounds find(int width, int height, IntBinaryOperator alphaAt) {
        int minX = width, minY = height, maxX = -1, maxY = -1;
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (alphaAt.applyAsInt(x, y) >= MIN_ALPHA) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
        if (maxX < 0)
            return Bounds.WHOLE;
        int side = Math.max(maxX - minX, maxY - minY) + 1;
        // Square about the middle, kept inside the texture
        int x0 = clamp((minX + maxX + 1 - side) / 2, 0, Math.max(0, width - side));
        int y0 = clamp((minY + maxY + 1 - side) / 2, 0, Math.max(0, height - side));
        return new Bounds((float) x0 / width, (float) y0 / height, (float) Math.min(width, x0 + side) / width, (float) Math.min(height, y0 + side) / height);
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }
}
