// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import com.google.common.collect.ImmutableSet;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.BiomeDictionary.Type;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the 26.x line's biome tags Forge's types haven't, worked out from the types and names
 */
public class LineTagTests {

    private static boolean test(LineTag tag, Set<Type> types, boolean fake, String name, String id) {
        return tag.test(types, fake, name, id == null ? null : new ResourceLocation(id));
    }

    @Test
    void theOverworldIsNotTheNetherTheEndTheVoidOrFake() {
        assertTrue(test(LineTag.OVERWORLD, ImmutableSet.of(Type.PLAINS), false, "Plains", "minecraft:plains"));
        assertFalse(test(LineTag.OVERWORLD, ImmutableSet.of(Type.NETHER, Type.HOT), false, "Hell", "minecraft:hell"));
        assertFalse(test(LineTag.OVERWORLD, ImmutableSet.of(Type.END), false, "The End", "minecraft:sky"));
        assertFalse(test(LineTag.OVERWORLD, ImmutableSet.of(Type.VOID), false, "The Void", "minecraft:void"));
        assertFalse(test(LineTag.OVERWORLD, ImmutableSet.of(), true, "Underground", null));
    }

    @Test
    void aTaigaIsAConiferousForest() {
        assertTrue(test(LineTag.TAIGA, ImmutableSet.of(Type.COLD, Type.CONIFEROUS, Type.FOREST), false, "Taiga", "minecraft:taiga"));
        assertFalse(test(LineTag.TAIGA, ImmutableSet.of(Type.FOREST), false, "Forest", "minecraft:forest"));
    }

    @Test
    void aDesertIsHotDryAndSandy() {
        assertTrue(test(LineTag.DESERT, ImmutableSet.of(Type.HOT, Type.DRY, Type.SANDY), false, "Desert", "minecraft:desert"));
        assertFalse(test(LineTag.DESERT, ImmutableSet.of(Type.SANDY, Type.BEACH), false, "Beach", "minecraft:beaches"));
    }

    @Test
    void floralIsByNameOrId() {
        assertTrue(test(LineTag.FLORAL, ImmutableSet.of(Type.FOREST), false, "Flower Forest", "minecraft:mutated_forest"));
        assertTrue(test(LineTag.FLORAL, ImmutableSet.of(Type.PLAINS), false, "Sunflower Plains", "minecraft:mutated_plains"));
        assertTrue(test(LineTag.FLORAL, ImmutableSet.of(Type.PLAINS), false, "Meadow", "somemod:flower_field"));
        assertFalse(test(LineTag.FLORAL, ImmutableSet.of(Type.FOREST), false, "Forest", "minecraft:forest"));
    }

    @Test
    void anOceanIsShallowOrDeepByItsName() {
        Set<Type> ocean = ImmutableSet.of(Type.OCEAN, Type.WATER);
        assertTrue(test(LineTag.SHALLOW_OCEAN, ocean, false, "Ocean", "minecraft:ocean"));
        assertFalse(test(LineTag.DEEP_OCEAN, ocean, false, "Ocean", "minecraft:ocean"));
        assertTrue(test(LineTag.DEEP_OCEAN, ocean, false, "Deep Ocean", "minecraft:deep_ocean"));
        assertFalse(test(LineTag.SHALLOW_OCEAN, ocean, false, "Deep Ocean", "minecraft:deep_ocean"));
        assertFalse(test(LineTag.SHALLOW_OCEAN, ImmutableSet.of(Type.PLAINS), false, "Plains", "minecraft:plains"));
        assertFalse(test(LineTag.DEEP_OCEAN, ocean, true, "UnderDOCN", null));
    }

    @Test
    void thereAreNoCaveOrUndergroundBiomes() {
        assertFalse(test(LineTag.CAVE, ImmutableSet.of(), false, "Caves", "somemod:caves"));
        assertFalse(test(LineTag.UNDERGROUND, ImmutableSet.of(), true, "Underground", null));
    }
}
