// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/LevelColumns.java @ 46d109768d

// 26.x not taken: 8d3af9cfde 1.12.2's precipitation height stops at any block whose material blocks movement, so rain doesn't fall through machines as it did in 26.x
// 26.x not taken: ab54749d00 runoff under cover isn't here (Landings)

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.weather.compat.RandomThings;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The columns of the player's world, for the drop field: where precipitation stops and what falls, as the season
 * info says (so a seasons mod's snow is the drops' snow), and the light, from the client's chunk cache. Client thread
 * only.
 * <p>
 * Dust isn't the drops' here: a dusty column counts as having nothing, and the dust is still drawn as sheets by the
 * storm renderer.
 */
@SideOnly(Side.CLIENT)
public final class WorldColumns implements IColumnSource {

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private World world;
    private ISeasonInfo season;

    /**
     * The world the columns are in; null when there is none
     */
    public void setWorld(@Nullable final World world) {
        this.world = world;
        this.season = world == null ? null : CapabilitySeasonInfo.getCapability(world);
    }

    @Override
    public int groundHeight(final int x, final int z) {
        return this.season.getPrecipitationHeight(this.pos.setPos(x, 0, z)).getY();
    }

    /**
     * Rain or snow, as the season says. Never dust: 1.12.2's dust storms are still drawn as sheets
     * (StormRenderer's dustOnly), so the field's dust, 26.x's, is kept for when they come over but never falls.
     */
    @Override
    @Nonnull
    public PrecipitationKind precipitation(final int x, final int y, final int z) {
        // Random Things' rain shield keeps the rain off around it
        if (RandomThings.isRainShielded(this.world, this.pos.setPos(x, 0, z)))
            return PrecipitationKind.NONE;
        final BiomeInfo biome = BiomeUtil.getBiomeData(BiomeUtil.biomeAt(ClientChunkCache.instance(), this.pos));
        final PrecipitationType type = this.season.getPrecipitationType(this.pos.setPos(x, y, z), biome);
        if (type == PrecipitationType.RAIN)
            return PrecipitationKind.RAIN;
        if (type == PrecipitationType.SNOW)
            return PrecipitationKind.SNOW;
        return PrecipitationKind.NONE;
    }

    @Override
    public boolean isOpen(int x, int y, int z) {
        final IBlockAccessEx blocks = ClientChunkCache.instance();
        this.pos.setPos(x, y, z);
        final IBlockState state = blocks.getBlockState(this.pos);
        return !state.getMaterial().isLiquid() && state.getCollisionBoundingBox(blocks, this.pos) == null;
    }

    @Override
    public int light(int x, int y, int z) {
        return ClientChunkCache.instance().getCombinedLight(this.pos.setPos(x, y, z), 0);
    }
}
