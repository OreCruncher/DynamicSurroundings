// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biome.TempCategory;
import net.minecraftforge.common.BiomeDictionary.Type;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
     * A mod's biome as the registry would hand it over: a name, a climate, its types
     */
    private static final class ModBiome implements IBiome {
        private final String name;
        private final float temperature;
        private final float rainfall;
        private final Set<Type> types;
        // A biome of a class of its own, as a mod's, so biome.isLike matches nothing vanilla
        private final Biome biome = new Biome(new Biome.BiomeProperties("test")) {
        };

        ModBiome(String name, float temperature, float rainfall, Type... types) {
            this.name = name;
            this.temperature = temperature;
            this.rainfall = rainfall;
            this.types = new HashSet<>(Arrays.asList(types));
        }

        @Override
        public Biome getBiome() {
            return this.biome;
        }

        @Override
        public int getId() {
            return 1000;
        }

        @Override
        public ResourceLocation getKey() {
            return new ResourceLocation("biomesoplenty", this.name.toLowerCase().replace(' ', '_'));
        }

        @Override
        public String getName() {
            return this.name;
        }

        @Override
        public Set<Type> getTypes() {
            return this.types;
        }

        @Override
        public boolean canRain() {
            return this.rainfall > 0F;
        }

        @Override
        public boolean getEnableSnow() {
            return false;
        }

        @Override
        public float getFloatTemperature(@Nonnull BlockPos pos) {
            return this.temperature;
        }

        @Override
        public float getTemperature() {
            return this.temperature;
        }

        @Override
        public TempCategory getTempCategory() {
            return this.temperature < 0.2F ? TempCategory.COLD : this.temperature < 1.0F ? TempCategory.MEDIUM
                    : TempCategory.WARM;
        }

        @Override
        public boolean isHighHumidity() {
            return false;
        }

        @Override
        public float getRainfall() {
            return this.rainfall;
        }
    }

    /**
     * The heat haze a biome comes out with, the shipped rules applied as BiomeRegistry.init does
     */
    private static float heatHaze(ModBiome biome) {
        BiomeInfo info = new BiomeInfo(biome);
        for (ModConfiguration config : configs)
            for (BiomeConfig rule : config.biomes) {
                boolean matches;
                try {
                    matches = BiomeMatcher.getMatcher(rule).match(info);
                } catch (RuntimeException skipped) {
                    matches = false;
                }
                if (matches)
                    info.update(rule);
            }
        return info.getHeatHaze();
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
