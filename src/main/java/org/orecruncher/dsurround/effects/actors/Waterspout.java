// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/Waterspout.java @ d3c3c351

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.config.ActorKind;
import org.orecruncher.dsurround.effects.particles.VortexDebris;
import org.orecruncher.dsurround.effects.particles.WaterspoutMist;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundFactory;
import org.orecruncher.dsurround.registry.tags.BlockTags;

import javax.annotation.Nullable;

/**
 * A waterspout: a thin funnel of cloud from the water up to the clouds, leaning far behind its foot and swaying (see
 * {@link VortexPath#WATERSPOUT}), with a ring of spray thrown out where it meets the water ({@link WaterspoutMist}),
 * splashes, lily pads torn up ({@link VortexDebris}; the 26.x line's seagrass and kelp, which 1.12.2 hasn't), and a rush
 * of water following it. It starts over open water; coming ashore, or onto ice, breaks it up.
 * <p>
 * Open water is still water, a source block (the 26.x line's water ripples fluid tag): 1.12.2 has no fluid tags.
 */
public final class Waterspout extends VortexActor {

    // Broken up by land or ice in two seconds; a rush of water every 1.2 to 1.8 seconds, so each starts before the last
    // ends: its sound (waterfall.1) is 2.2 seconds long, longer at a lower pitch, and with gaps it turned on and off
    private static final Traits TRAITS = new Traits(1F / 40F, 24, 12, 1D);
    // Puffs a tick at full strength, in the funnel and in the spray, splashes, and the chance a tick of tearing
    // something up
    private static final float FUNNEL_PUFFS = 10F;
    private static final float SPRAY_PUFFS = 3F;
    private static final float SPLASHES = 2F;
    private static final float DEBRIS_CHANCE = 0.3F;
    // How far from its axis it tears things up, in blocks, and how deep it reaches
    private static final float PICK_UP_REACH = 2F;
    private static final int PICK_UP_DEPTH = 5;
    // How far around it the water has to be open for one to start, in blocks
    private static final int OPEN_WATER = 12;
    // How tall it can be, in blocks, whatever the clouds' height
    static final float MIN_HEIGHT = 40F;
    static final float MAX_HEIGHT = 160F;

    /**
     * @param age   how far into its life it is already, in ticks, for one a player comes upon part way through
     * @param sound its rush of water, if the factory is there
     */
    public Waterspout(VortexPath path, int age, @Nullable SoundFactory sound) {
        super(TRAITS, path, age, sound);
    }

    /**
     * How tall one is with its foot on water at a height, reaching up to the clouds
     */
    public static float height(double footY, int cloudHeight) {
        return Mth.clamp((float) (cloudHeight - footY), MIN_HEIGHT, MAX_HEIGHT);
    }

    /**
     * Whether one can start here: on open water, with open water all around
     */
    public static boolean canStart(World level, double x, double z) {
        var probe = new BlockPos.MutableBlockPos();
        int surface = surface(level, probe, Mth.floor(x), Mth.floor(z));
        if (surface == Integer.MIN_VALUE || !isOpenWater(level.getBlockState(probe.setPos(Mth.floor(x), surface, Mth.floor(z)))))
            return false;
        return allAround(x, z, OPEN_WATER, (cx, cz) -> surface(level, probe, cx, cz) == surface && isOpenWater(level.getBlockState(probe.setPos(cx, surface, cz))));
    }

    // The top block of a column, or MIN_VALUE if its chunk isn't loaded
    private static int surface(World level, BlockPos.MutableBlockPos probe, int x, int z) {
        if (!level.isBlockLoaded(probe.setPos(x, 0, z)))
            return Integer.MIN_VALUE;
        return level.getPrecipitationHeight(probe).getY() - 1;
    }

    private static boolean isOpenWater(IBlockState state) {
        return state.getMaterial() == Material.WATER && state.getBlock() instanceof BlockLiquid && state.getValue(BlockLiquid.LEVEL) == 0;
    }

    @Override
    public ActorKind kind() {
        return ActorKind.WATERSPOUT;
    }

    @Override
    protected double foot(World level, int x, int z) {
        int surface = surface(level, this.probe, x, z);
        if (!isOpenWater(level.getBlockState(this.probe.setPos(x, surface, z))))
            this.breakUp();
        // Just under the top of the water block, where the surface is drawn
        return surface + 0.9D;
    }

    @Override
    protected void show(World level, RandomSource random, double footY, float strength, float particles) {
        for (int i = count(FUNNEL_PUFFS * strength * particles, random.nextFloat()); i > 0; i--)
            WaterspoutMist.create(level, this.path, this.age, footY, strength, false, random.nextFloat(), random);
        for (int i = count(SPRAY_PUFFS * strength * particles, random.nextFloat()); i > 0; i--)
            WaterspoutMist.create(level, this.path, this.age, footY, strength, true, 0F, random);
        for (int i = count(SPLASHES * strength * particles, random.nextFloat()); i > 0; i--) {
            var angle = random.nextFloat() * Mth.TWO_PI;
            var r = this.path.radius(0F) + random.nextFloat() * 2F;
            level.spawnParticle(EnumParticleTypes.WATER_SPLASH, this.x() + Mth.cos(angle) * r, footY + 0.1D, this.z() + Mth.sin(angle) * r, 0D, 0.1D, 0D);
        }
        if (random.nextFloat() < DEBRIS_CHANCE * strength * particles)
            this.tearUp(level, footY, Mth.floor(footY), random.nextFloat(), random.nextFloat(), random);
    }

    /**
     * Tears up a lily pad on the water, or what the tag names under it, near its foot
     */
    private void tearUp(World level, double footY, int surface, float u, float v, RandomSource random) {
        int x = Mth.floor(this.x() + (u * 2F - 1F) * PICK_UP_REACH);
        int z = Mth.floor(this.z() + (v * 2F - 1F) * PICK_UP_REACH);
        // From just over the water (a lily pad floats on it) down into it
        for (int y = surface + 1; y > surface - PICK_UP_DEPTH; y--) {
            var state = level.getBlockState(this.probe.setPos(x, y, z));
            if (RegistryManager.TAGS != null && RegistryManager.TAGS.is(BlockTags.WATERSPOUT_DEBRIS, state)) {
                VortexDebris.create(level, this.path, this.age, footY, state, this.probe.toImmutable(), true, random);
                return;
            }
            if (y <= surface && state.getMaterial() != Material.WATER)
                return;
        }
    }
}
