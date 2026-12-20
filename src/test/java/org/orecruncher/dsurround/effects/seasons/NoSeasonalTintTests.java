// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.tags.TagRegistry;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The no_seasonal_tint biome tag (26.3's): a biome in it has no seasons whatever its temperature
 */
class NoSeasonalTintTests {

    static {
        GameStandIn.setUp();
    }

    // A world that is this biome everywhere
    private static IBlockAccess all(Biome biome) {
        return (IBlockAccess) Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[]{IBlockAccess.class},
                (proxy, method, args) -> {
                    if ("getBiome".equals(method.getName()))
                        return biome;
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static TagRegistry tagsWith(String json) {
        final ModConfiguration config = new com.google.gson.Gson().fromJson(json, ModConfiguration.class);
        final TagRegistry tags = new TagRegistry(problems -> ShippedConfigs.all(), null);
        GameStandIn.call(tags, "preInit");
        GameStandIn.call(tags, "init", config);
        GameStandIn.call(tags, "postInit");
        return tags;
    }

    private static float weight(Biome biome) {
        return SeasonalTints.biomeWeight(all(biome), BlockPos.ORIGIN);
    }

    @Test
    void aTaggedTemperateBiomeHasNoSeasons() {
        final TagRegistry before = RegistryManager.TAGS;
        try {
            RegistryManager.TAGS = tagsWith("{}");
            SeasonalTints.reset(null);
            assertEquals(1F, weight(Biomes.FOREST));

            RegistryManager.TAGS = tagsWith("{\"biomeTags\": {\"no_seasonal_tint\": [\"minecraft:forest\"]}}");
            SeasonalTints.reset(null);
            assertEquals(0F, weight(Biomes.FOREST));
            // Not in the tag: as before
            assertEquals(1F, weight(Biomes.BIRCH_FOREST));
        } finally {
            RegistryManager.TAGS = before;
            SeasonalTints.reset(null);
        }
    }
}
