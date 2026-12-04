// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.config.ScriptDefinitionLoader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.testing.GameStandIn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * scripts.json's definitions in biome rules: a biome function and a constant, used as def. names, with or without
 * parentheses, match as what they stand for does
 */
public class BiomeRuleDefinitionsTests {

    static {
        GameStandIn.setUp();
    }

    private static BiomeMatcher matcher(String script) {
        BiomeConfig config = new BiomeConfig();
        config.conditions = script;
        return BiomeMatcher.getMatcher(config);
    }

    @Test
    public void aDefinedFunctionMatchesAsWhatItStandsFor() {
        List<String> problems = new ArrayList<>();
        var definitions = ScriptDefinitionLoader.load(Collections.singletonList(new ConfigFile("dsurround", "test", """
                {
                  "constants": { "WET_RAIN": 0.8 },
                  "biome": { "isWetland": "SWAMP || (biome.isWet && biome.rainfall >= def.WET_RAIN)" }
                }""")), problems::add, problems::add);
        BiomeMatcher.defineScripts(definitions, problems::add);
        assertEquals(Collections.emptyList(), problems);

        BiomeMatcher plain = matcher("SWAMP || (biome.isWet && biome.rainfall >= 0.8)");
        BiomeMatcher called = matcher("def.isWetland()");
        BiomeMatcher named = matcher("def.isWetland && !biome.isFake");
        int matched = 0;
        for (Biome biome : Biome.REGISTRY) {
            BiomeInfo info = new BiomeInfo(new BiomeHandler(biome));
            boolean expected = plain.match(info);
            assertEquals(expected, called.match(info), biome.getBiomeName());
            assertEquals(expected, named.match(info), biome.getBiomeName());
            if (expected)
                matched++;
        }
        assertTrue(matched > 2, "matched " + matched);
    }
}
