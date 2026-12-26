// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/PresetLoader.java @ c5c3773e2e
// 26.x not taken: 3c9b48ca1b its resource reload listener and the configuration holding the presets: read as they are wanted (the config screen, /dsconfig), through ConfigFiles as the other dsconfigs files are

package org.orecruncher.dsurround.config;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import net.minecraftforge.common.config.Configuration;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads the config presets (see {@link ConfigPreset}) from every dsconfigs/presets.json, as the 26.x line's: the mod's
 * own first, then other namespaces' in jars and resource packs, then the config folder's configs/(namespace)/ (see
 * {@link ConfigFiles}); a modpack's file adds presets, replaces one by its id, or hides one. A value a preset can't
 * apply, or that presets may not change, is logged and left out, keeping the rest of the preset.
 */
public final class PresetLoader {

    public static final String FILE_NAME = "presets.json";

    /**
     * Groups no preset may change: Scary Content is a comfort choice that a preset must not turn back on; the commands'
     * names and the diagnostics aren't the player's look and feel
     */
    @Lifetime(Lifetime.Scope.GAME)
    private static final List<String> OFF_LIMITS = ImmutableList.of("scaryContent.", "commands.", "diagnostics.");

    private PresetLoader() {
    }

    /**
     * The presets as the game has them now (the client's resources and the config folder), checked against the mod's
     * configuration; problems are logged
     */
    @Nonnull
    public static List<ConfigPreset> current() {
        final Consumer<String> problems = message -> ModBase.log().warn("[Presets] %s", message);
        try {
            final Path folder = ModBase.dataDirectory() == null ? null
                    : ModBase.dataDirectory().toPath().resolve("configs");
            return load(GameConfigSources.client(problems), folder, ModBase.config(), problems);
        } catch (final VirtualMachineError e) {
            throw e;
        } catch (final Throwable t) {
            ModBase.log().error("Unable to read the presets", t);
            return ImmutableList.of();
        }
    }

    /**
     * The presets from the files, merged and checked against the configuration. Each problem found is described to
     * {@code problems}, naming where the file is.
     */
    @Nonnull
    public static List<ConfigPreset> load(@Nonnull ConfigFiles.Sources sources, @Nullable Path configFolder,
                                          @Nonnull Configuration config, @Nonnull Consumer<String> problems) {
        final List<List<ConfigPreset>> parsed = new ArrayList<>();
        for (final ConfigFile file : ConfigFiles.find(FILE_NAME, sources, configFolder, problems)) {
            final Consumer<String> report = problem -> problems.accept("[" + file.namespace() + "] " + FILE_NAME
                    + " (" + file.source() + "): " + problem);
            final JsonElement tree = ConfigReader.parse(file, report);
            final List<ConfigPreset> presets = new ArrayList<>();
            for (final ConfigPreset preset : ConfigPreset.parse(tree, report))
                presets.add(preset.hidden() ? preset : preset.validated(config, PresetLoader::allowed, report));
            parsed.add(presets);
        }
        return ConfigPreset.merge(parsed);
    }

    /**
     * Whether presets may change the option at a path
     */
    static boolean allowed(@Nonnull String path) {
        for (final String group : OFF_LIMITS)
            if (path.startsWith(group))
                return false;
        return true;
    }
}
