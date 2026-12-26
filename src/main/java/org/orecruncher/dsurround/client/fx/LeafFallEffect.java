// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinFallingParticlesLeavesBlock.java @ 1dcc8b13d5
// 26.x not taken: 97f23cc04f its hook on the game's falling leaves and its fail-safe: 1.12.2's leaves drop none, so a block effect drops ours, under the area block effects handler's guard
// 26.x package: not followed (a block effect of this line's, beside the others; 26.x changes the game's own falling leaves, which 1.12.2 hasn't)

package org.orecruncher.dsurround.client.fx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.seasons.LeafFall;
import org.orecruncher.dsurround.effects.seasons.SeasonalTints;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import javax.annotation.Nonnull;
import java.util.Random;

/**
 * Leaves falling from a leaf block now and then, as newer Minecraft's leaves drop them (1.12.2's don't): a sampled
 * block (the game's random display tick spreads) drops one with the chance newer Minecraft gives, more as the trees
 * thin in autumn and fewer from bare ones (see {@link LeafFall}), and far more in a strong wind with Wind Blows
 * Particles on. Under its block, where nothing solid is below.
 */
@SideOnly(Side.CLIENT)
public class LeafFallEffect extends BlockEffect {

    /**
     * The chance a sampled leaf block drops a leaf at the base rate, newer Minecraft's
     */
    static final float BASE_CHANCE = 0.01F;

    public LeafFallEffect(final int chance) {
        super(chance);
    }

    @Override
    @Nonnull
    public BlockEffectType getEffectType() {
        return BlockEffectType.LEAFFALL;
    }

    @Override
    public boolean canTrigger(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
            @Nonnull final BlockPos pos, @Nonnull final Random random) {
        // The registry leaves the effect out when the option is off as it loads; asked again for a change in memory (the
        // bench's settings), which reloads nothing
        if (!ModOptions.seasonOptions.seasonalFallingLeaves)
            return false;
        // Rolled first: most samples are turned down past the most the season and wind could give today, before either
        // is worked out for the block (they were 0.05 ms a tick in a forest, the samplers' whole time 0.075). Outside
        // the fall that is a fifth of the cap or less, which most rolls under the cap were still asked past
        final float roll = random.nextFloat();
        float most = SeasonalTints.leafFallMost();
        if (ModOptions.particleTweaks.windBlowsParticles)
            most *= LeafFall.windMost();
        if (roll >= LeafFall.chance(BASE_CHANCE, most))
            return false;
        float factor = SeasonalTints.leafFall(state, provider, pos);
        if (ModOptions.particleTweaks.windBlowsParticles)
            factor *= LeafFall.wind(SceneWind.strength(pos.getX() + 0.5D, pos.getZ() + 0.5D));
        if (roll >= LeafFall.chance(BASE_CHANCE, factor))
            return false;
        final BlockPos below = pos.down();
        return !provider.getBlockState(below).isSideSolid(provider, below, EnumFacing.UP) && conditionsMet();
    }

    @Override
    public void doEffect(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
            @Nonnull final BlockPos pos, @Nonnull final Random random) {
        final World world = provider.getWorld();
        if (world != null)
            ParticleCollections.addFallingLeaf(world, state, pos, pos.getX() + random.nextDouble(), pos.getY() - 0.05D,
                    pos.getZ() + random.nextDouble());
    }
}
