// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.blockstate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.DimensionConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.dimension.DimensionRegistry;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the shipped block and dimension rules give, held in golden files for the config rework (26.3's layout) to
 * give the same: the base game's config ({@code mcp.json}), then that and each profile, applied by the real registries
 * (BlockStateRegistry.init, DimensionRegistry.init; only the map that keeps each block state's data is passed
 * over), each block's profile written as the game's dump writes it, each dimension's config as it merged.
 */
public class BlockAndDimensionResultsTests {

    static {
        GameStandIn.setUp();
    }

    private static final Path ASSETS = Paths.get("src", "main", "resources", "assets", "dsurround");

    private static ModConfiguration read(Path file) throws IOException {
        return new Gson().fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), ModConfiguration.class);
    }

    private static List<List<ModConfiguration>> runs(List<String> names) throws IOException {
        // The base game's configs: our namespace's dsconfigs files (from the old mcp.json)
        List<ModConfiguration> base = ShippedConfigs.ours().load(problem -> {
            throw new AssertionError(problem);
        });
        List<Path> profiles;
        try (Stream<Path> files = Files.list(ASSETS.resolve("profiles"))) {
            profiles = files.filter(Files::isDirectory)
                    .sorted().collect(Collectors.toList());
        }
        List<List<ModConfiguration>> runs = new ArrayList<>();
        names.add("mcp.json");
        runs.add(base);
        for (Path profile : profiles) {
            names.add("mcp.json + " + profile.getFileName() + ".json");
            List<ModConfiguration> run = new ArrayList<>(base);
            // A profile, as the game reads its folder (Profiles.configs)
            run.addAll(org.orecruncher.dsurround.registry.config.Profiles.configs(profile.getFileName().toString()));
            runs.add(run);
        }
        return runs;
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theShippedRulesGiveTheSameBlocks() throws IOException {
        List<String> names = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        lines.add("# Each block rule's blocks after the shipped rules (BlockAndDimensionResultsTests): mcp.json, then that");
        lines.add("# and each profile; sorted by the block (states) the rule names");
        int i = 0;
        org.orecruncher.dsurround.registry.tags.TagRegistry before = org.orecruncher.dsurround.registry.RegistryManager.TAGS;
        try {
            for (List<ModConfiguration> run : runs(names)) {
                // The tags first, as the game loads them (a block rule may name one): the shipped tag files and the run's
                org.orecruncher.dsurround.registry.tags.TagRegistry tags = new org.orecruncher.dsurround.registry.tags.TagRegistry(
                        problems -> org.orecruncher.dsurround.testing.ShippedConfigs.all(), null);
                GameStandIn.call(tags, "preInit");
                for (ModConfiguration config : run)
                    GameStandIn.call(tags, "init", config);
                GameStandIn.call(tags, "postInit");
                org.orecruncher.dsurround.registry.RegistryManager.TAGS = tags;
                BlockStateRegistry blocks = new BlockStateRegistry();
                GameStandIn.set(blocks, "registry", new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>());
                for (ModConfiguration config : run)
                    GameStandIn.call(blocks, "init", config);
                lines.add("## " + names.get(i++));
                Map<Object, Object> registry = (Map<Object, Object>) GameStandIn.get(blocks, "registry");
                registry.entrySet().stream().map(e -> e.getKey() + " =>" + e.getValue()).sorted().forEach(lines::add);
            }
        } finally {
            org.orecruncher.dsurround.registry.RegistryManager.TAGS = before;
        }
        Golden.check("org/orecruncher/dsurround/configs/block-results.golden", lines);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theShippedRulesGiveTheSameDimensions() throws IOException {
        List<String> names = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        lines.add("# Each dimension's config as the shipped rules merge it (BlockAndDimensionResultsTests): mcp.json, then");
        lines.add("# that and each profile");
        Gson gson = new GsonBuilder().create();
        int i = 0;
        for (List<ModConfiguration> run : runs(names)) {
            DimensionRegistry dimensions = new DimensionRegistry();
            GameStandIn.call(dimensions, "preInit");
            for (ModConfiguration config : run)
                GameStandIn.call(dimensions, "init", config);
            GameStandIn.call(dimensions, "postInit");
            lines.add("## " + names.get(i++));
            for (DimensionConfig d : (List<DimensionConfig>) GameStandIn.get(dimensions, "cache"))
                lines.add(gson.toJson(d));
        }
        Golden.check("org/orecruncher/dsurround/configs/dimension-results.golden", lines);
    }
}
