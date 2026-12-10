// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.BiomeDictionary.Type;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Set;

/**
 * The 26.x line's biome tags its biome rules name that Forge 1.12.2's biome dictionary hasn't, as bare names in the
 * biome rules (26.3's resource packs start every music rule with OVERWORLD), worked out from the types and the name.
 * A rule naming one didn't compile before, and was skipped.
 */
enum LineTag {
    /**
     * A biome of the overworld: not the Nether's, the End's, the void or a fake one. Forge's types don't say which
     * dimension a biome generates in, so a mod's dimension's biomes count too
     */
    OVERWORLD {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return !fake && !types.contains(Type.NETHER) && !types.contains(Type.END) && !types.contains(Type.VOID);
        }
    },
    /**
     * A coniferous forest
     */
    TAIGA {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return types.contains(Type.CONIFEROUS) && types.contains(Type.FOREST);
        }
    },
    /**
     * Hot, dry and sandy, as vanilla's desert is typed
     */
    DESERT {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return types.contains(Type.HOT) && types.contains(Type.DRY) && types.contains(Type.SANDY);
        }
    },
    /**
     * Full of flowers, by its name or id: the flower forest, sunflower plains, a mod's flower fields
     */
    FLORAL {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return !fake && (name.toLowerCase(Locale.ROOT).contains("flower")
                    || id != null && id.getResourcePath().toLowerCase(Locale.ROOT).contains("flower"));
        }
    },
    /**
     * An ocean that isn't a deep one
     */
    SHALLOW_OCEAN {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return !fake && types.contains(Type.OCEAN) && !BiomeInfo.isDeepOcean(types, name);
        }
    },
    /**
     * A deep ocean, by its name
     */
    DEEP_OCEAN {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return !fake && BiomeInfo.isDeepOcean(types, name);
        }
    },
    /**
     * A cave biome: 1.12.2 has none
     */
    CAVE {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return false;
        }
    },
    /**
     * An underground biome: 1.12.2 has none (the mod's fake Underground biome stands for being underground, and is
     * matched by its name)
     */
    UNDERGROUND {
        @Override
        boolean test(@Nonnull final Set<Type> types, final boolean fake, @Nonnull final String name, @Nullable final ResourceLocation id) {
            return false;
        }
    };

    abstract boolean test(@Nonnull Set<Type> types, boolean fake, @Nonnull String name, @Nullable ResourceLocation id);

    boolean test(@Nonnull final BiomeInfo biome) {
        return test(biome.getBiomeTypes(), biome.isFake(), biome.getBiomeName(), biome.getKey());
    }
}
