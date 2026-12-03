// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.testing;

import org.orecruncher.dsurround.config.data.DsConfigLoader;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.config.ModConfiguration;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The config files the mod ships in the new layout (src/main/resources/assets/(namespace)/dsconfigs), as the game finds
 * them: every namespace's, each mod taken as installed, or only some namespaces' (the base game's: ours)
 */
public final class ShippedConfigs implements ConfigFiles.Sources {

    public static final Path ASSETS = Paths.get("src", "main", "resources", "assets");

    private final Predicate<String> namespaces;

    private ShippedConfigs(Predicate<String> namespaces) {
        this.namespaces = namespaces;
    }

    public static ShippedConfigs all() {
        return new ShippedConfigs(ns -> true);
    }

    /**
     * Ours only: what the base game, with no other mods, reads
     */
    public static ShippedConfigs ours() {
        return new ShippedConfigs(ConfigFiles.OURS::equals);
    }

    /**
     * The configs the registries take from them
     */
    public List<ModConfiguration> load(@Nonnull Consumer<String> problems) {
        return DsConfigLoader.load(this, null, problems);
    }

    @Nonnull
    @Override
    public Iterable<String> namespaces() {
        try (Stream<Path> folders = Files.list(ASSETS)) {
            return folders.filter(p -> Files.isDirectory(p.resolve(ConfigFiles.FOLDER)))
                    .map(p -> p.getFileName().toString()).filter(this.namespaces).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Nonnull
    @Override
    public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
        Path file = ASSETS.resolve(namespace).resolve(path);
        if (!Files.isRegularFile(file))
            return Collections.emptyList();
        try {
            return new ArrayList<>(Collections.singletonList(new ConfigFiles.Found("the mod's jar", false,
                    new String(Files.readAllBytes(file), StandardCharsets.UTF_8))));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public boolean installed(@Nonnull String namespace) {
        return true;
    }
}
