// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WaterfallMist.java @ d3c3c35165
// 26.x not taken: e901bb1066 the Vanilla mist style's geyser sprites, which 1.12.2 hasn't: its vanilla style is the
// game's smoke frames, as this line's steam has them (ParticleSteamCloud)

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.config.PuffStyle;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;
import org.orecruncher.lib.Color;

/**
 * A puff of mist thrown up where a waterfall lands. Many of them overlapping make the mist, so each is small and
 * simple: it is thrown out from the impact, slowed by drag while slowly rising (it is lighter than air), grows as it
 * spreads, turns, and fades in quickly and out slowly, as a {@link SoftPuffParticle} does, drawn soft so it fades into
 * the rock instead of cutting through it.
 * <p>
 * What makes it churn: the roll of air a waterfall drives where it lands. The falling water drags air down; it spreads
 * out along the surface, rises further out, and is drawn back in toward the falling water above, and down again.
 * Puffs circulate around a ring encircling the impact the same way, and wobble a little each in its own rhythm so no
 * two follow the same path.
 * <p>
 * Its look follows the mist style ({@link PuffStyle}): the waterfall_mist sprites (textures/particles/waterfall_mist.png,
 * six side by side), drawn soft; or, the vanilla style, one of the game's fuller smoke frames (5 to 7 of
 * textures/particle/particles.png, as the steam has them), half the size, more solid and with an eased fade, drawn
 * plainly ({@link org.orecruncher.dsurround.client.fx.particle.MistPuffs#addPlain}), so cut off where it meets blocks as
 * the game's particles are. 26.x's vanilla style is the game's geyser puffs, which 1.12.2 hasn't. Either way one sprite
 * is picked at random and kept, and it moves the same.
 */
public class WaterfallMist extends SoftPuffParticle {

    // Fractions of its life spent fading in at the start and out at the end
    private static final float FADE_IN = 0.15F;
    private static final float FADE_OUT = 0.5F;
    // How much it grows over its life: 1.5 makes it 2.5 times its starting size by the end
    private static final float GROWTH = 1.5F;
    // How far toward white the biome's water color is shifted
    private static final float WHITENESS = 0.65F;
    // Its alpha once faded in: this, and up to this much more. Many overlap, so each is faint.
    private static final float MIN_ALPHA = 0.2F;
    private static final float ALPHA_RANGE = 0.2F;
    // The vanilla style's, as 26.x's: half size (solid puffs at full size crowd the fall), a little more solid, and a
    // longer fade out, eased, as its sprites are solid to their edges
    private static final float VANILLA_SIZE = 0.5F;
    private static final float VANILLA_MIN_ALPHA = 0.25F;
    private static final float VANILLA_ALPHA_RANGE = 0.15F;
    private static final float VANILLA_FADE_OUT = 0.7F;
    // The vanilla style's sprites: the smoke's fuller frames in textures/particle/particles.png, a 16 by 16 grid, from
    // this cell along its top row
    static final int VANILLA_SPRITES = 3;
    static final int VANILLA_FIRST_CELL = 5;
    // A cell's width in the grid, a little short of a sixteenth as vanilla's particles take it, so the next cell's
    // edge doesn't bleed in
    private static final float CELL = 0.0624375F;
    // The sprites, side by side in one texture
    static final int SPRITES = 6;

    // The roll: how hard puffs are pushed around the ring, in blocks per tick per tick, at its core. Against the drag
    // that settles at about 0.1 blocks a tick, so a puff makes part of a turn in its life.
    private static final double CHURN = 0.008D;
    // The ring around the impact: its radius and height above the water, for the smallest waterfall and how much
    // more for each block of drop
    private static final double RING_RADIUS = 0.8D;
    private static final double RING_RADIUS_PER_STRENGTH = 0.12D;
    private static final double RING_HEIGHT = 0.3D;
    private static final double RING_HEIGHT_PER_STRENGTH = 0.08D;
    // How quickly the roll weakens away from the ring's core, in blocks: it halves this far out
    private static final double CHURN_FALLOFF = 1.0D;

    // Turbulence: each puff's own wobble, in blocks per tick per tick
    private static final double WOBBLE = 0.003D;

    // Where the waterfall lands (the center of the impact, on the water's surface), and its ring
    private final double centerX;
    private final double centerZ;
    private final double surfaceY;
    private final double ringRadius;
    private final double ringHeight;
    private final double churn;

    // This puff's wobble: a rate and a starting point in its cycle for each direction
    private final float wobbleRateX;
    private final float wobbleRateY;
    private final float wobbleRateZ;
    private final float wobblePhaseX;
    private final float wobblePhaseY;
    private final float wobblePhaseZ;

    /**
     * A mist puff.
     *
     * @param xd       starting velocity, in blocks per tick; drag slows it
     * @param centerX  the center of the impact, where the waterfall lands
     * @param surfaceY the height of the water's surface there
     * @param strength the waterfall's strength, the height of its drop: a bigger waterfall makes bigger puffs and a
     *                 bigger, stronger roll
     * @param style    how it looks
     */
    public static WaterfallMist create(World level, double x, double y, double z, double xd, double yd, double zd,
                                       double centerX, double surfaceY, double centerZ, int strength, PuffStyle style,
                                       RandomSource random) {
        return new WaterfallMist(level, x, y, z, xd, yd, zd, centerX, surfaceY, centerZ, strength,
                style == PuffStyle.VANILLA, random);
    }

    // How much of the wind reaches it, 0 to 1, from where it began
    private final float windExposure;
    // Drawn as the vanilla style has it
    private final boolean vanilla;

    protected WaterfallMist(World level, double x, double y, double z, double xd, double yd, double zd,
                            double centerX, double surfaceY, double centerZ, int strength, boolean vanilla,
                            RandomSource random) {
        super(level, x, y, z, vanilla ? VANILLA_SPRITES : SPRITES, random, FADE_IN, vanilla ? VANILLA_FADE_OUT : FADE_OUT,
                GROWTH);
        this.vanilla = vanilla;
        this.easedFade = vanilla;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;

        this.centerX = centerX;
        this.centerZ = centerZ;
        this.surfaceY = surfaceY;
        this.ringRadius = RING_RADIUS + strength * RING_RADIUS_PER_STRENGTH;
        this.ringHeight = RING_HEIGHT + strength * RING_HEIGHT_PER_STRENGTH;
        this.churn = CHURN * (1D + strength * 0.05D);

        this.lifetime = 20 + random.nextInt(40);
        // Half the puff's width, as a particle's size is; 0.2 to 0.4 blocks, 15% more for each block of drop. Every
        // waterfall makes the same number of puffs, so a bigger one fills its bigger cloud with bigger puffs: its ring
        // (see RING_RADIUS) covers about 4.7 times the area at strength 10 as at 1, and this makes its puffs about 2.2
        // times as wide, to cover it about as densely.
        this.startSize = (0.2F + random.nextFloat() * 0.2F) * (1F + strength * 0.15F) * (vanilla ? VANILLA_SIZE : 1F);
        this.peakAlpha = vanilla
                ? VANILLA_MIN_ALPHA + random.nextFloat() * VANILLA_ALPHA_RANGE
                : MIN_ALPHA + random.nextFloat() * ALPHA_RANGE;

        this.friction = 0.92F;
        this.windExposure = Shelter.exposure(level, new BlockPos(x, y, z));
        // Negative gravity: it rises, slowly
        this.gravity = -0.015F;
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        // Up to about 3.4 degrees a tick, either way
        this.rollSpeed = (random.nextFloat() - 0.5F) * 0.12F;

        // Each a full cycle every 1.5 to 4 seconds, from anywhere in it
        this.wobbleRateX = 0.08F + random.nextFloat() * 0.13F;
        this.wobbleRateY = 0.08F + random.nextFloat() * 0.13F;
        this.wobbleRateZ = 0.08F + random.nextFloat() * 0.13F;
        this.wobblePhaseX = random.nextFloat() * Mth.TWO_PI;
        this.wobblePhaseY = random.nextFloat() * Mth.TWO_PI;
        this.wobblePhaseZ = random.nextFloat() * Mth.TWO_PI;

        // The biome's water color, shifted toward white
        Color biomeColor = BiomeUtil.getColorForLiquid(level, new BlockPos(x, y, z));
        this.rCol = Mth.lerp(WHITENESS, biomeColor.red, 1F);
        this.gCol = Mth.lerp(WHITENESS, biomeColor.green, 1F);
        this.bCol = Mth.lerp(WHITENESS, biomeColor.blue, 1F);
    }

    @Override
    public void tick() {
        this.churn();
        this.wobble();
        // Drifts downwind, as far as it is out in the open
        this.xd += SceneWind.push(SceneWind.x(this.x, this.z), this.windExposure, this.friction);
        this.zd += SceneWind.push(SceneWind.z(this.x, this.z), this.windExposure, this.friction);
        // Ages it (removing it at the end of its life), moves it with drag and the slow rise, and turns it
        super.tick();
    }

    /**
     * Pushes the puff around the ring encircling the impact, in the upright plane through the impact's center: out
     * below the ring, up outside it, in above it, and down inside it, as the air rolls where a waterfall lands.
     */
    private void churn() {
        double dx = this.x - this.centerX;
        double dz = this.z - this.centerZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-4D)
            return; // Right at the center there is no "outward"; a tick of drift moves it off

        // Where it is relative to the ring's core: out (+) or in (-) from it, and above (+) or below (-) it
        double out = distance - this.ringRadius;
        double up = (this.y - this.surfaceY) - this.ringHeight;
        double fromCore = Math.sqrt(out * out + up * up);
        if (fromCore < 1.0E-4D)
            return;

        // Around the core: below it that is outward, outside it upward, above it inward, inside it downward
        double push = this.churn / (1D + fromCore / CHURN_FALLOFF);
        double outward = -up / fromCore * push;
        double upward = out / fromCore * push;

        // The downward pull stops at the water: air isn't drawn down into it. Without this, puffs starting under the
        // surface inside the ring were held there, and about a quarter never came up into view.
        if (upward < 0D && this.y < this.surfaceY)
            upward = 0D;

        this.xd += dx / distance * outward;
        this.zd += dz / distance * outward;
        this.yd += upward;
    }

    /**
     * Whether it is drawn as the vanilla style has it: plainly, with the game's particle texture
     */
    public boolean isVanilla() {
        return this.vanilla;
    }

    // The vanilla style shows its smoke frame's cell of the game's particle texture
    @Override
    protected float u0() {
        return this.vanilla ? vanillaU0(this.sprite) : super.u0();
    }

    @Override
    protected float u1() {
        return this.vanilla ? vanillaU0(this.sprite) + CELL : super.u1();
    }

    /**
     * Where the vanilla style's smoke frame starts across the game's particle texture
     *
     * @param sprite which of its frames, 0 to {@link #VANILLA_SPRITES} - 1
     */
    static float vanillaU0(int sprite) {
        return (VANILLA_FIRST_CELL + sprite) / 16F;
    }

    /**
     * How tall (and wide) a cell of the game's particle texture is, as drawn
     */
    static float cell() {
        return CELL;
    }

    @Override
    protected float v0() {
        return this.vanilla ? 0F : super.v0();
    }

    @Override
    protected float v1() {
        return this.vanilla ? CELL : super.v1();
    }

    /**
     * A small, smooth push that varies over the puff's life, each puff in its own rhythm.
     */
    private void wobble() {
        this.xd += Mth.sin(this.age * this.wobbleRateX + this.wobblePhaseX) * WOBBLE;
        this.yd += Mth.sin(this.age * this.wobbleRateY + this.wobblePhaseY) * WOBBLE * 0.5D;
        this.zd += Mth.sin(this.age * this.wobbleRateZ + this.wobblePhaseZ) * WOBBLE;
    }

}
