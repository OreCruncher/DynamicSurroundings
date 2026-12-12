// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import com.google.gson.Gson;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the shipped biome rules give each biome, held in a golden file for the config rework (26.3's layout) to give
 * the same: each vanilla biome and fake one after the base game's config ({@code mcp.json}) and the storm wind, as
 * BiomeRegistry applies them (the real BiomeMatcher and BiomeInfo.update; only the game's mixin that keeps a biome's
 * info is passed over), written as the game's own dump of them (BiomeInfo.toString). Then again with each profile.
 */
public class BiomeResultsTests {

    static {
        GameStandIn.setUp();
    }

    private static final Path ASSETS = Paths.get("src", "main", "resources", "assets", "dsurround");

    private static ModConfiguration read(Path file) throws IOException {
        ModConfiguration config = new Gson().fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8),
                ModConfiguration.class);
        config.source = file.getFileName().toString();
        return config;
    }

    /**
     * The biomes as the registry has them: the vanilla ones and the fake ones
     */
    private static List<BiomeInfo> biomes() {
        List<BiomeInfo> biomes = new ArrayList<>();
        Biome.REGISTRY.getKeys().stream().sorted((a, b) -> a.toString().compareTo(b.toString()))
                .forEach(key -> biomes.add(new BiomeInfo(new BiomeHandler(Biome.REGISTRY.getObject(key)))));
        for (FakeBiome fake : new FakeBiome[]{BiomeRegistry.UNDERGROUND, BiomeRegistry.PLAYER, BiomeRegistry.UNDERWATER,
                BiomeRegistry.UNDEROCEAN, BiomeRegistry.UNDERDEEPOCEAN, BiomeRegistry.UNDERRIVER,
                BiomeRegistry.OUTERSPACE, BiomeRegistry.CLOUDS, BiomeRegistry.VILLAGE, BiomeRegistry.BATTLE_MUSIC})
            biomes.add(new BiomeInfo(fake));
        return biomes;
    }

    /**
     * Applies configs' biome rules as BiomeRegistry.init does, then the storm wind as its postInit does. A fake biome
     * whose rule reads its climate (the player's own biome's, which there is none of here) isn't matched.
     */
    private static List<String> resolve(List<ModConfiguration> configs) {
        List<BiomeInfo> biomes = biomes();
        for (ModConfiguration config : configs) {
            for (BiomeConfig rule : config.biomes) {
                BiomeMatcher matcher;
                try {
                    matcher = BiomeMatcher.getMatcher(rule);
                } catch (RuntimeException skipped) {
                    continue;
                }
                for (BiomeInfo biome : biomes) {
                    boolean matches;
                    try {
                        matches = matcher.match(biome);
                    } catch (RuntimeException | LinkageError readsThePlayersBiome) {
                        matches = false;
                    }
                    if (matches)
                        biome.update(rule);
                }
            }
        }
        BiomeRegistry.addStormWind(biomes);
        GameMusicRule.addTo(biomes);
        List<String> lines = new ArrayList<>();
        for (BiomeInfo biome : biomes)
            for (String line : biome.toString().split("\n"))
                lines.add(sortedTraits(line));
        return lines;
    }

    /**
     * A biome's trait line ("+ <SNOWY BEACH>") with its traits sorted: they come from a set in no lasting order
     */
    private static String sortedTraits(String line) {
        if (!line.startsWith("+ <") || !line.endsWith(">"))
            return line;
        String[] traits = line.substring(3, line.length() - 1).trim().split("\\s+");
        java.util.Arrays.sort(traits);
        return "+ <" + String.join(" ", traits) + ">";
    }

    @Test
    public void theShippedRulesGiveTheSameBiomes() throws IOException {
        // The base game's configs: our namespace's dsconfigs files (from the old mcp.json)
        List<ModConfiguration> base = ShippedConfigs.ours().load(problem -> {
            throw new AssertionError(problem);
        });
        List<Path> profiles;
        try (Stream<Path> files = Files.list(ASSETS.resolve("profiles"))) {
            profiles = files.filter(Files::isDirectory)
                    .sorted().collect(Collectors.toList());
        }
        assertTrue(!profiles.isEmpty(), "the profiles weren't found");

        List<String> lines = new ArrayList<>();
        lines.add("# Each biome after the shipped biome rules (BiomeResultsTests): the base game's config (mcp.json),");
        lines.add("# then that and each profile. A fake biome isn't matched by a rule reading its climate here.");
        lines.add("## mcp.json");
        lines.addAll(resolve(base));
        for (Path profile : profiles) {
            lines.add("## mcp.json + " + profile.getFileName() + ".json");
            List<ModConfiguration> run = new ArrayList<>(base);
            // A profile, as the game reads its folder (Profiles.configs)
            run.addAll(org.orecruncher.dsurround.registry.config.Profiles.configs(profile.getFileName().toString()));
            lines.addAll(resolve(run));
        }
        Golden.check("org/orecruncher/dsurround/configs/biome-results.golden", lines);
    }
}
