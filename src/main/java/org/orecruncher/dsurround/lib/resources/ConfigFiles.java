// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.resources;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Finds a config file's copies, as the 26.x line does (its ResourceUtilities.findModResources): {@code
 * assets/<namespace>/dsconfigs/<file>} in mod jars and resource packs, then {@code config/dsurround/configs/<namespace>/
 * <file>}. Our namespace first, then the others alphabetically; each namespace's copies from the lowest resource pack
 * to the highest, so a later one can replace or add to an earlier. A namespace whose mod isn't installed counts only
 * from a player's own resource pack (the folder's), and from the config folder not at all.
 * <p>
 * Where the files are looked for is a {@link Sources}: the game's resource manager on the client
 * ({@link GameConfigSources}), the class path on a dedicated server, a fake in tests. 1.12.2 can't list a pack's
 * folders, so each namespace is asked for the file by name.
 */
public final class ConfigFiles {

    public static final String OURS = "dsurround";
    public static final String FOLDER = "dsconfigs";

    private ConfigFiles() {
    }

    /**
     * A copy of a file in a resource pack or jar
     */
    public static final class Found {
        final String pack;
        final boolean playerPack;
        final String text;

        public Found(@Nonnull String pack, boolean playerPack, @Nonnull String text) {
            this.pack = pack;
            this.playerPack = playerPack;
            this.text = text;
        }
    }

    /**
     * Where config files are looked for
     */
    public interface Sources {
        /**
         * Every namespace the packs and jars have
         */
        @Nonnull
        Iterable<String> namespaces();

        /**
         * A file's copies in a namespace, from the lowest pack to the highest
         */
        @Nonnull
        List<Found> copies(@Nonnull String namespace, @Nonnull String path);

        /**
         * Whether a namespace is an installed mod's (or the game's)
         */
        boolean installed(@Nonnull String namespace);
    }

    /**
     * Ours first, then alphabetical
     */
    private static final Comparator<String> ORDER = Comparator.<String, Boolean>comparing(ns -> !OURS.equals(ns))
            .thenComparing(Comparator.naturalOrder());

    /**
     * A file's copies, in the order they apply
     *
     * @param configFolder the player's {@code config/dsurround/configs}, or null for none
     * @param problems     told of a copy that can't be read
     */
    @Nonnull
    public static List<ConfigFile> find(@Nonnull String file, @Nonnull Sources sources, Path configFolder,
                                        @Nonnull Consumer<String> problems) {
        List<ConfigFile> found = new ArrayList<>();
        TreeSet<String> namespaces = new TreeSet<>(ORDER);
        sources.namespaces().forEach(namespaces::add);
        String path = FOLDER + "/" + file;
        for (String namespace : namespaces) {
            boolean installed = sources.installed(namespace);
            for (Found copy : sources.copies(namespace, path))
                if (installed || copy.playerPack)
                    found.add(new ConfigFile(namespace, copy.pack, copy.text));
        }
        if (configFolder != null && Files.isDirectory(configFolder)) {
            TreeSet<String> folders = new TreeSet<>(ORDER);
            try (Stream<Path> list = Files.list(configFolder)) {
                list.filter(Files::isDirectory).forEach(p -> folders.add(p.getFileName().toString()));
            } catch (IOException e) {
                problems.accept("Unable to look in " + configFolder + ": " + e.getMessage());
            }
            for (String namespace : folders) {
                Path copy = configFolder.resolve(namespace).resolve(file);
                if (!Files.isRegularFile(copy) || !sources.installed(namespace))
                    continue;
                try {
                    found.add(new ConfigFile(namespace, "the config folder (" + namespace + "/" + file + ")",
                            new String(Files.readAllBytes(copy), StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    problems.accept("Unable to read " + copy + ": " + e.getMessage());
                }
            }
        }
        return found;
    }
}
