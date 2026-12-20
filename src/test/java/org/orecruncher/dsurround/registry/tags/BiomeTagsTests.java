// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.tags;

import net.minecraft.init.Biomes;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeHandler;
import org.orecruncher.dsurround.registry.biome.traits.BiomeTraits;
import org.orecruncher.dsurround.registry.biome.traits.TraitSource;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Biome tags (tags/worldgen/biome/is_<type>.json): read as the other tags are, members by id, and the types they give
 * a biome taken as given (BiomeHandler, BiomeTraits)
 */
class BiomeTagsTests {

    static {
        GameStandIn.setUp();
    }

    /**
     * Files by namespace and path within dsconfigs; the namespaces in {@code installed} are installed mods'
     */
    private static final class Files implements ConfigFiles.Sources {
        final Map<String, Map<String, String>> files = new HashMap<>();
        final Set<String> installed = new HashSet<>(Arrays.asList("minecraft", "dsurround", "biomesmod"));

        Files add(String namespace, String tag, String json) {
            this.files.computeIfAbsent(namespace, k -> new HashMap<>())
                    .put(TagResolver.filePath(TagResolver.BIOME, tag), json);
            return this;
        }

        @Nonnull
        @Override
        public Iterable<String> namespaces() {
            return this.files.keySet();
        }

        @Nonnull
        @Override
        public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
            final String json = this.files.getOrDefault(namespace, Collections.emptyMap()).get(path);
            return json == null ? Collections.emptyList()
                    : Collections.singletonList(new ConfigFiles.Found("a jar", false, json));
        }

        @Override
        public boolean installed(@Nonnull String namespace) {
            return this.installed.contains(namespace);
        }
    }

    private static TagRegistry loaded(Files files, ModConfiguration... configs) {
        final TagRegistry tags = new TagRegistry(problems -> files, null);
        GameStandIn.call(tags, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(tags, "init", config);
        GameStandIn.call(tags, "postInit");
        return tags;
    }

    private static ResourceLocation id(String id) {
        return new ResourceLocation(id);
    }

    @Test
    void aTagForEachTypeLaidOutAs26xs() {
        assertEquals("dsurround:is_forest", BiomeTags.of("FOREST"));
        assertEquals("dsconfigs/tags/worldgen/biome/is_forest.json",
                TagResolver.filePath(TagResolver.BIOME, BiomeTags.of("FOREST")));
        assertEquals(Arrays.asList("dsurround:no_seasonal_tint", "dsurround:is_cold", "dsurround:is_swamp"),
                BiomeTags.all(Arrays.asList("COLD", "SWAMP")));
    }

    @Test
    void filesNameBiomesByIdAndOtherTags() {
        final TagRegistry tags = loaded(new Files()
                // No namespace is the game's; another tag's members come in with #
                .add("minecraft", "is_swamp", "{\"values\": [\"birch_forest\", \"#dsurround:my_marshes\"]}")
                .add("biomesmod", "is_swamp", "{\"values\": [{\"id\": \"biomesmod:bog\", \"required\": false}]}")
                .add("dsurround", "my_marshes", "{\"values\": [\"minecraft:roofed_forest\"]}")
                // A mod that isn't installed: its biomes are left out
                .add("minecraft", "is_dead", "{\"values\": [\"gone:wasteland\", \"minecraft:desert\"]}"));
        final String swamp = BiomeTags.of("SWAMP");
        assertTrue(tags.is(swamp, id("minecraft:birch_forest")));
        assertTrue(tags.is(swamp, id("minecraft:roofed_forest")));
        // Not registered, but an installed mod's: kept, for a biome it makes later (OTG's)
        assertTrue(tags.is(swamp, id("biomesmod:bog")));
        assertFalse(tags.is(swamp, id("minecraft:forest")));
        assertTrue(tags.is(BiomeTags.of("DEAD"), id("minecraft:desert")));
        assertFalse(tags.is(BiomeTags.of("DEAD"), id("gone:wasteland")));
        assertEquals(Arrays.asList("dsurround:is_swamp", "dsurround:my_marshes"), tags.tagsOf(id("minecraft:roofed_forest")));
    }

    @Test
    void aConfigsBiomeTagsSectionAddsToThem() {
        final ModConfiguration config = new com.google.gson.Gson().fromJson(
                "{\"biomeTags\": {\"is_mountain\": [\"minecraft:plains\"]}}", ModConfiguration.class);
        final TagRegistry tags = loaded(new Files(), config);
        assertTrue(tags.is(BiomeTags.of("MOUNTAIN"), id("minecraft:plains")));
    }

    @Test
    void aTaggedTypeIsGivenAndSettlesItsGroup() {
        final TagRegistry before = RegistryManager.TAGS;
        try {
            RegistryManager.TAGS = loaded(new Files()
                    .add("minecraft", "is_swamp", "{\"values\": [\"minecraft:birch_forest\"]}"));
            final BiomeTraits birch = new BiomeHandler(Biomes.BIRCH_FOREST).getTraits();
            assertEquals(TraitSource.TAG, birch.sourceOf("SWAMP"));
            assertEquals(TraitSource.DICTIONARY, birch.sourceOf("FOREST"));
            assertTrue(birch.describe().contains("SWAMP (tag)"));
            // Not in the tag: as before
            assertNull(new BiomeHandler(Biomes.FOREST).getTraits().sourceOf("SWAMP"));
        } finally {
            RegistryManager.TAGS = before;
        }
    }
}
