// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/SoundFilter.java @ d3c3c351

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.util.SoundCategory;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;
import org.orecruncher.dsurround.config.SoundAction;
import org.orecruncher.dsurround.config.SoundConfigDefaults;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * What the sound settings screen shows: the search text, one mod (or all), a state (changed, blocked...) and a
 * category, all of which a sound has to match.
 * <p>
 * Search text is words, each of which has to be in the sound's ID, its mod's name, its title or its subtitle. Text
 * holding a regular expression's special characters (other than a dot, which IDs are full of) and making a valid one
 * is matched against the ID as a regular expression instead, as the screen always did.
 * <p>
 * The 26.x line's records are classes here (Jabel can't compile records), with the same accessors and equality.
 */
public final class SoundFilter {

    public static final SoundFilter NONE = new SoundFilter("", null, Show.ALL, Category.ALL);

    // A dot is left out: "block.stone" is words, and as a pattern it would find the same sounds anyway
    private static final Pattern REGEX_CHARACTERS = Pattern.compile("[\\\\^$*+?()\\[\\]{}|]");

    private final String search;
    private final @Nullable String mod;
    private final Show show;
    private final Category category;

    /**
     * @param search   the search box's text
     * @param mod      the namespace shown, or null for every one
     * @param show     which sounds by their settings
     * @param category the category shown
     */
    public SoundFilter(String search, @Nullable String mod, Show show, Category category) {
        this.search = search;
        this.mod = mod;
        this.show = show;
        this.category = category;
    }

    public String search() {
        return this.search;
    }

    @Nullable
    public String mod() {
        return this.mod;
    }

    public Show show() {
        return this.show;
    }

    public Category category() {
        return this.category;
    }

    /**
     * Which sounds to show by their settings.
     */
    public enum Show {
        ALL("all"),
        // Differs from what the mod ships: what the player has changed, not the sounds the mod culls itself
        CHANGED("changed"),
        BLOCKED("blocked"),
        CULLED("culled"),
        VOLUME("volume");

        private final String key;

        Show(String key) {
            this.key = key;
        }

        public String translationKey() {
            return "dsurround.text.soundconfig.filter.show." + this.key;
        }
    }

    /**
     * One of the game's sound categories, one of the mod's category volumes, or neither for every sound.
     */
    public static final class Category {
        public static final Category ALL = new Category(null, null);

        private final @Nullable SoundCategory source;
        private final @Nullable VolumeCategory volume;

        public Category(@Nullable SoundCategory source, @Nullable VolumeCategory volume) {
            this.source = source;
            this.volume = volume;
        }

        @Nullable
        public SoundCategory source() {
            return this.source;
        }

        @Nullable
        public VolumeCategory volume() {
            return this.volume;
        }

        public static Category of(SoundCategory source) {
            return new Category(source, null);
        }

        public static Category of(VolumeCategory volume) {
            return new Category(null, volume);
        }

        public boolean isAll() {
            return this.source == null && this.volume == null;
        }

        boolean matches(Row row) {
            if (this.source != null)
                return row.source() == this.source;
            if (this.volume != null)
                return row.volumeCategory() == this.volume;
            return true;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o)
                return true;
            if (!(o instanceof Category))
                return false;
            final Category other = (Category) o;
            return this.source == other.source && this.volume == other.volume;
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.source, this.volume);
        }

        @Override
        public String toString() {
            return "Category[source=" + this.source + ", volume=" + this.volume + "]";
        }
    }

    /**
     * What a filter looks at in a sound: its settings, live, and what is worked out once when the screen opens.
     */
    public static final class Row {
        private final IndividualSoundConfigEntry config;
        private final SoundConfigDefaults.Policy defaults;
        private final String modName;
        private final String searchText;
        private final SoundCategory source;
        private final @Nullable VolumeCategory volumeCategory;

        /**
         * @param config         the settings the row edits
         * @param defaults       what the mod ships for the sound
         * @param modName        its mod's (or resource pack's) name, or its namespace
         * @param searchText     its ID, mod name, title and subtitle, in lower case, for the search's words
         * @param source         the game's category it plays in
         * @param volumeCategory the mod's category volume it is in, or null
         */
        public Row(IndividualSoundConfigEntry config, SoundConfigDefaults.Policy defaults, String modName,
                   String searchText, SoundCategory source, @Nullable VolumeCategory volumeCategory) {
            this.config = config;
            this.defaults = defaults;
            this.modName = modName;
            this.searchText = searchText;
            this.source = source;
            this.volumeCategory = volumeCategory;
        }

        public IndividualSoundConfigEntry config() {
            return this.config;
        }

        public SoundConfigDefaults.Policy defaults() {
            return this.defaults;
        }

        public String modName() {
            return this.modName;
        }

        public String searchText() {
            return this.searchText;
        }

        public SoundCategory source() {
            return this.source;
        }

        @Nullable
        public VolumeCategory volumeCategory() {
            return this.volumeCategory;
        }

        public String namespace() {
            return this.config.soundEventId.getResourceDomain();
        }

        boolean isChanged() {
            return this.config.action != this.defaults.action() || this.config.volumeScale != this.defaults.volumeScale();
        }
    }

    public boolean isNone() {
        return this.search.trim().isEmpty() && this.mod == null && this.show == Show.ALL && this.category.isAll();
    }

    public SoundFilter withSearch(String search) {
        return new SoundFilter(search == null ? "" : search, this.mod, this.show, this.category);
    }

    public SoundFilter withMod(@Nullable String mod) {
        return new SoundFilter(this.search, mod, this.show, this.category);
    }

    public SoundFilter withShow(Show show) {
        return new SoundFilter(this.search, this.mod, show, this.category);
    }

    public SoundFilter withCategory(Category category) {
        return new SoundFilter(this.search, this.mod, this.show, category);
    }

    /**
     * The test for a row, with the search worked out once. A row's settings are read when it is tested, so a test
     * made before a change doesn't see it.
     */
    public Predicate<Row> compile() {
        var searchTest = compileSearch(this.search);
        return row -> (this.mod == null || this.mod.equals(row.namespace()))
                && this.category.matches(row)
                && showMatches(this.show, row)
                && searchTest.test(row);
    }

    private static boolean showMatches(Show show, Row row) {
        return switch (show) {
            case ALL -> true;
            case CHANGED -> row.isChanged();
            case BLOCKED -> row.config().action == SoundAction.BLOCK;
            case CULLED -> row.config().action == SoundAction.CULL;
            case VOLUME -> row.config().volumeScale != 100;
        };
    }

    private static Predicate<Row> compileSearch(String search) {
        var text = search.trim();
        if (text.isEmpty())
            return row -> true;

        if (REGEX_CHARACTERS.matcher(text).find()) {
            try {
                var pattern = Pattern.compile(text, Pattern.CASE_INSENSITIVE);
                return row -> pattern.matcher(row.config().soundEventIdProjected).find();
            } catch (PatternSyntaxException ignored) {
                // Not a valid one, so words
            }
        }

        var words = Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+")).filter(w -> !w.isEmpty()).toArray(String[]::new);
        return row -> {
            for (var word : words)
                if (!row.searchText().contains(word))
                    return false;
            return true;
        };
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof SoundFilter))
            return false;
        final SoundFilter other = (SoundFilter) o;
        return this.search.equals(other.search) && Objects.equals(this.mod, other.mod) && this.show == other.show
                && this.category.equals(other.category);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.search, this.mod, this.show, this.category);
    }

    @Override
    public String toString() {
        return "SoundFilter[search=" + this.search + ", mod=" + this.mod + ", show=" + this.show + ", category=" + this.category + "]";
    }
}
