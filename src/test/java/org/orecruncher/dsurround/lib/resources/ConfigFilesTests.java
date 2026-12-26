// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.resources;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Where config files come from and in what order (ConfigFiles): ours first, then the other namespaces alphabetically,
 * each from the lowest pack to the highest; an uninstalled mod's namespace only from a player's resource pack; then
 * the config folder, for installed mods' namespaces
 */
public class ConfigFilesTests {

    /**
     * Packs and jars: each namespace's copies of a file, by pack, from the lowest
     */
    private static final class FakeSources implements ConfigFiles.Sources {
        final Map<String, List<ConfigFiles.Found>> copies = new HashMap<>();
        final Set<String> installed = new HashSet<>(Arrays.asList("minecraft", "dsurround", "biomesoplenty"));

        FakeSources add(String namespace, String pack, boolean playerPack) {
            this.copies.computeIfAbsent(namespace, k -> new ArrayList<>())
                    .add(new ConfigFiles.Found(pack, playerPack, namespace + " from " + pack));
            return this;
        }

        @Nonnull
        @Override
        public Iterable<String> namespaces() {
            return this.copies.keySet();
        }

        @Nonnull
        @Override
        public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
            return this.copies.getOrDefault(namespace, Collections.emptyList());
        }

        @Override
        public boolean installed(@Nonnull String namespace) {
            return this.installed.contains(namespace);
        }
    }

    private static List<String> texts(List<ConfigFile> files) {
        return files.stream().map(ConfigFile::text).collect(Collectors.toList());
    }

    @Test
    public void oursComeFirstThenTheOthersAlphabeticallyEachFromTheLowestPack() {
        var sources = new FakeSources()
                .add("biomesoplenty", "BoP's jar", false)
                .add("biomesoplenty", "a pack", true)
                .add("dsurround", "DS's jar", false)
                .add("dsurround", "a pack", true)
                .add("minecraft", "a pack", true);
        assertEquals(Arrays.asList("dsurround from DS's jar", "dsurround from a pack", "biomesoplenty from BoP's jar",
                        "biomesoplenty from a pack", "minecraft from a pack"),
                texts(ConfigFiles.find("biomes.json", sources, null, m -> {})));
    }

    @Test
    public void anUninstalledModsNamespaceCountsOnlyFromAPlayersPack() {
        var sources = new FakeSources()
                .add("traverse", "DS's jar", false)
                .add("mypack", "my pack", true);
        assertEquals(Collections.singletonList("mypack from my pack"),
                texts(ConfigFiles.find("biomes.json", sources, null, m -> {})));
    }

    @Test
    public void theConfigFolderComesLastForInstalledModsOnly(@TempDir Path folder) throws IOException {
        for (String namespace : new String[]{"dsurround", "biomesoplenty", "traverse"}) {
            Files.createDirectories(folder.resolve(namespace));
            Files.write(folder.resolve(namespace).resolve("biomes.json"), (namespace + " from the folder").getBytes(StandardCharsets.UTF_8));
        }
        var sources = new FakeSources().add("dsurround", "DS's jar", false);
        assertEquals(Arrays.asList("dsurround from DS's jar", "dsurround from the folder", "biomesoplenty from the folder"),
                texts(ConfigFiles.find("biomes.json", sources, folder, m -> {})));
    }
}
