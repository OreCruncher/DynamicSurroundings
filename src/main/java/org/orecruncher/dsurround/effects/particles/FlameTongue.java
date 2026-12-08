// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FlameTongue.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;

/**
 * A tongue of flame. Many small ones overlapping make the fire: each is a soft glowing puff, drawn adding its light to
 * what is behind it (the 26.x line's flame layer: {@link MistPuffs}' additive group here), so where they bunch the fire
 * burns brighter. It burns white-yellow as it leaves the source, then orange, then red as it cools, and shrinks; hot
 * gas is light, so it speeds up as it rises; it flickers, and leans with the wind out in the open. Lit by itself, not
 * the world: fire is as bright at night as by day.
 * <p>
 * The flame jets' tongues, and the firespouts' ({@link FirespoutFlame}).
 */
public class FlameTongue extends SoftPuffParticle {

    /**
     * The waterfall mist's sprites, as the 26.x line's flames use
     */
    public static final ResourceLocation TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID, "textures/particles/waterfall_mist.png");
    static final int SPRITES = 6;

    // Fractions of its life spent flaring in at the start and dying out at the end
    private static final float FADE_IN = 0.1F;
    private static final float FADE_OUT = 0.5F;
    // It shrinks as it burns: to 40% of its starting size by the end
    private static final float GROWTH = -0.6F;
    // How far through its life it is when at its palette's warm color
    private static final float WARM_AT = 0.4F;
    // Buoyancy: the lift a tick, as a particle's gravity (negative rises), and the drag
    static final float BUOYANCY = -0.4F;
    private static final float DRAG = 0.96F;
    // How much it flickers, in size, and how fast, in radians a tick
    private static final float FLICKER = 0.18F;
    private static final float FLICKER_RATE = 1.3F;
    // Full brightness, block and sky: it lights itself
    private static final int FULL_BRIGHT = 0xF000F0;
    // The light a tongue carrying the jet's light casts at its brightest, 0 to 1, and how far, in blocks, for a full
    // jet's tongue: a handful alive at once make the jet's light, rising and fading with them, so it wavers
    static final float LIGHT_STRENGTH = 0.2F;
    static final float LIGHT_RADIUS = 3.5F;

    /**
     * The colors a flame burns through: hottest when new, {@code warm} through the middle of its life, {@code cool}
     * as it dies. A class, not the 26.x line's record (Jabel can't compile records).
     */
    public static final class Palette {
        private final float[] hot;
        private final float[] warm;
        private final float[] cool;

        public Palette(float[] hot, float[] warm, float[] cool) {
            this.hot = hot;
            this.warm = warm;
            this.cool = cool;
        }

        public float[] hot() {
            return this.hot;
        }

        public float[] warm() {
            return this.warm;
        }

        public float[] cool() {
            return this.cool;
        }
    }

    /**
     * Fire: white-yellow, then orange, then red
     */
    public static final Palette FIRE = new Palette(
            new float[]{1F, 0.95F, 0.7F},
            new float[]{1F, 0.55F, 0.12F},
            new float[]{0.75F, 0.15F, 0.04F});
    /**
     * Soul fire: white-cyan, then cyan, then deep blue
     */
    public static final Palette SOUL = new Palette(
            new float[]{0.8F, 1F, 1F},
            new float[]{0.25F, 0.85F, 1F},
            new float[]{0.08F, 0.3F, 0.85F});

    private final float flickerPhase;
    private final float windExposure;
    private final Palette palette;
    // Whether it lights its surroundings, and how far
    protected final boolean carriesLight;
    private final float lightRadius;

    /**
     * A tongue of fire, added to those drawn
     *
     * @param scale        its size, 1 for a full jet's
     * @param carriesLight whether it lights its surroundings
     */
    public static void create(World level, double x, double y, double z, double xd, double yd, double zd, float scale,
                              boolean carriesLight, RandomSource random) {
        add(new FlameTongue(level, x, y, z, xd, yd, zd, scale, carriesLight, FIRE, random));
    }

    protected FlameTongue(World level, double x, double y, double z, double xd, double yd, double zd, float scale,
                          boolean carriesLight, Palette palette, RandomSource random) {
        super(level, x, y, z, SPRITES, random, FADE_IN, FADE_OUT, GROWTH);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 10 + random.nextInt(9);
        this.startSize = (0.12F + random.nextFloat() * 0.08F) * scale;
        this.peakAlpha = 0.6F + random.nextFloat() * 0.3F;
        this.rollSpeed = (random.nextFloat() - 0.5F) * 0.2F;
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        this.friction = DRAG;
        this.gravity = BUOYANCY;
        this.flickerPhase = random.nextFloat() * Mth.TWO_PI;
        this.windExposure = Shelter.exposure(level, new BlockPos(x, y, z));
        this.carriesLight = carriesLight;
        this.lightRadius = LIGHT_RADIUS * scale;
        this.palette = palette;
        this.setColor(palette.hot());
    }

    /**
     * Adds it to those drawn, adding its light
     */
    protected static void add(FlameTongue flame) {
        MistPuffs.add(flame, TEXTURE, true);
    }

    private void setColor(float[] color) {
        this.rCol = color[0];
        this.gCol = color[1];
        this.bCol = color[2];
    }

    @Override
    public void tick() {
        // Leans downwind, as far as it is out in the open
        this.xd += SceneWind.push(SceneWind.x(this.x, this.z), this.windExposure, this.friction);
        this.zd += SceneWind.push(SceneWind.z(this.x, this.z), this.windExposure, this.friction);
        super.tick();
    }

    @Override
    public float getQuadSize(float partialTick) {
        float flicker = 1F + FLICKER * Mth.sin((this.age + partialTick) * FLICKER_RATE + this.flickerPhase);
        return super.getQuadSize(partialTick) * flicker;
    }

    @Override
    protected int lightAt() {
        return FULL_BRIGHT;
    }

    @Override
    public void render(QuadWriter quads, float partialTick, double camX, double camY, double camZ,
                       float leftX, float leftY, float leftZ, float upX, float upY, float upZ) {
        this.setColor(colorAt(this.lifeFraction(partialTick), this.palette));
        super.render(quads, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ);

        if (this.carriesLight && this.peakAlpha > 0F && PointLights.flameLightsOn())
            this.castLight(partialTick, camX, camY, camZ);
    }

    @Override
    protected boolean lightsSurroundings() {
        // Its light reaches past its quad, so it isn't culled to the view while it casts one
        return this.carriesLight && PointLights.flameLightsOn();
    }

    /**
     * How bright it is now next to its brightest, for its light: fading in and out with it, and flickering with it
     */
    protected float brightness(float partialTick) {
        var size = this.getQuadSize(partialTick) / Math.max(super.getQuadSize(partialTick), 1.0E-4F);
        return (this.alpha / this.peakAlpha) * size;
    }

    /**
     * Adds its light where it is, as bright as it is now, relative to the camera as the point lights take them
     */
    protected void castLight(float partialTick, double camX, double camY, double camZ) {
        PointLights.add(
                (float) (Mth.lerp(partialTick, this.xo, this.x) - camX),
                (float) (Mth.lerp(partialTick, this.yo, this.y) - camY),
                (float) (Mth.lerp(partialTick, this.zo, this.z) - camZ),
                this.rCol, this.gCol, this.bCol, LIGHT_STRENGTH * this.brightness(partialTick), this.lightRadius);
    }

    // Reused for the color as it is drawn: particles are drawn on the render thread only
    private static final float[] COLOR = new float[3];

    /**
     * Its color at a point in its life, 0 to 1: from white-yellow through orange to red. The array is reused.
     */
    static float[] colorAt(float life) {
        return colorAt(life, FIRE);
    }

    /**
     * Its color at a point in its life, 0 to 1, burning through a palette's colors. The array is reused.
     */
    static float[] colorAt(float life, Palette palette) {
        float[] from, to;
        float t;
        if (life < WARM_AT) {
            from = palette.hot();
            to = palette.warm();
            t = life / WARM_AT;
        } else {
            from = palette.warm();
            to = palette.cool();
            t = (life - WARM_AT) / (1F - WARM_AT);
        }
        t = Mth.clamp(t, 0F, 1F);
        for (int i = 0; i < 3; i++)
            COLOR[i] = Mth.lerp(t, from[i], to[i]);
        return COLOR;
    }
}
