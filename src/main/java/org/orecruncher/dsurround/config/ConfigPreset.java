// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/config/ConfigPreset.java @ 9b47be8543
// 26.x not taken: 3c9b48ca1b its own config framework's properties and moved-property pairing: Forge's config properties here, named by their ModOptions paths (OptionPaths); no moved paths are followed yet
// 26.x package: not followed (it works on the mod's own options, ModOptions paths through OptionPaths, beside it)

package org.orecruncher.dsurround.config;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A named set of values for some of the config options, applied in one go from the config screen, from the 26.x line.
 * A preset is an action, not a setting: applying it sets the values it lists and nothing else, and nothing remembers
 * which preset was applied. Presets list only the options they care about, so applying one leaves the rest alone, and
 * presets add up.
 * <p>
 * A presets file is a JSON array of objects, each with an {@code id}, {@code values} (options by their ModOptions path,
 * {@code weatherOptions.sky.enableDynamicClouds}, to the values to give them), and optionally a {@code name} and
 * {@code description} to show; without them the translations "dsurround.cfg.preset.id" and its ".tooltip" are used.
 * Each is in a {@code group}, a row of buttons of its own ({@link #FEATURES} if not given; "dsurround.cfg.presets.group.
 * name" names it). Files are merged in the order they are read (see {@link #merge}): a preset with an id already seen
 * replaces it, and {@code "hidden": true} removes it. Values are worked on as Forge keeps them, as text; a choice of
 * an enum's matches its name in any case ({@code "FAST"} and {@code "fast"}). A class, not the 26.x line's record
 * (Jabel can't compile records).
 */
public final class ConfigPreset {

    /**
     * The group a preset is in unless it names one
     */
    public static final String FEATURES = "features";
    /**
     * Where the presets' translations are: "dsurround.cfg.preset.id", "dsurround.cfg.presets.group.name"
     */
    public static final String TRANSLATION_ROOT = "dsurround.cfg";

    private final String id;
    @Nullable
    private final String name;
    @Nullable
    private final String description;
    private final String group;
    private final boolean hidden;
    private final Map<String, JsonElement> values;

    /**
     * @param id          the preset's name in commands and translation keys
     * @param name        what to call it, or null to use its translation
     * @param description what it does, or null to use its translation
     * @param group       the row of buttons it is in
     * @param hidden      whether this entry removes the preset with its id rather than defining one
     * @param values      each option's path, and the value to give it, in the order they are listed
     */
    public ConfigPreset(@Nonnull String id, @Nullable String name, @Nullable String description, @Nonnull String group,
                        boolean hidden, @Nonnull Map<String, JsonElement> values) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.group = group;
        this.hidden = hidden;
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public String id() {
        return this.id;
    }

    @Nullable
    public String name() {
        return this.name;
    }

    @Nullable
    public String description() {
        return this.description;
    }

    public String group() {
        return this.group;
    }

    public boolean hidden() {
        return this.hidden;
    }

    public Map<String, JsonElement> values() {
        return this.values;
    }

    /**
     * The presets in a presets file. An entry that isn't a valid preset is described to {@code problems} and left out,
     * so one mistake in a modpack's file doesn't lose the rest.
     */
    @Nonnull
    public static List<ConfigPreset> parse(@Nullable JsonElement tree, @Nonnull Consumer<String> problems) {
        if (tree == null)
            return ImmutableList.of();
        if (!tree.isJsonArray()) {
            problems.accept("a presets file is an array of presets");
            return ImmutableList.of();
        }

        final List<ConfigPreset> presets = new ArrayList<>();
        for (final JsonElement element : tree.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                problems.accept("a preset is an object, not " + element);
                continue;
            }
            final JsonObject object = element.getAsJsonObject();
            final String id = string(object, "id");
            if (id == null || id.isEmpty() || !id.chars().allMatch(ConfigPreset::isIdCharacter)) {
                problems.accept("a preset needs an id of letters, digits and _: " + object);
                continue;
            }
            String group = string(object, "group");
            if (group == null)
                group = FEATURES;
            if (group.isEmpty() || !group.chars().allMatch(ConfigPreset::isIdCharacter)) {
                problems.accept("preset '" + id + "' needs a group of letters, digits and _: " + group);
                continue;
            }
            final JsonElement hiddenElement = object.get("hidden");
            final boolean hidden = hiddenElement != null && hiddenElement.isJsonPrimitive()
                    && hiddenElement.getAsJsonPrimitive().isBoolean() && hiddenElement.getAsBoolean();
            final Map<String, JsonElement> values = new LinkedHashMap<>();
            final JsonElement valuesElement = object.get("values");
            if (valuesElement != null && valuesElement.isJsonObject()) {
                for (final Map.Entry<String, JsonElement> entry : valuesElement.getAsJsonObject().entrySet())
                    values.put(entry.getKey(), entry.getValue());
            } else if (!hidden) {
                problems.accept("preset '" + id + "' needs an object of values");
                continue;
            }
            presets.add(new ConfigPreset(id, string(object, "name"), string(object, "description"), group, hidden, values));
        }
        return presets;
    }

    private static boolean isIdCharacter(int c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    @Nullable
    private static String string(@Nonnull JsonObject object, @Nonnull String member) {
        final JsonElement element = object.get(member);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    /**
     * The presets from several files, read in order: each file's presets go after those already seen, except that one
     * with an id already seen takes its place, and a hidden one removes it.
     */
    @Nonnull
    public static List<ConfigPreset> merge(@Nonnull List<List<ConfigPreset>> files) {
        final Map<String, ConfigPreset> merged = new LinkedHashMap<>();
        for (final List<ConfigPreset> file : files) {
            for (final ConfigPreset preset : file) {
                if (preset.hidden())
                    merged.remove(preset.id());
                else
                    merged.put(preset.id(), preset);
            }
        }
        return ImmutableList.copyOf(merged.values());
    }

    /**
     * The preset with only the values it can apply to {@code config}: each value naming an option, of a type and in a
     * range it can have, that doesn't need a restart and that {@code allowed} accepts by its path. Each value left out
     * is described to {@code problems}.
     */
    @Nonnull
    public ConfigPreset validated(@Nonnull Configuration config, @Nonnull Predicate<String> allowed,
                                  @Nonnull Consumer<String> problems) {
        final Map<String, JsonElement> kept = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> entry : this.values.entrySet()) {
            final String problem = problem(config, allowed, entry.getKey(), entry.getValue());
            if (problem == null)
                kept.put(entry.getKey(), entry.getValue());
            else
                problems.accept("preset '" + this.id + "', " + entry.getKey() + ": " + problem);
        }
        return new ConfigPreset(this.id, this.name, this.description, this.group, this.hidden, kept);
    }

    /**
     * What keeps a value from being applied at a path, or null if nothing does
     */
    @Nullable
    private static String problem(@Nonnull Configuration config, @Nonnull Predicate<String> allowed,
                                  @Nonnull String path, @Nonnull JsonElement written) {
        final OptionPaths.Resolved target = OptionPaths.find(config, path);
        if (target == null)
            return "no such option";
        final String value = convert(target.property, written);
        if (value == null)
            return written + " isn't a value it can have";
        if (!clamp(target.property, value).equals(value))
            return written + " is outside its range";
        if (target.needsRestart)
            return "it needs a restart";
        if (!allowed.test(path))
            return "presets can't change it";
        return null;
    }

    /**
     * The groups of some presets, in the order the presets first name them: a row of buttons each
     */
    @Nonnull
    public static List<String> groups(@Nonnull Collection<ConfigPreset> presets) {
        final List<String> groups = new ArrayList<>();
        for (final ConfigPreset preset : presets)
            if (!groups.contains(preset.group()))
                groups.add(preset.group());
        return groups;
    }

    /**
     * The translation key of a group's name; its description is this key with ".tooltip"
     */
    @Nonnull
    public static String groupLanguageKey(@Nonnull String group) {
        return TRANSLATION_ROOT + ".presets.group." + group;
    }

    /**
     * What to call a group: its translation, or its name
     *
     * @param translate a translation key's text, or null where there is none
     */
    @Nonnull
    public static String displayGroup(@Nonnull String group, @Nonnull Function<String, String> translate) {
        final String text = translate.apply(groupLanguageKey(group));
        return text != null ? text : group;
    }

    /**
     * The translation key of the preset's name; its description is this key with ".tooltip"
     */
    @Nonnull
    public String languageKey() {
        return TRANSLATION_ROOT + ".preset." + this.id;
    }

    /**
     * What to call the preset: its own name, its translation, or its id
     *
     * @param translate a translation key's text, or null where there is none
     */
    @Nonnull
    public String displayName(@Nonnull Function<String, String> translate) {
        if (this.name != null)
            return this.name;
        final String text = translate.apply(this.languageKey());
        return text != null ? text : this.id;
    }

    /**
     * What the preset does: its own description, its translation, or nothing
     *
     * @param translate a translation key's text, or null where there is none
     */
    @Nonnull
    public String displayDescription(@Nonnull Function<String, String> translate) {
        if (this.description != null)
            return this.description;
        final String text = translate.apply(this.languageKey() + ".tooltip");
        return text != null ? text : "";
    }

    /**
     * Sets the values the preset lists in {@code config}, without saving it or bringing ModOptions in step. A value
     * that doesn't fit its option (no such option, the wrong type, an unknown choice) is left out, and one outside its
     * option's range is limited to it; either is described in the result.
     *
     * @return a description of each value that was left out or limited, empty if every value applied as listed
     */
    @Nonnull
    public List<String> apply(@Nonnull Configuration config) {
        final List<String> problems = new ArrayList<>();
        for (final Map.Entry<String, JsonElement> entry : this.values.entrySet()) {
            final String path = entry.getKey();
            final OptionPaths.Resolved target = OptionPaths.find(config, path);
            if (target == null) {
                problems.add(path + ": no such option");
                continue;
            }
            final String value = convert(target.property, entry.getValue());
            if (value == null) {
                problems.add(path + ": " + entry.getValue() + " isn't a value it can have");
                continue;
            }
            final String limited = clamp(target.property, value);
            if (target.property.isList())
                target.property.set(names(limited));
            else
                target.property.set(limited);
            if (!limited.equals(value))
                problems.add(path + ": " + entry.getValue() + " is outside its range");
        }
        return problems;
    }

    /**
     * A preset of the same options at the values {@code config} has for them now: applying it puts them back. A path
     * naming no option is left out.
     */
    @Nonnull
    public ConfigPreset current(@Nonnull Configuration config) {
        final Map<String, JsonElement> now = new LinkedHashMap<>();
        for (final String path : this.values.keySet()) {
            final OptionPaths.Resolved target = OptionPaths.find(config, path);
            if (target == null)
                continue;
            final Property property = target.property;
            if (property.isList()) {
                final JsonArray array = new JsonArray();
                for (final String name : property.getStringList())
                    array.add(name);
                now.put(path, array);
                continue;
            }
            switch (property.getType()) {
            case BOOLEAN:
                now.put(path, new JsonPrimitive(property.getBoolean()));
                break;
            case INTEGER:
                now.put(path, new JsonPrimitive(property.getInt()));
                break;
            case DOUBLE:
                now.put(path, new JsonPrimitive(property.getDouble()));
                break;
            default:
                now.put(path, new JsonPrimitive(property.getString()));
            }
        }
        return new ConfigPreset(this.id, this.name, this.description, this.group, false, now);
    }

    /**
     * A value the preset would change. A class, not the 26.x line's record.
     */
    public static final class Change {
        // The option's path, and where it is
        public final String path;
        public final OptionPaths.Resolved option;
        // Its value now, and the value the preset gives it (limited to its range), as Forge keeps them
        public final String from;
        public final String to;

        Change(@Nonnull String path, @Nonnull OptionPaths.Resolved option, @Nonnull String from, @Nonnull String to) {
            this.path = path;
            this.option = option;
            this.from = from;
            this.to = to;
        }
    }

    /**
     * What applying the preset to {@code config} would change, in the order the preset lists them: values that already
     * match, and those {@link #apply} would leave out, aren't included.
     */
    @Nonnull
    public List<Change> changes(@Nonnull Configuration config) {
        final List<Change> changes = new ArrayList<>();
        for (final Map.Entry<String, JsonElement> entry : this.values.entrySet()) {
            final OptionPaths.Resolved target = OptionPaths.find(config, entry.getKey());
            final String value = target == null ? null : convert(target.property, entry.getValue());
            if (value == null)
                continue;
            final String from = target.property.isList() ? joined(target.property.getStringList())
                    : target.property.getString();
            final String to = clamp(target.property, value);
            if (target.property.isList() ? !sameNames(from, to) : !same(target.property, from, to))
                changes.add(new Change(entry.getKey(), target, from, to));
        }
        return changes;
    }

    // Whether two values are the same for the option: as numbers for numbers ("40" and "40.0"), else as text
    private static boolean same(@Nonnull Property property, @Nonnull String a, @Nonnull String b) {
        try {
            switch (property.getType()) {
            case INTEGER:
                return Integer.parseInt(a.trim()) == Integer.parseInt(b.trim());
            case DOUBLE:
                return Double.parseDouble(a.trim()) == Double.parseDouble(b.trim());
            case BOOLEAN:
                return Boolean.parseBoolean(a.trim()) == Boolean.parseBoolean(b.trim());
            default:
                return a.equals(b);
            }
        } catch (final NumberFormatException e) {
            return a.equals(b);
        }
    }

    /**
     * A value from the file as Forge keeps the option's value, as text, or null if it isn't one the option can have: a
     * boolean for a switch, a whole number for an integer, a number for a decimal, and for text either text or, where
     * the option has a list of choices (an enum's), one of them, whatever its case
     */
    @Nullable
    static String convert(@Nonnull Property property, @Nonnull JsonElement value) {
        if (property.isList())
            return list(value);
        if (!value.isJsonPrimitive())
            return null;
        final JsonPrimitive primitive = value.getAsJsonPrimitive();
        switch (property.getType()) {
        case BOOLEAN:
            return primitive.isBoolean() ? Boolean.toString(primitive.getAsBoolean()) : null;
        case INTEGER: {
            if (!primitive.isNumber())
                return null;
            final double number = primitive.getAsDouble();
            return number == Math.rint(number) && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE
                    ? Integer.toString((int) number) : null;
        }
        case DOUBLE:
            return primitive.isNumber() ? Double.toString(primitive.getAsDouble()) : null;
        case STRING: {
            if (!primitive.isString())
                return null;
            final String text = primitive.getAsString();
            final String[] choices = property.getValidValues();
            if (choices == null || choices.length == 0)
                return text;
            for (final String choice : choices)
                if (choice.toLowerCase(Locale.ROOT).equals(text.toLowerCase(Locale.ROOT)))
                    return choice;
            return null;
        }
        default:
            return null;
        }
    }

    /**
     * A list of names (the 26.x line's StringListValue: {@code compatibility.useOursAnyway}), the whole list, as text
     * kept for {@link #apply}: the names tidied (trimmed, in lower case, blanks and repeats dropped) and joined with
     * commas, which no name has. Null if it isn't an array of text.
     */
    @Nullable
    private static String list(@Nonnull JsonElement value) {
        if (!value.isJsonArray())
            return null;
        final List<String> names = new ArrayList<>();
        for (final JsonElement element : value.getAsJsonArray()) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
                return null;
            final String name = element.getAsString().trim().toLowerCase(Locale.ROOT);
            if (!name.isEmpty() && !name.contains(",") && !names.contains(name))
                names.add(name);
        }
        return String.join(",", names);
    }

    // A list's names as list() keeps them, and back
    @Nonnull
    private static String joined(@Nonnull String[] names) {
        return String.join(",", names);
    }

    /**
     * Whether two lists of names hold the same names, tidied as {@link #list} tidies them, in any order: the config's
     * list as written ("Beach_Waves", a space after a comma, another order) counted as a change to the same names
     */
    static boolean sameNames(@Nonnull String a, @Nonnull String b) {
        return tidied(a).equals(tidied(b));
    }

    @Nonnull
    private static java.util.Set<String> tidied(@Nonnull String joined) {
        final java.util.Set<String> names = new java.util.HashSet<>();
        for (final String name : joined.split(",")) {
            final String n = name.trim().toLowerCase(Locale.ROOT);
            if (!n.isEmpty())
                names.add(n);
        }
        return names;
    }

    @Nonnull
    private static String[] names(@Nonnull String joined) {
        return joined.isEmpty() ? new String[0] : joined.split(",");
    }

    /**
     * A value limited to the option's range, as text: unchanged for an option without one
     */
    @Nonnull
    static String clamp(@Nonnull Property property, @Nonnull String value) {
        try {
            switch (property.getType()) {
            case INTEGER: {
                int v = Integer.parseInt(value);
                v = Math.max(v, Integer.parseInt(property.getMinValue()));
                v = Math.min(v, Integer.parseInt(property.getMaxValue()));
                return Integer.toString(v);
            }
            case DOUBLE: {
                double v = Double.parseDouble(value);
                v = Math.max(v, Double.parseDouble(property.getMinValue()));
                v = Math.min(v, Double.parseDouble(property.getMaxValue()));
                return v == Double.parseDouble(value) ? value : Double.toString(v);
            }
            default:
                return value;
            }
        } catch (final NumberFormatException | NullPointerException e) {
            return value;
        }
    }
}
