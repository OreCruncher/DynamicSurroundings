// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/SeasonalLeaves.java @ 0656894b4f
// 26.x not taken: 6dab5682bf its resource utilities, identifiers and tag keys: this line's config files (ConfigFiles), block entries as written elsewhere in the configs (with states) and the mod's own block tags

package org.orecruncher.dsurround.effects.seasons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The autumn colors of leaves, from every dsconfigs/seasonal_leaves.json (the mod's own first, then the other
 * namespaces', resource packs' and the config folder's configs/(namespace)/). A file:
 * <pre>
 * {
 *   "default": "oak",
 *   "palettes": {
 *     "oak": { "mix": 0.2, "colors": [["#D9A21F", 30], ["#D2691E", 35]] }
 *   },
 *   "leaves": {
 *     "minecraft:leaves[variant=oak]": "oak",
 *     "#dsurround:effects/rain_on_leaves": "oak"
 *   }
 * }
 * </pre>
 * Leaves name a palette by block, as block names are written elsewhere in the configs (with states, or
 * {@code ore:<name>}), or by one of the mod's block tags ({@code #}); tinted leaves named nowhere take the default
 * palette, and leaves in the {@code dsurround:effects/evergreen_leaves} tag never turn. A later file's palette, block
 * or tag replaces an earlier one's, and its default replaces the default; a block's own entry beats any tag, and later
 * files' tags beat earlier ones'. Keys starting with an underscore are comments. (26.x's record.)
 */
public final class SeasonalLeaves {

    public static final String FILE_NAME = "seasonal_leaves.json";

    /**
     * For when no file gives a usable default: an oak's colors
     */
    static final LeafPalette FALLBACK = new LeafPalette(new int[]{0xD9A21F, 0xD2691E, 0xB53A1E, 0x8B5A2B}, new int[]{30, 35, 10, 25}, 0.2F);

    public static final SeasonalLeaves NONE = new SeasonalLeaves(Collections.emptyMap(), Collections.emptyMap(),
            Collections.emptyList(), "");

    /**
     * A file's contents, with the namespace it is under
     */
    public static final class Source {
        final String namespace;
        @Nullable
        final JsonElement content;

        public Source(String namespace, @Nullable JsonElement content) {
            this.namespace = namespace;
            this.content = content;
        }
    }

    private final Map<String, LeafPalette> palettes;
    private final Map<String, String> blocks;
    private final List<Map.Entry<String, String>> tags;
    private final String defaultPalette;

    /**
     * @param palettes       by name
     * @param blocks         palette names by block entry
     * @param tags           palette names by tag, the first that holds a block deciding
     * @param defaultPalette the name of the palette for leaves named nowhere
     */
    public SeasonalLeaves(Map<String, LeafPalette> palettes, Map<String, String> blocks,
                          List<Map.Entry<String, String>> tags, String defaultPalette) {
        this.palettes = palettes;
        this.blocks = blocks;
        this.tags = tags;
        this.defaultPalette = defaultPalette;
    }

    public Map<String, LeafPalette> palettes() {
        return this.palettes;
    }

    public Map<String, String> blocks() {
        return this.blocks;
    }

    public String defaultPalette() {
        return this.defaultPalette;
    }

    /**
     * The palette for a block, by its entry, then the tags, then the default
     *
     * @param isBlock whether a block entry names the block
     * @param inTag   whether the block is in a tag
     */
    public LeafPalette paletteFor(Predicate<String> isBlock, Predicate<String> inTag) {
        String name = null;
        for (var entry : this.blocks.entrySet()) {
            if (isBlock.test(entry.getKey())) {
                name = entry.getValue();
                break;
            }
        }
        if (name == null) {
            for (var entry : this.tags) {
                if (inTag.test(entry.getKey())) {
                    name = entry.getValue();
                    break;
                }
            }
        }
        var palette = name == null ? null : this.palettes.get(name);
        if (palette == null)
            palette = this.palettes.get(this.defaultPalette);
        return palette == null ? FALLBACK : palette;
    }

    /**
     * The files merged: each problem is described to {@code problems}, naming the namespace whose file it is in
     *
     * @param normalizeTag a tag's name as the mod's tags have it ({@code TagResolver.normalize})
     */
    public static SeasonalLeaves load(Collection<Source> files, java.util.function.UnaryOperator<String> normalizeTag,
                                      Consumer<String> problems) {
        // Files in our namespace first, so the others can replace ours
        var ordered = new ArrayList<>(files);
        ordered.sort(Comparator.comparing(file -> !file.namespace.equals("dsurround")));

        Map<String, LeafPalette> palettes = new HashMap<>();
        Map<String, String> blocks = new LinkedHashMap<>();
        // Later files first; within a file, in its order
        List<Map.Entry<String, String>> tags = new ArrayList<>();
        String defaultPalette = "";
        for (var file : ordered) {
            var source = "[" + file.namespace + "] " + FILE_NAME;
            if (!(file.content instanceof JsonObject)) {
                problems.accept(source + ": not an object");
                continue;
            }
            var root = (JsonObject) file.content;
            var fileTags = new ArrayList<Map.Entry<String, String>>();
            for (var section : root.entrySet()) {
                var key = section.getKey();
                if (key.startsWith("_"))
                    continue;
                switch (key) {
                    case "default":
                        if (section.getValue().isJsonPrimitive() && section.getValue().getAsJsonPrimitive().isString())
                            defaultPalette = section.getValue().getAsString();
                        else
                            problems.accept(source + ": 'default' is not a palette's name");
                        break;
                    case "palettes": {
                        if (!(section.getValue() instanceof JsonObject)) {
                            problems.accept(source + ": 'palettes' is not an object of palettes");
                            break;
                        }
                        for (var entry : ((JsonObject) section.getValue()).entrySet()) {
                            if (entry.getKey().startsWith("_"))
                                continue;
                            var palette = palette(entry.getValue(), String.format("%s: palette '%s'", source, entry.getKey()), problems);
                            if (palette != null)
                                palettes.put(entry.getKey(), palette);
                        }
                        break;
                    }
                    case "leaves": {
                        if (!(section.getValue() instanceof JsonObject)) {
                            problems.accept(source + ": 'leaves' is not an object of blocks and tags");
                            break;
                        }
                        for (var entry : ((JsonObject) section.getValue()).entrySet()) {
                            var name = entry.getKey();
                            if (name.startsWith("_"))
                                continue;
                            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                                problems.accept(String.format("%s: leaves '%s' don't name a palette", source, name));
                                continue;
                            }
                            var paletteName = entry.getValue().getAsString();
                            if (name.length() < 2) {
                                problems.accept(String.format("%s: '%s' is not a block or a block tag", source, name));
                                continue;
                            }
                            if (name.startsWith("#")) {
                                fileTags.add(new AbstractMap.SimpleImmutableEntry<>(normalizeTag.apply(name.substring(1)), paletteName));
                            } else {
                                blocks.remove(name);
                                blocks.put(name, paletteName);
                            }
                        }
                        break;
                    }
                    default:
                        problems.accept(String.format("%s: unknown key '%s' (default, palettes or leaves)", source, key));
                }
            }
            // This file's tags come before those of the files before it
            tags.removeIf(earlier -> fileTags.stream().anyMatch(later -> later.getKey().equals(earlier.getKey())));
            tags.addAll(0, fileTags);
        }

        var merged = new SeasonalLeaves(Collections.unmodifiableMap(palettes), Collections.unmodifiableMap(blocks),
                Collections.unmodifiableList(tags), defaultPalette);
        for (var name : merged.namedPalettes())
            if (!palettes.containsKey(name))
                problems.accept(String.format("Leaves name palette '%s', which no file has: they take the default", name));
        if (!defaultPalette.isEmpty() && !palettes.containsKey(defaultPalette))
            problems.accept(String.format("The default palette '%s' isn't in any file", defaultPalette));
        return merged;
    }

    private List<String> namedPalettes() {
        var names = new LinkedHashMap<String, Boolean>();
        this.blocks.values().forEach(name -> names.put(name, true));
        this.tags.forEach(entry -> names.put(entry.getValue(), true));
        return new ArrayList<>(names.keySet());
    }

    @Nullable
    private static LeafPalette palette(JsonElement element, String source, Consumer<String> problems) {
        if (!(element instanceof JsonObject)) {
            problems.accept(source + " is not an object with colors");
            return null;
        }
        var object = (JsonObject) element;
        float mix = 0F;
        var mixElement = object.get("mix");
        if (mixElement != null) {
            if (!mixElement.isJsonPrimitive() || !mixElement.getAsJsonPrimitive().isNumber()
                    || !(mixElement.getAsFloat() >= 0F && mixElement.getAsFloat() <= 1F)) {
                problems.accept(source + ": 'mix' is not a number from 0 to 1");
                return null;
            }
            mix = mixElement.getAsFloat();
        }
        if (!(object.get("colors") instanceof JsonArray) || object.getAsJsonArray("colors").size() == 0) {
            problems.accept(source + ": 'colors' is not a list of [\"#RRGGBB\", weight]");
            return null;
        }
        var entries = object.getAsJsonArray("colors");
        int[] colors = new int[entries.size()];
        int[] weights = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            if (!(entries.get(i) instanceof JsonArray) || entries.get(i).getAsJsonArray().size() != 2
                    || !entries.get(i).getAsJsonArray().get(0).isJsonPrimitive()
                    || !entries.get(i).getAsJsonArray().get(1).isJsonPrimitive()
                    || !entries.get(i).getAsJsonArray().get(1).getAsJsonPrimitive().isNumber()) {
                problems.accept(String.format("%s: color %d is not [\"#RRGGBB\", weight]", source, i + 1));
                return null;
            }
            var pair = entries.get(i).getAsJsonArray();
            var color = color(pair.get(0).getAsString());
            double weight = pair.get(1).getAsDouble();
            if (color < 0 || !(weight >= 1D && weight <= 10000D) || weight != Math.rint(weight)) {
                problems.accept(String.format("%s: color %d needs #RRGGBB and a whole weight from 1 to 10000", source, i + 1));
                return null;
            }
            colors[i] = color;
            weights[i] = (int) weight;
        }
        return new LeafPalette(colors, weights, mix);
    }

    /**
     * A #RRGGBB color, or -1
     */
    static int color(String text) {
        if (text.length() != 7 || text.charAt(0) != '#')
            return -1;
        try {
            return Integer.parseInt(text.substring(1), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
