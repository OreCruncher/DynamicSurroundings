// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.testing;

import org.orecruncher.dsurround.config.ScriptDefinitionLoader;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.registry.biome.BiomeMatcher;
import org.orecruncher.lib.scripting.ScriptDefinitions;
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
    // A profile's folder, read as our namespace's dsconfigs; or null
    private final Path profile;

    private ShippedConfigs(Predicate<String> namespaces) {
        this(namespaces, null);
    }

    private ShippedConfigs(Predicate<String> namespaces, Path profile) {
        this.namespaces = namespaces;
        this.profile = profile;
    }

    /**
     * A profile's files (assets/dsurround/profiles/(name)/), as Profiles.configs reads them
     */
    public static ShippedConfigs profile(String name) {
        return new ShippedConfigs(ConfigFiles.OURS::equals, ASSETS.resolve("dsurround").resolve("profiles").resolve(name));
    }

    /**
     * The profiles' names: their folders
     */
    public static List<String> profiles() {
        try (Stream<Path> folders = Files.list(ASSETS.resolve("dsurround").resolve("profiles"))) {
            return folders.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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
     * Defines every shipped scripts.json's constants and functions (def.NAME) in the biome rules' and the conditions'
     * engines, as the game does before the registries load (ScriptDefinitionLoader.reload): shipped rules use them
     */
    public static void defineScripts() {
        List<String> problems = new ArrayList<>();
        ScriptDefinitions definitions = scripts();
        BiomeMatcher.defineScripts(definitions, problems::add);
        ExpressionEngine.instance().defineScripts(definitions, problems::add);
        if (!problems.isEmpty())
            throw new IllegalStateException("The shipped scripts.json: " + problems);
    }

    /**
     * Every shipped scripts.json's definitions, merged as the game merges them
     */
    public static ScriptDefinitions scripts() {
        List<String> problems = new ArrayList<>();
        ScriptDefinitions definitions = ScriptDefinitionLoader.load(
                ConfigFiles.find(ScriptDefinitionLoader.FILE_NAME, all(), null, problems::add), problems::add, message -> {
                });
        if (!problems.isEmpty())
            throw new IllegalStateException("The shipped scripts.json: " + problems);
        return definitions;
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
        if (this.profile != null)
            return Collections.singletonList(ConfigFiles.OURS);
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
        Path file = this.profile != null ? this.profile.resolve(path.substring(path.lastIndexOf('/') + 1))
                : ASSETS.resolve(namespace).resolve(path);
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
