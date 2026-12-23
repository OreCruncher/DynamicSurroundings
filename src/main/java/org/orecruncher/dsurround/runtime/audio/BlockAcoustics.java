// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.runtime.audio;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.BlockTags;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBanner;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockCauldron;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockGlazedTerracotta;
import net.minecraft.block.BlockHardenedClay;
import net.minecraft.block.BlockIce;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockPackedIce;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockStainedHardenedClay;
import net.minecraft.block.BlockStone;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;

/**
 * How much sound a block state reflects (reverb) and how much it muffles sound passing through it (occlusion), from
 * the 26.x line's BlockInfoBuilder: a {@code reflectance/*} or {@code occlusion/*} tag first, otherwise an estimate by
 * what kind of block it is, then by its name. 26.x asks the game's own block tags (flowers, fences, logs...), which
 * 1.12.2 hasn't got: here the block's class or material says the same.
 * <p>
 * Read by the enhanced sounds' worker threads, so not kept in the block state data (client thread only): each state
 * is worked out as a trace first meets it and kept until the configs reload. The tags and the block's class are all
 * it reads.
 */
public final class BlockAcoustics {

    private static final class Reflectance {
        static final float NONE = 0;
        static final float VERY_LOW = 0.15F;
        static final float LOW = 0.35F;
        static final float MEDIUM = 0.5F;
        static final float HIGH = 0.65F;
        static final float VERY_HIGH = 0.8F;
        static final float MAX = 1.0F;
        static final float DEFAULT = LOW;
    }

    private static final class Occlusion {
        static final float NONE = 0;
        static final float VERY_LOW = 0.15F;
        static final float LOW = 0.35F;
        static final float MEDIUM = 0.5F;
        static final float HIGH = 0.65F;
        static final float VERY_HIGH = 0.8F;
        static final float MAX = 1.0F;
        static final float DEFAULT = MEDIUM;
        static final float DEFAULT_TRANSLUCENT = VERY_LOW;
    }

    // The kinds 26.x's estimates go by, in the order it checks them
    private enum Kind {
        FLOWER, FENCE, FENCE_GATE, BED, TRAPDOOR, BANNER, LEAVES, WOOL, CARPET, BUTTON, DOOR, LOG, TERRACOTTA, ICE,
        SIGN, CROP, CAULDRON, SAPLING, STONE, SWORD_EFFICIENT, OTHER
    }

    // Reflectivity then occlusion, per state
    @Lifetime(value = Lifetime.Scope.GAME, note = "one a block state the world hands out (registered ones: never an extended state); kept across worlds, emptied only on a reload (WorldChangeTracker.onReload)")
    private static final Map<IBlockState, float[]> VALUES = new ConcurrentHashMap<>();

    private BlockAcoustics() {
    }

    public static float reflectivity(@Nonnull final IBlockState state) {
        return values(state)[0];
    }

    public static float occlusion(@Nonnull final IBlockState state) {
        return values(state)[1];
    }

    /**
     * Forgets what was worked out, as the tags may have changed (the configs reloading)
     */
    public static void clear() {
        VALUES.clear();
    }

    @Nonnull
    private static float[] values(@Nonnull final IBlockState state) {
        float[] v = VALUES.get(state);
        if (v == null) {
            final Kind kind = kindOf(state);
            v = new float[] { reflectivityOf(state, kind), occlusionOf(state, kind) };
            VALUES.put(state, v);
        }
        return v;
    }

    private static boolean is(@Nonnull final String tag, @Nonnull final IBlockState state) {
        return RegistryManager.TAGS.is(tag, state);
    }

    private static float reflectivityOf(@Nonnull final IBlockState state, @Nonnull final Kind kind) {
        if (is(BlockTags.REFLECTANCE_NONE, state))
            return Reflectance.NONE;
        if (is(BlockTags.REFLECTANCE_VERY_LOW, state))
            return Reflectance.VERY_LOW;
        if (is(BlockTags.REFLECTANCE_LOW, state))
            return Reflectance.LOW;
        if (is(BlockTags.REFLECTANCE_MEDIUM, state))
            return Reflectance.MEDIUM;
        if (is(BlockTags.REFLECTANCE_HIGH, state))
            return Reflectance.HIGH;
        if (is(BlockTags.REFLECTANCE_VERY_HIGH, state))
            return Reflectance.VERY_HIGH;
        if (is(BlockTags.REFLECTANCE_MAX, state))
            return Reflectance.MAX;

        switch (kind) {
            case FLOWER:
            case FENCE:
            case FENCE_GATE:
            case BED:
            case BUTTON:
            case SIGN:
            case CROP:
            case SAPLING:
            case SWORD_EFFICIENT:
                return Reflectance.NONE;
            case TRAPDOOR:
            case BANNER:
            case LEAVES:
            case WOOL:
            case CARPET:
            case LOG:
                return Reflectance.VERY_LOW;
            case DOOR:
            case ICE:
                return Reflectance.LOW;
            case TERRACOTTA:
            case CAULDRON:
                return Reflectance.MEDIUM;
            case STONE:
                // Assume stone equivalent
                return Reflectance.MAX;
            default:
                break;
        }

        final String path = path(state);
        if (path != null) {
            if (path.contains("panes") || path.contains("wall"))
                return Reflectance.LOW;
            if (path.contains("glass") || path.contains("dripstone"))
                return Reflectance.MEDIUM;
            if (path.contains("cobble") || path.contains("deepslate"))
                return Reflectance.HIGH;
            if (path.contains("stone") || path.contains("infested"))
                return Reflectance.MAX;
        }
        return Reflectance.DEFAULT;
    }

    private static float occlusionOf(@Nonnull final IBlockState state, @Nonnull final Kind kind) {
        if (is(BlockTags.OCCLUSION_NONE, state))
            return Occlusion.NONE;
        if (is(BlockTags.OCCLUSION_VERY_LOW, state))
            return Occlusion.VERY_LOW;
        if (is(BlockTags.OCCLUSION_LOW, state))
            return Occlusion.LOW;
        if (is(BlockTags.OCCLUSION_MEDIUM, state))
            return Occlusion.MEDIUM;
        if (is(BlockTags.OCCLUSION_HIGH, state))
            return Occlusion.HIGH;
        if (is(BlockTags.OCCLUSION_VERY_HIGH, state))
            return Occlusion.VERY_HIGH;
        if (is(BlockTags.OCCLUSION_MAX, state))
            return Occlusion.MAX;

        switch (kind) {
            case FLOWER:
            case BUTTON:
            case SIGN:
            case CROP:
            case SAPLING:
            case SWORD_EFFICIENT:
                return Occlusion.NONE;
            case FENCE:
            case FENCE_GATE:
            case TRAPDOOR:
            case BANNER:
                return Occlusion.VERY_LOW;
            case LEAVES:
            case DOOR:
            case ICE:
                return Occlusion.LOW;
            case BED:
            case LOG:
            case TERRACOTTA:
            case CAULDRON:
                return Occlusion.MEDIUM;
            case CARPET:
            case STONE:
                // Stone: assume stone equivalent
                return Occlusion.HIGH;
            case WOOL:
                return Occlusion.MAX;
            default:
                break;
        }

        final String path = path(state);
        if (path != null) {
            if (path.contains("chest") || path.contains("glass"))
                return Occlusion.LOW;
            if (path.contains("stone"))
                return Occlusion.HIGH;
        }
        return state.isOpaqueCube() ? Occlusion.DEFAULT : Occlusion.DEFAULT_TRANSLUCENT;
    }

    /**
     * What kind of block it is, as 26.x's block tags would say: by class, or by material where 1.12.2's blocks share
     * one class (wool)
     */
    @Nonnull
    private static Kind kindOf(@Nonnull final IBlockState state) {
        final Block block = state.getBlock();
        final Material material = state.getMaterial();
        if (block instanceof BlockFlower)
            return Kind.FLOWER;
        if (block instanceof BlockFence)
            return Kind.FENCE;
        if (block instanceof BlockFenceGate)
            return Kind.FENCE_GATE;
        if (block instanceof BlockBed)
            return Kind.BED;
        if (block instanceof BlockTrapDoor)
            return Kind.TRAPDOOR;
        if (block instanceof BlockBanner)
            return Kind.BANNER;
        if (block instanceof BlockLeaves)
            return Kind.LEAVES;
        if (block instanceof BlockCarpet)
            return Kind.CARPET;
        if (material == Material.CLOTH)
            return Kind.WOOL;
        if (block instanceof BlockButton)
            return Kind.BUTTON;
        if (block instanceof BlockDoor)
            return Kind.DOOR;
        if (block instanceof BlockLog)
            return Kind.LOG;
        if (block instanceof BlockHardenedClay || block instanceof BlockStainedHardenedClay
                || block instanceof BlockGlazedTerracotta)
            return Kind.TERRACOTTA;
        if (block instanceof BlockIce || block instanceof BlockPackedIce)
            return Kind.ICE;
        if (block instanceof BlockSign)
            return Kind.SIGN;
        if (block instanceof BlockCrops)
            return Kind.CROP;
        if (block instanceof BlockCauldron)
            return Kind.CAULDRON;
        if (block instanceof BlockSapling)
            return Kind.SAPLING;
        if (block instanceof BlockStone)
            return Kind.STONE;
        // 26.x's sword efficient: plants, vines, leaves (above), melons and pumpkins
        if (material == Material.PLANTS || material == Material.VINE || material == Material.GOURD)
            return Kind.SWORD_EFFICIENT;
        return Kind.OTHER;
    }

    private static String path(@Nonnull final IBlockState state) {
        final ResourceLocation name = state.getBlock().getRegistryName();
        return name == null ? null : name.getResourcePath();
    }
}
