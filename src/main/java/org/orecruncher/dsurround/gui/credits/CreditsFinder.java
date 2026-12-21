// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/credits/CreditsFinder.java @ 592a40e649

package org.orecruncher.dsurround.gui.credits;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * Finds the credits files of the active packs, for the credits screen.
 * <ul>
 *   <li>A resource pack (one the player or a server added) keeps its credits at its root, as {@code CREDITS.md} or
 *       {@code credits.md}, where they are on its download page too; failing that, in
 *       {@code assets/<namespace>/credits.md}. It is listed once, by the pack's title.</li>
 *   <li>A mod keeps them in {@code assets/<namespace>/credits.md}, as Dynamic Surroundings does, listed by the mod's
 *       name.</li>
 * </ul>
 * Only active packs are asked, so a pack turned off drops out. The order is the pack screen's: highest priority
 * first. A file with the same text as one already listed (the mod's own copy, read first; a jar holding several
 * mods) is left out, as is an empty or unreadable one. The packs are 1.12.2's through {@link Pack} (the 26.x line's
 * are newer Minecraft's), so this has no game in it.
 */
public final class CreditsFinder {

    @Lifetime(Lifetime.Scope.GAME)
    static final List<String> ROOT_FILES = Arrays.asList("CREDITS.md", "credits.md");
    static final String ASSET_FILE = "credits.md";
    static final char BOM = 0xFEFF;

    private CreditsFinder() {
    }

    /**
     * @param first   an entry listed before the packs (the mod's own credits), if any
     * @param packs   the active packs, lowest priority first, as the resource manager takes them
     * @param modName a mod's display name by its id, empty if no mod has that id
     */
    public static List<CreditsEntry> find(Optional<CreditsEntry> first, List<? extends Pack> packs,
            Function<String, Optional<String>> modName) {
        var entries = new ArrayList<CreditsEntry>();
        Set<String> seen = new HashSet<>();
        first.ifPresent(entry -> add(entries, seen, entry));

        for (int i = packs.size() - 1; i >= 0; i--) {
            var pack = packs.get(i);
            if (pack.isResourcePack()) {
                resourcePackCredits(pack).ifPresent(text -> add(entries, seen, new CreditsEntry(pack.title(), text)));
            } else {
                // A mod's pack can hold several mods' assets; each namespace is asked, in a fixed order
                for (var namespace : new TreeSet<>(safely(pack::namespaces))) {
                    var name = modName.apply(namespace).orElse(pack.title());
                    assetCredits(pack, namespace).ifPresent(text -> add(entries, seen, new CreditsEntry(name, text)));
                }
            }
        }
        return entries;
    }

    private static Optional<String> resourcePackCredits(Pack pack) {
        for (var name : ROOT_FILES) {
            var text = clean(() -> pack.rootFile(name));
            if (text.isPresent())
                return text;
        }
        for (var namespace : new TreeSet<>(safely(pack::namespaces))) {
            var text = assetCredits(pack, namespace);
            if (text.isPresent())
                return text;
        }
        return Optional.empty();
    }

    private static Optional<String> assetCredits(Pack pack, String namespace) {
        return clean(() -> pack.asset(namespace, ASSET_FILE));
    }

    private static void add(List<CreditsEntry> entries, Set<String> seen, CreditsEntry entry) {
        // Line endings don't make a file different
        if (seen.add(entry.markdown().replace("\r\n", "\n").trim()))
            entries.add(entry);
    }

    // A pack's lookup can throw (a broken zip); that pack's file is then left out
    private static Collection<String> safely(Lookup<Collection<String>> lookup) {
        try {
            var result = lookup.get();
            return result == null ? new ArrayList<>() : result;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static Optional<String> clean(Lookup<Optional<String>> lookup) {
        try {
            var text = lookup.get();
            if (text == null || !text.isPresent())
                return Optional.empty();
            var s = text.get();
            // A BOM would show as a stray character
            if (!s.isEmpty() && s.charAt(0) == BOM)
                s = s.substring(1);
            return s.trim().isEmpty() ? Optional.empty() : Optional.of(s);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @FunctionalInterface
    private interface Lookup<T> {
        T get() throws Exception;
    }

    /**
     * An active pack, as the finder asks it
     */
    public interface Pack {

        /**
         * What the pack is listed as: its title (a resource pack), or the mod's name where a namespace is no mod's
         */
        String title();

        /**
         * A pack the player or a server added, as against a mod's
         */
        boolean isResourcePack();

        /**
         * The namespaces it has assets in
         */
        Collection<String> namespaces() throws Exception;

        /**
         * A file at its root, as UTF-8 text, empty if it has none
         */
        Optional<String> rootFile(String name) throws Exception;

        /**
         * {@code assets/<namespace>/<path>}, as UTF-8 text, empty if it has none
         */
        Optional<String> asset(String namespace, String path) throws Exception;
    }

    /**
     * One entry in the credits screen's list: what it is called there, and its Markdown. A class, as the 26.x
     * line's record can't be here.
     */
    public static final class CreditsEntry {
        private final String name;
        private final String markdown;

        public CreditsEntry(String name, String markdown) {
            this.name = name;
            this.markdown = markdown;
        }

        public String name() {
            return this.name;
        }

        public String markdown() {
            return this.markdown;
        }

        @Override
        public String toString() {
            return "CreditsEntry[" + this.name + "]";
        }
    }
}
