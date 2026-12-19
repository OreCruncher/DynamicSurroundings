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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sounds the shipped biome rules give mods' biomes, which the golden files (vanilla's) don't cover: Biomes O'
 * Plenty's as BoP 7.0.1 types them, and a frozen deep ocean, which vanilla 1.12.2 hasn't
 */
class ModBiomeSoundsTests {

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

    // Whether the biome plays a sound, by its name in BiomeInfo.toString ("name(conditions)")
    private static boolean plays(String biome, String sound) {
        return biome.contains(" dsurround:" + sound + "(");
    }

    private static String resolve(String name, float temperature, float rainfall, Type... types) {
        return new ModBiome(name, temperature, rainfall, types).resolve(configs).toString();
    }

    @Test
    void aFrozenDeepOceanHasTheArcticWindAndNoWaves() {
        String frozen = resolve("Deep Frozen Ocean", 0F, 0.5F, Type.OCEAN, Type.WATER, Type.COLD, Type.SNOWY);
        assertTrue(plays(frozen, "wind.arctic"), frozen);
        assertFalse(plays(frozen, "ocean"), frozen);
    }

    @Test
    void aBogHasItsOwnLoopOnly() {
        String bog = resolve("Bog", 0.5F, 0.9F, Type.COLD, Type.FOREST, Type.SWAMP, Type.WET);
        assertTrue(plays(bog, "bog"), bog);
        assertFalse(plays(bog, "forest.silent"), bog);
    }

    @Test
    void aSandySavannaHasTheDesertWindAndAfricasCalls() {
        String outback = resolve("Outback", 2F, 0.05F, Type.SANDY, Type.SAVANNA, Type.HOT, Type.DRY, Type.SPARSE);
        assertTrue(plays(outback, "desert.wind"), outback);
        assertTrue(plays(outback, "savanna.day"), outback);
        assertTrue(plays(outback, "jackal"), outback);
        assertTrue(plays(outback, "fish_eagle"), outback);
        assertFalse(plays(outback, "coyote"), outback);
        assertFalse(plays(outback, "raptor"), outback);
        assertFalse(plays(outback, "eagle"), outback);
    }

    @Test
    void aWoodedJungleHasNoWoodpeckersOrWolves() {
        String rainforest = resolve("Rainforest", 0.95F, 1.2F, Type.DENSE, Type.FOREST, Type.HILLS, Type.JUNGLE,
                Type.LUSH, Type.WET);
        assertTrue(plays(rainforest, "jungle"), rainforest);
        assertFalse(plays(rainforest, "woodpecker"), rainforest);
        assertFalse(plays(rainforest, "wolf"), rainforest);
    }

    @Test
    void aSandyWastelandHasTheDesertWindOnly() {
        // Biomes You Go's
        String outlands = resolve("Outlands", 2F, 0F, Type.DRY, Type.HOT, Type.SANDY, Type.WASTELAND);
        assertTrue(plays(outlands, "desert.wind"), outlands);
        assertFalse(plays(outlands, "wind"), outlands);
        // Not sandy: the wasteland's wind
        String wasteland = resolve("Wasteland", 2F, 0F, Type.WASTELAND, Type.DEAD, Type.DRY, Type.SPARSE);
        assertTrue(plays(wasteland, "wind"), wasteland);
    }
}
