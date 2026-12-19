// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/BurningEffect.java @ 4924dfd187

package org.orecruncher.dsurround.effects.entity;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.effects.particles.FlameSpark;
import org.orecruncher.dsurround.effects.particles.FlameTongue;
import org.orecruncher.dsurround.effects.particles.SmokePuff;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;
import java.util.Collections;

/**
 * A burning entity's fire, drawn as a flame jet's is (tongues of flame, sparks and smoke) in place of vanilla's two
 * flat sheets, with one flickering light for the whole fire ({@link BurningLight}). Vanilla's are left off for the
 * entity while this draws (see {@link BurningEntities}) and kept wherever it doesn't: past the entity effect range,
 * with Particles on Minimal, with a shader pack, and for the player's own body in first person, where vanilla's
 * overlay on the screen stays.
 * <p>
 * The fire fits the entity: more tongues for a bigger body, and bigger ones for a broader one. Tongues start along the
 * path the entity moved this tick and move with it, so a running mob's fire keeps up instead of strewing gaps behind
 * it. Fewer far off, and burning entities share a budget, so a crowd thins out evenly.
 * <p>
 * 1.12.2's entity effects are made for every living entity (the option is looked at each tick), and keep going while
 * it dies ({@link #receiveDyingTicks()}), as the 26.x line's {@code tickDying}.
 */
public class BurningEffect extends EntityEffect {

    private static final IRandomizer RANDOM = Randomizer.current();

    // Tongues a tick per square block of the entity's side (width times height): about 3 for a zombie
    static final float TONGUES_PER_AREA = 2.5F;
    static final float MIN_TONGUES = 0.5F;
    static final float MAX_TONGUES = 8F;
    // Tongue size for an entity of this width: a zombie's (0.6) gets ZOMBIE_SCALE times a flame jet's
    private static final float NORMAL_WIDTH = 0.6F;
    static final float ZOMBIE_SCALE = 1.35F;
    static final float MIN_SCALE = 0.8F;
    static final float MAX_SCALE = 2.4F;
    // Full fire within this distance of the camera, thinning to FAR_SHARE at the edge of the effect range
    static final float NEAR = 8F;
    static final float FAR_SHARE = 0.4F;
    // Tongues a tick for all burning entities together: they live 10 to 18 ticks, so about 1,700 alive at most
    private static final float BUDGET_PER_TICK = 120F;
    private static final FlameBudget BUDGET = new FlameBudget(BUDGET_PER_TICK);
    // Tongues start in the lower part of the body; rising, they cover the rest
    private static final float SPAWN_HEIGHT = 0.8F;
    // How far a tongue strays from the middle, as a share of the width (a Gaussian's spread), and at most
    private static final float SPREAD = 0.25F;
    private static final float MAX_SPREAD = 0.5F;
    // How much of the entity's movement a tongue takes with it
    private static final double FOLLOW = 0.9D;
    // The chance a tick of a puff of smoke from above, and of a spark, for a fully drawn fire
    private static final float SMOKE_CHANCE = 0.12F;
    private static final float SPARK_CHANCE = 0.06F;
    // How far up through lava to look for its surface, in blocks
    private static final int MAX_LAVA_DEPTH = 4;

    // Every living entity has one; the option is looked at each tick
    public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (e, eei) -> e instanceof EntityLivingBase;

    public static final IEntityEffectFactory FACTORY = entity -> Collections.singletonList(new BurningEffect());

    @Override
    @Nonnull
    public String name() {
        return "Burning";
    }

    @Override
    public void update(@Nonnull final Entity entity) {
        this.update(entity, 0F);
    }

    @Override
    public boolean receiveDyingTicks() {
        return true;
    }

    @Override
    public void updateDying(@Nonnull final EntityLivingBase entity) {
        // A dying body keeps burning as it tips over; otherwise vanilla's fire would be back for its last second
        this.update(entity, tipped(entity.deathTime));
    }

    /**
     * @param tipped how far over the body has tipped, 0 standing to 1 lying down
     */
    private void update(final Entity entity, final float tipped) {
        final World level = entity.getEntityWorld();
        if (!level.isRemote || !drawsFor(entity))
            return;
        this.emit(level, entity, tipped);
        // After the flames are made: should they fail, vanilla's fire isn't left off with nothing in its place
        BurningEntities.mark(entity.getEntityId(), EnvironState.getTickCounter());
    }

    /**
     * Whether this draws the entity's fire now, rather than vanilla
     */
    private static boolean drawsFor(final Entity entity) {
        if (!ModOptions.entityEffects.enableBurningEffect || !entity.canRenderOnFire())
            return false;
        // Without the hook vanilla's fire can't be left off, and both together would be too much
        if (!BurningEntities.isHooked())
            return false;
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.particleSetting >= 2 || ShaderPacks.inUse())
            return false;
        return !(mc.gameSettings.thirdPersonView == 0 && mc.getRenderViewEntity() == entity);
    }

    private void emit(final World level, final Entity entity, final float tipped) {
        final float width = entity.width;
        // Lying down, the body is about as tall as it is wide
        final float height = Mth.lerp(tipped, entity.height, width);

        // In lava, flames only from what is above the surface
        final double submerged = entity.isInLava() ? lavaDepth(level, entity) : 0D;
        if (submerged >= height)
            return;

        final Minecraft mc = Minecraft.getMinecraft();
        final float share = mc.gameSettings.particleSetting == 0 ? 1F : 0.5F;
        final Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        final double distanceSq = camera.getDistanceSq(entity.posX, entity.posY + height * 0.5D, entity.posZ);
        final float near = distanceShare(distanceSq, ModOptions.entityEffects.entityEffectRange);

        final float wanted = tonguesFor(width, height) * share * near;
        final float allowed = BUDGET.share(EnvironState.getTickCounter(), wanted);
        final int tongues = roundRandomly(allowed, RANDOM.nextFloat());
        // How fully it is drawn, for the smoke and sparks
        final float fullness = share * near * (wanted > 0F ? allowed / wanted : 1F);

        // Where it was last tick, and how far it moved since
        final double dx = entity.posX - entity.prevPosX;
        final double dy = entity.posY - entity.prevPosY;
        final double dz = entity.posZ - entity.prevPosZ;
        final float scale = scaleFor(width);
        final double spread = width * SPREAD;
        final double maxSpread = width * MAX_SPREAD;

        for (int i = 0; i < tongues; i++) {
            double along = RANDOM.nextDouble();
            double x = entity.prevPosX + dx * along + Mth.clamp(RANDOM.nextGaussian() * spread, -maxSpread, maxSpread);
            double z = entity.prevPosZ + dz * along + Mth.clamp(RANDOM.nextGaussian() * spread, -maxSpread, maxSpread);
            double low = entity.prevPosY + dy * along + submerged;
            double y = low + RANDOM.nextDouble() * Math.max(0D, height * SPAWN_HEIGHT - submerged);
            double rise = (0.03D + RANDOM.nextDouble() * 0.03D) * scale;
            FlameTongue.create(level, x, y, z,
                    dx * FOLLOW + (RANDOM.nextDouble() - 0.5D) * 0.01D,
                    dy * FOLLOW + rise,
                    dz * FOLLOW + (RANDOM.nextDouble() - 0.5D) * 0.01D,
                    scale, false, RANDOM);
        }

        if (RANDOM.nextFloat() < SMOKE_CHANCE * fullness) {
            double x = entity.posX + RANDOM.nextGaussian() * spread;
            double z = entity.posZ + RANDOM.nextGaussian() * spread;
            SmokePuff.create(level, x, entity.posY + height + 0.2D, z, 0.03D + Math.max(0D, dy), scale, RANDOM);
        }

        if (RANDOM.nextFloat() < SPARK_CHANCE * fullness) {
            double x = entity.posX + RANDOM.nextGaussian() * spread;
            double z = entity.posZ + RANDOM.nextGaussian() * spread;
            double y = entity.posY + submerged + RANDOM.nextDouble() * (height - submerged);
            double scatter = 0.06D;
            FlameSpark.create(level, x, y, z,
                    dx + (RANDOM.nextDouble() - 0.5D) * scatter,
                    0.12D + RANDOM.nextDouble() * 0.1D,
                    dz + (RANDOM.nextDouble() - 0.5D) * scatter, RANDOM);
        }
    }

    /**
     * How deep in lava the entity's feet are: from them up to the lava's surface over them. 1.12.2 has no fluid height
     * on an entity (the 26.x line's {@code getFluidHeight}), so the lava's blocks are read up from the feet.
     */
    private static double lavaDepth(final World level, final Entity entity) {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(MathHelper.floor(entity.posX),
                MathHelper.floor(entity.posY), MathHelper.floor(entity.posZ));
        double surface = entity.posY;
        for (int i = 0; i < MAX_LAVA_DEPTH; i++) {
            final IBlockState state = level.getBlockState(pos);
            if (state.getMaterial() != Material.LAVA)
                break;
            surface = pos.getY() + BlockLiquid.getBlockLiquidHeight(state, level, pos);
            pos.setY(pos.getY() + 1);
        }
        return Math.max(0D, surface - entity.posY);
    }

    /**
     * Tongues a tick, before thinning, for an entity of this size
     */
    static float tonguesFor(float width, float height) {
        return Mth.clamp(TONGUES_PER_AREA * width * height, MIN_TONGUES, MAX_TONGUES);
    }

    /**
     * Tongue size for an entity of this width, {@link #ZOMBIE_SCALE} for a zombie
     */
    static float scaleFor(float width) {
        return Mth.clamp(ZOMBIE_SCALE * Mth.sqrt(width / NORMAL_WIDTH), MIN_SCALE, MAX_SCALE);
    }

    /**
     * How far over a dying body has tipped, 0 to 1, as vanilla's renderer turns it ({@code RenderLivingBase}
     * applyRotations): fast at first, flat after about 13 ticks
     */
    static float tipped(int deathTime) {
        return Math.min(1F, Mth.sqrt(Math.max(0F, (deathTime - 1) / 20F * 1.6F)));
    }

    /**
     * The share of its fire drawn at this squared distance from the camera: all of it within {@link #NEAR}, down to
     * {@link #FAR_SHARE} at {@code range}
     */
    static float distanceShare(double distanceSq, int range) {
        double distance = Math.sqrt(distanceSq);
        if (distance <= NEAR || range <= NEAR)
            return 1F;
        float t = (float) Math.min(1D, (distance - NEAR) / (range - NEAR));
        return Mth.lerp(t, 1F, FAR_SHARE);
    }

    /**
     * {@code count} as a whole number, rounded up with a chance equal to its fraction, so that fractions add up over
     * ticks
     *
     * @param chance a random number from 0 to 1
     */
    static int roundRandomly(float count, float chance) {
        int whole = (int) count;
        return whole + (chance < count - whole ? 1 : 0);
    }
}
