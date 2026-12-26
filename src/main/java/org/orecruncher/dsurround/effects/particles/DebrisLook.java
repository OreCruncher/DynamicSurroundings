// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/DebrisLook.java @ 9c8a959433

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.BlockGrass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * How a piece of debris looks: a sprite of the block atlas, the part of it shown, and its color. A scrap of a plant
 * shows part of the block's texture, tinted as the game tints the block's own particles (so seasonal colors follow); a
 * falling leaf handed over shows its part of the leaf sheet in its own color.
 * <p>
 * 1.12.2 lets go of a sprite's pixels once the models are baked, so where a texture has something to show is read
 * from its file, once a sprite, and kept while the sprite is. The falling leaves' sheet is stitched into the block
 * atlas ({@link #FALLING_LEAF}) so a leaf that settles is drawn in the debris' layer.
 */
@SideOnly(Side.CLIENT)
public final class DebrisLook {

    // The falling leaves' sheet (2x2 leaves), as a sprite of the block atlas
    private static final ResourceLocation FALLING_LEAF_SPRITE = new ResourceLocation(ModInfo.RESOURCE_ID, "particles/falling_leaf");
    // The game's block particles are drawn this much darker than the block's color
    private static final float TERRAIN_SHADE = 0.6F;
    // How many pixels are tried for one that isn't see-through, to center a scrap on
    private static final int OPAQUE_TRIES = 12;
    // Each sprite's pixels that aren't see-through, read from its file; none where it couldn't be read
    @Lifetime(value = Lifetime.Scope.GAME, note = "by sprite, weakly")
    private static final Map<TextureAtlasSprite, Opacity> OPACITY = new WeakHashMap<>();
    private static final Opacity UNKNOWN = new Opacity(0, 0, new boolean[0]);

    @Nullable
    private static TextureAtlasSprite fallingLeaf;

    private final TextureAtlasSprite sprite;
    private final float u;
    private final float v;
    private final float span;
    private final float red;
    private final float green;
    private final float blue;

    /**
     * @param u    where the part shown starts across the sprite, 0 to 1
     * @param v    and down it
     * @param span how much of the sprite it shows across and down, 0 to 1
     * @param red  its color, 0 to 1 a channel
     */
    public DebrisLook(TextureAtlasSprite sprite, float u, float v, float span, float red, float green, float blue) {
        this.sprite = sprite;
        this.u = u;
        this.v = v;
        this.span = span;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    @SubscribeEvent
    public static void stitching(TextureStitchEvent.Pre event) {
        if (event.getMap() == Minecraft.getMinecraft().getTextureMapBlocks())
            fallingLeaf = event.getMap().registerSprite(FALLING_LEAF_SPRITE);
    }

    @SubscribeEvent
    public static void stitched(TextureStitchEvent.Post event) {
        OPACITY.clear();
    }

    /**
     * A scrap of a block, from the part of its texture given: somewhere it has something to show, as a plant's texture
     * is mostly see-through
     *
     * @param state the block as it is drawn (its actual state: a tall plant's upper half has its kind from below)
     * @param span  how much of the texture it shows across and down, 0 to 1
     * @param rows  the share of the texture's height, from its top, the scrap is centered in (a flower's petals are at
     *              the top)
     * @return none if no pixel tried had anything to show
     */
    @Nullable
    public static DebrisLook ofBlock(World level, IBlockState state, BlockPos pos, float span, float rows, Random random) {
        TextureAtlasSprite sprite = Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getTexture(state);
        float[] window = window(sprite, span, rows, random);
        if (window == null)
            return null;
        float red = TERRAIN_SHADE, green = TERRAIN_SHADE, blue = TERRAIN_SHADE;
        // As the game's block particles (ParticleDigging.multiplyColor), grass blocks aside
        if (!(state.getBlock() instanceof BlockGrass)) {
            int color = Minecraft.getMinecraft().getBlockColors().colorMultiplier(state, level, pos, 0);
            red *= (color >> 16 & 0xFF) / 255F;
            green *= (color >> 8 & 0xFF) / 255F;
            blue *= (color & 0xFF) / 255F;
        }
        return new DebrisLook(sprite, window[0], window[1], span, red, green, blue);
    }

    /**
     * One of the falling leaves' sheet (0 to 3), in its color; none if the sheet isn't in the atlas
     */
    @Nullable
    public static DebrisLook ofFallingLeaf(int frame, float red, float green, float blue) {
        TextureAtlasSprite sprite = fallingLeaf;
        if (sprite == null)
            return null;
        return new DebrisLook(sprite, (frame % 2) * 0.5F, (frame / 2) * 0.5F, 0.5F, red, green, blue);
    }

    /**
     * Where a part of a sprite {@code span} across starts, across and down, centered on a pixel that isn't
     * see-through in the top {@code rows} of it; none if no pixel tried was. Where the sprite's file can't be read,
     * its middle.
     */
    @Nullable
    static float[] window(TextureAtlasSprite sprite, float span, float rows, Random random) {
        Opacity opacity = opacity(sprite);
        if (opacity == UNKNOWN)
            return new float[]{(1F - span) / 2F, Math.max(0F, Math.min(1F - span, rows / 2F - span / 2F))};
        int rowsDown = Math.max(1, Math.round(opacity.height * Math.min(1F, Math.max(0F, rows))));
        for (int i = 0; i < OPAQUE_TRIES; i++) {
            int x = random.nextInt(opacity.width);
            int y = random.nextInt(rowsDown);
            if (!opacity.opaque[y * opacity.width + x])
                continue;
            float u = Math.min(1F - span, Math.max(0F, (x + 0.5F) / opacity.width - span / 2F));
            float v = Math.min(1F - span, Math.max(0F, (y + 0.5F) / opacity.height - span / 2F));
            return new float[]{u, v};
        }
        return null;
    }

    private static Opacity opacity(TextureAtlasSprite sprite) {
        Opacity known = OPACITY.get(sprite);
        if (known == null) {
            known = read(sprite);
            OPACITY.put(sprite, known);
        }
        return known;
    }

    // The sprite's first frame from its file
    private static Opacity read(TextureAtlasSprite sprite) {
        ResourceLocation name = new ResourceLocation(sprite.getIconName());
        ResourceLocation file = new ResourceLocation(name.getResourceDomain(), "textures/" + name.getResourcePath() + ".png");
        try (IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(file);
             InputStream stream = resource.getInputStream()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null)
                return UNKNOWN;
            int width = image.getWidth();
            // An animated texture's frames are stacked down it, each as tall as it is wide
            int height = Math.min(image.getHeight(), width);
            boolean[] opaque = new boolean[width * height];
            boolean any = false;
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width; x++)
                    any |= opaque[y * width + x] = (image.getRGB(x, y) >>> 24) != 0;
            return any ? new Opacity(width, height, opaque) : UNKNOWN;
        } catch (Exception ignored) {
            // A texture from somewhere other than a file (made in code): its middle is shown
            return UNKNOWN;
        }
    }

    public TextureAtlasSprite sprite() {
        return this.sprite;
    }

    public float red() {
        return this.red;
    }

    public float green() {
        return this.green;
    }

    public float blue() {
        return this.blue;
    }

    public float u0() {
        return this.sprite.getInterpolatedU(this.u * 16D);
    }

    public float u1() {
        return this.sprite.getInterpolatedU((this.u + this.span) * 16D);
    }

    public float v0() {
        return this.sprite.getInterpolatedV(this.v * 16D);
    }

    public float v1() {
        return this.sprite.getInterpolatedV((this.v + this.span) * 16D);
    }

    private static final class Opacity {
        final int width;
        final int height;
        final boolean[] opaque;

        Opacity(int width, int height, boolean[] opaque) {
            this.width = width;
            this.height = height;
            this.opaque = opaque;
        }
    }
}
