// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/LavaDroplet.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;

/**
 * A drop of molten rock thrown up by a lava jet. It glows, arcs up and falls back, cooling from yellow-orange to a dull
 * red as it goes. Falling back into lava, it is gone; landing on something solid, it gives a wisp of smoke and goes
 * out.
 * <p>
 * The 26.x line draws it as a short, thick streak, as a spark is; 1.12.2 has no streak drawer, so it is a small glowing
 * puff drawn with the flames ({@link MistPuffs}' additive group), and it finds what it lands on itself, as the puffs
 * fly through blocks.
 */
public class LavaDroplet extends SoftPuffParticle {

    // Its colour as it cools: yellow-orange, then orange, then a dull red
    private static final float[] HOT = {1F, 0.75F, 0.3F};
    private static final float[] WARM = {1F, 0.38F, 0.05F};
    private static final float[] COOL = {0.55F, 0.09F, 0.02F};
    private static final float WARM_AT = 0.4F;
    // Heavier than a spark: it falls back rather than drifting
    private static final float WEIGHT = 0.9F;
    private static final float DRAG = 0.98F;
    // Its size: a little more than the 26.x streak's width, as it has no length
    private static final float SIZE = 0.09F;
    // Goes out over the last share of its life, if it hasn't landed by then
    private static final float FADE_OUT = 0.25F;
    // Ticks before it can fall back into the lava it was thrown from
    private static final int CLEAR_TICKS = 3;
    private static final int FULL_BRIGHT = 0xF000F0;

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    /**
     * A droplet, added to those drawn
     *
     * @param xd how fast it is thrown, in blocks a tick
     */
    public static void create(World level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
        MistPuffs.add(new LavaDroplet(level, x, y, z, xd, yd, zd, random), FlameTongue.TEXTURE, true);
    }

    protected LavaDroplet(World level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
        super(level, x, y, z, FlameTongue.SPRITES, random, 0.01F, FADE_OUT, 0F);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 30 + random.nextInt(15);
        this.friction = DRAG;
        this.gravity = WEIGHT;
        this.startSize = SIZE;
        this.peakAlpha = 1F;
    }

    @Override
    protected int lightAt() {
        return FULL_BRIGHT;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive() || this.age <= CLEAR_TICKS || this.yd >= 0D)
            return;

        IBlockState state = this.level.getBlockState(this.pos.setPos(this.x, this.y, this.z));
        if (state.getMaterial() == Material.LAVA) {
            // Back into the lava
            this.remove();
        } else if (state.getMaterial().blocksMovement()) {
            // Landed on something solid: a wisp of smoke as it goes out
            this.level.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.x, this.pos.getY() + 1.05D, this.z, 0D, 0.02D, 0D);
            this.remove();
        }
    }

    @Override
    public void render(BufferBuilder buffer, float partialTick, double camX, double camY, double camZ,
                       float leftX, float leftY, float leftZ, float upX, float upY, float upZ) {
        float[] color = colorAt(this.lifeFraction(partialTick));
        this.rCol = color[0];
        this.gCol = color[1];
        this.bCol = color[2];
        super.render(buffer, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ);
    }

    // Reused for the colour as it is drawn: particles are drawn on the render thread only
    private static final float[] COLOR = new float[3];

    /**
     * Its colour at a point in its life, 0 to 1: from yellow-orange through orange to a dull red. The array is reused.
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
