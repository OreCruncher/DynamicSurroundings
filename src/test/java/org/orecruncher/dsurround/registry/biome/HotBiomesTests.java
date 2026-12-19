// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import net.minecraftforge.common.BiomeDictionary.Type;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The heat haze the shipped biome rules give a mod's hot and dry biomes, which the golden files (vanilla's) don't
 * cover: Biomes O' Plenty's, with their climates and biome dictionary types as BoP 7.0.1 (1.12.2) registers them
 */
class HotBiomesTests {

    private static List<ModConfiguration> configs;

    @BeforeAll
    static void setUp() {
        GameStandIn.setUp();
        // Again: another test class may have defined other def. names since the stand-in first did
        ShippedConfigs.defineScripts();
        configs = ShippedConfigs.ours().load(problem -> {
            throw new AssertionError(problem);
        });
    }

    /**
     * The heat haze a biome comes out with, the shipped rules applied as BiomeRegistry.init does
     */
    private static float heatHaze(ModBiome biome) {
        return biome.resolve(configs).getHeatHaze();
    }

    @Test
    void theWastelandHazesAsADesertDoes() {
        // Typed neither hot nor sandy: its climate is the desert's
        assertEquals(1F, heatHaze(new ModBiome("Wasteland", 2F, 0F, Type.WASTELAND, Type.DEAD, Type.DRY, Type.SPARSE)));
    }

    @Test
    void theOutbacksRedSandHazesAsADesertDoes() {
        assertEquals(1F, heatHaze(new ModBiome("Outback", 2F, 0.05F, Type.SANDY, Type.SAVANNA, Type.HOT, Type.DRY,
                Type.SPARSE)));
    }

    @Test
    void aridLandWithPlantsOnItHazesLess() {
        assertEquals(0.6F, heatHaze(new ModBiome("Xeric Shrubland", 1.75F, 0.1F, Type.SANDY, Type.SAVANNA, Type.LUSH,
                Type.HOT, Type.DRY, Type.SPARSE)));
        assertEquals(0.6F, heatHaze(new ModBiome("Lush Desert", 1.2F, 0.4F, Type.SANDY, Type.HOT, Type.SAVANNA,
                Type.LUSH, Type.DRY, Type.SPARSE)));
    }

    @Test
    void hotDryScrubHazesAsASavannaDoes() {
        assertEquals(0.4F, heatHaze(new ModBiome("Brushland", 1.5F, 0.1F, Type.SAVANNA, Type.HOT, Type.DRY,
                Type.SPARSE)));
    }

    @Test
    void wetColdOrWateryLandDoesnt() {
        assertEquals(0F, heatHaze(new ModBiome("Oasis", 2F, 0.5F, Type.SANDY, Type.LUSH, Type.JUNGLE, Type.HOT,
                Type.WET, Type.SPARSE)));
        assertEquals(0F, heatHaze(new ModBiome("Crag", 0.4F, 0.2F, Type.MOUNTAIN, Type.WASTELAND, Type.HILLS,
                Type.MAGICAL, Type.COLD, Type.DRY)));
        assertEquals(0F, heatHaze(new ModBiome("Volcanic Island", 1.2F, 0.2F, Type.WATER, Type.DEAD, Type.WASTELAND,
                Type.MOUNTAIN, Type.HOT, Type.DRY)));
        assertEquals(0F, heatHaze(new ModBiome("Steppe", 0.75F, 0.1F, Type.PLAINS, Type.SANDY, Type.DRY)));
    }

    @Test
    void theNethersBiomesAreTheDimensions() {
        assertEquals(0F, heatHaze(new ModBiome("Phantasmagoric Inferno", 2F, 0F, Type.NETHER, Type.HOT,
                Type.WASTELAND, Type.DRY, Type.MAGICAL, Type.SPOOKY)));
    }
}
