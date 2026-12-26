// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary.Type;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A mod's biome for the tests, as the registry would hand it over: a name, a climate, its types
 */
final class ModBiome implements IBiome {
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
    public boolean isHighHumidity() {
        return false;
    }

    @Override
    public float getRainfall() {
        return this.rainfall;
    }

    /**
     * The biome with the rules applied as BiomeRegistry.init does, then the storm wind
     */
    BiomeInfo resolve(List<ModConfiguration> configs) {
        BiomeInfo info = new BiomeInfo(this);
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
        BiomeRegistry.addStormWind(Collections.singletonList(info));
        return info;
    }
}
