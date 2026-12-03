// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FlameSpark.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;

/**
 * A spark thrown up from a fire. Shot up fast, it slows and arcs over as its weight tells, carries on the wind out in
 * the open, and twinkles as it cools from white-yellow to a dull red and goes out, adding its light as the flames do,
 * and lit by itself.
 * <p>
 * The 26.x line draws it as a short streak along the way it is going; 1.12.2 has no streak drawer, so it is a small
 * glowing puff, drawn with the flames ({@link MistPuffs}' additive group).
 */
public class FlameSpark extends SoftPuffParticle {

    // Its colour as it cools: white-yellow, then orange, then a dull red
    private static final float[] HOT = {1F, 0.9F, 0.55F};
    private static final float[] WARM = {1F, 0.5F, 0.1F};
    private static final float[] COOL = {0.6F, 0.12F, 0.03F};
    private static final float WARM_AT = 0.35F;
    // Its weight, as a particle's gravity: enough to arc it over in its short life
    private static final float WEIGHT = 0.35F;
    private static final float DRAG = 0.97F;
    // Its size: a little more than the 26.x streak's width, as it has no length
    private static final float SIZE = 0.05F;
    // How much it twinkles in brightness, and how fast
    private static final float TWINKLE = 0.35F;
    private static final float TWINKLE_RATE = 2.1F;
    // Fades out over the last share of its life
    private static final float FADE_OUT = 0.4F;
    private static final int FULL_BRIGHT = 0xF000F0;

    private final float twinklePhase;
    private final float windExposure;

    /**
     * A spark, added to those drawn
     *
     * @param xd how fast it is thrown, in blocks a tick
     */
    public static void create(World level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
        MistPuffs.add(new FlameSpark(level, x, y, z, xd, yd, zd, random), FlameTongue.TEXTURE, true);
    }

    protected FlameSpark(World level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
        super(level, x, y, z, FlameTongue.SPRITES, random, 0.01F, FADE_OUT, 0F);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 15 + random.nextInt(16);
        this.friction = DRAG;
        this.gravity = WEIGHT;
        this.twinklePhase = random.nextFloat() * Mth.TWO_PI;
        this.windExposure = Shelter.exposure(level, new BlockPos(x, y, z));
        this.startSize = SIZE;
        this.peakAlpha = 1F;
    }

    @Override
    protected int lightAt() {
        return FULL_BRIGHT;
    }

    @Override
    public void tick() {
        // Carried downwind, as far as it is out in the open
        this.xd += SceneWind.push(SceneWind.x(this.x, this.z), this.windExposure, this.friction);
        this.zd += SceneWind.push(SceneWind.z(this.x, this.z), this.windExposure, this.friction);
        super.tick();
    }

    @Override
    public void render(BufferBuilder buffer, float partialTick, double camX, double camY, double camZ,
                       float leftX, float leftY, float leftZ, float upX, float upY, float upZ) {
        float life = this.lifeFraction(partialTick);
        float twinkle = 1F - TWINKLE * (0.5F + 0.5F * Mth.sin((this.age + partialTick) * TWINKLE_RATE + this.twinklePhase));
        float[] color = colorAt(life);
        // Its twinkle as its brightness: added light, so dimmer is darker
        this.rCol = color[0] * twinkle;
        this.gCol = color[1] * twinkle;
        this.bCol = color[2] * twinkle;
        super.render(buffer, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ);
    }

    // Reused for the colour as it is drawn: particles are drawn on the render thread only
    private static final float[] COLOR = new float[3];

    /**
     * Its colour at a point in its life, 0 to 1: from white-yellow through orange to a dull red. The array is reused.
     */
    static float[] colorAt(float life) {
        float[] from, to;
        float t;
        if (life < WARM_AT) {
            from = HOT;
            to = WARM;
            t = life / WARM_AT;
        } else {
            from = WARM;
            to = COOL;
            t = (life - WARM_AT) / (1F - WARM_AT);
        }
        t = Mth.clamp(t, 0F, 1F);
        for (int i = 0; i < 3; i++)
            COLOR[i] = Mth.lerp(t, from[i], to[i]);
        return COLOR;
    }
}
