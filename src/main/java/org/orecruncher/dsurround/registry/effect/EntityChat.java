// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.effect;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * What mobs say in speech bubbles (Entity Chat), from every dsconfigs/entity_chat.json (the mod's own first, then
 * the other namespaces', resource packs' and the config folder's configs/(namespace)/). A file:
 * <pre>
 * {
 *   "minecraft:villager": {
 *     "interval": 400, "random": 1200,
 *     "lines": [["dsurround.chat.villager.gazebo", 10], ["Plain text works too.", 5]],
 *     "flee": { "interval": 250, "random": 200, "lines": [["dsurround.chat.villager_flee.help", 20]] }
 *   },
 *   "minecraft:squid": { "interval": 600, "splash": 20 }
 * }
 * </pre>
 * A mob is keyed by its entity id ({@code minecraft:} when it names no namespace), or a family of them by an entity
 * tag, {@code "#dsurround:zombies"} ({@code dsurround:} when it names none): a mob takes its own id's entry, or else
 * the first tag's it is in, in file order. It speaks every {@code interval}
 * ticks plus up to {@code random} more, a line picked by weight: its text a key in the language files, or the text
 * itself. {@code splash} is the weight of one of the game's title screen splash texts. {@code flee} is what a
 * villager says running from a threat, in the same shape. A later file adds its lines to a mob's (a line given again
 * replaces its weight, weight 0 takes it out) and replaces the timing it gives; {@code "clearLines": true} drops the
 * lines and splash before it. An entity id's entry with timing and no lines times what the mob says from its tag.
 * Keys starting with an underscore are comments.
 */
public final class EntityChat {

    public static final String FILE_NAME = "entity_chat.json";

    public static final int DEFAULT_INTERVAL = 400;
    public static final int DEFAULT_RANDOM = 1200;

    static final int MAX_TICKS = 24000 * 10;
    static final int MAX_WEIGHT = 10000;

    private static final Pattern ENTITY_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public static final EntityChat NONE = new EntityChat(Collections.emptyMap());

    /**
     * A file's contents, with the namespace it is under
     */
    public static final class Source {
        final String namespace;
        @Nullable
        final JsonElement content;

        public Source(@Nonnull String namespace, @Nullable JsonElement content) {
            this.namespace = namespace;
            this.content = content;
        }
    }

    /**
     * What one mob says, and how often
     */
    public static final class Chatter {
        private final int interval;
        private final int random;
        private final List<String> texts;
        private final int[] weights;
        private final int splash;
        private final int total;
        @Nullable
        private final Chatter flee;

        Chatter(int interval, int random, List<String> texts, int[] weights, int splash, @Nullable Chatter flee) {
            this.interval = interval;
            this.random = random;
            this.texts = texts;
            this.weights = weights;
            this.splash = splash;
            int sum = splash;
            for (int weight : weights)
                sum += weight;
            this.total = sum;
            this.flee = flee;
        }

        public int interval() {
            return this.interval;
        }

        public int random() {
            return this.random;
        }

        /**
         * The lines' texts (language keys or the text itself), in order
         */
        public List<String> texts() {
            return this.texts;
        }

        public int weightOf(@Nonnull String text) {
            final int index = this.texts.indexOf(text);
            return index < 0 ? 0 : this.weights[index];
        }

        public int splash() {
            return this.splash;
        }

        /**
         * What a villager says running from a threat, if anything
         */
        @Nullable
        public Chatter flee() {
            return this.flee;
        }

        /**
         * Whether it has anything to say (a villager may have only what it says fleeing)
         */
        public boolean speaks() {
            return this.total > 0;
        }

        /**
         * Ticks until the next line
         */
        public int nextInterval(@Nonnull Random random) {
            return this.interval + random.nextInt(this.random);
        }

        /**
         * A line by weight: its text (a language key or the text itself), or null for one of the game's splash texts
         * (or when it {@link #speaks() says nothing})
         */
        @Nullable
        public String pick(@Nonnull Random random) {
            if (this.total <= 0)
                return null;
            int roll = random.nextInt(this.total);
            for (int i = 0; i < this.weights.length; i++) {
                roll -= this.weights[i];
                if (roll < 0)
                    return this.texts.get(i);
            }
            return null;
        }

        /**
         * The same lines at a mob's own timing, where it gives one (its flee's too)
         */
        Chatter retimed(@Nonnull Timing timing) {
            final Chatter fleeing = this.flee == null || timing.flee == null ? this.flee : this.flee.retimed(timing.flee);
            return new Chatter(timing.interval == null ? this.interval : timing.interval,
                    timing.random == null ? this.random : timing.random, this.texts, this.weights, this.splash, fleeing);
        }
    }

    /**
     * An entity id's entry that gives timing and no lines: the mob speaks its tag's lines at that timing. RLMixins'
     * Chat Bubble Config times mobs whose lines it leaves to ours (a timer with no lines), and ours are keyed by tags
     */
    static final class Timing {
        @Nullable
        final Integer interval;
        @Nullable
        final Integer random;
        @Nullable
        final Timing flee;

        Timing(@Nullable Integer interval, @Nullable Integer random, @Nullable Timing flee) {
            this.interval = interval;
            this.random = random;
            this.flee = flee;
        }
    }

    private final Map<String, Chatter> chatters;
    private final Map<String, Timing> timings;

    EntityChat(Map<String, Chatter> chatters) {
        this(chatters, Collections.emptyMap());
    }

    EntityChat(Map<String, Chatter> chatters, Map<String, Timing> timings) {
        this.chatters = chatters;
        this.timings = timings;
    }

    /**
     * The mobs that speak, by entity id
     */
    public Map<String, Chatter> chatters() {
        return this.chatters;
    }

    /**
     * What a mob says, by its entity id alone, or null when it says nothing
     */
    @Nullable
    public Chatter chatterFor(@Nullable String entityId) {
        return entityId == null ? null : this.chatters.get(entityId);
    }

    /**
     * What a mob says: its entity id's entry, or else the first entity tag's it is in (file order), at its id's own
     * timing where an entry gives only that, or null when it says nothing
     *
     * @param inTag   whether the mob is in a tag, by the tag's name ({@code dsurround:zombies})
     * @param several told of every tag the mob is in that has lines, when there is more than one
     */
    @Nullable
    public Chatter chatterFor(@Nullable String entityId, @Nonnull Predicate<String> inTag,
            @Nonnull Consumer<List<String>> several) {
        final Chatter own = chatterFor(entityId);
        if (own != null)
            return own;
        Chatter found = null;
        final List<String> tags = new ArrayList<>(1);
        for (Map.Entry<String, Chatter> entry : this.chatters.entrySet()) {
            final String key = entry.getKey();
            if (key.charAt(0) == '#' && inTag.test(key.substring(1))) {
                if (found == null)
                    found = entry.getValue();
                tags.add(key.substring(1));
            }
        }
        if (tags.size() > 1)
            several.accept(tags);
        final Timing timing = found == null || entityId == null ? null : this.timings.get(entityId);
        return timing == null ? found : found.retimed(timing);
    }

    /**
     * A mob's entry as the files build it up
     */
    private static final class Draft {
        Integer interval;
        Integer random;
        final LinkedHashMap<String, Integer> lines = new LinkedHashMap<>();
        int splash;
        Draft flee;

        @Nullable
        Chatter build() {
            final List<String> texts = new ArrayList<>();
            final List<Integer> weights = new ArrayList<>();
            for (Map.Entry<String, Integer> line : this.lines.entrySet()) {
                if (line.getValue() > 0) {
                    texts.add(line.getKey());
                    weights.add(line.getValue());
                }
            }
            final Chatter fleeing = this.flee == null ? null : this.flee.build();
            if (texts.isEmpty() && this.splash <= 0 && fleeing == null)
                return null;
            final int[] weightArray = new int[weights.size()];
            for (int i = 0; i < weightArray.length; i++)
                weightArray[i] = weights.get(i);
            return new Chatter(this.interval == null ? DEFAULT_INTERVAL : this.interval,
                    this.random == null ? DEFAULT_RANDOM : this.random,
                    Collections.unmodifiableList(texts), weightArray, Math.max(0, this.splash), fleeing);
        }

        /**
         * The timing it gives, or null when it gives none
         */
        @Nullable
        Timing timing() {
            final Timing fleeing = this.flee == null ? null : this.flee.timing();
            if (this.interval == null && this.random == null && fleeing == null)
                return null;
            return new Timing(this.interval, this.random, fleeing);
        }
    }

    /**
     * The files merged: each problem is described to {@code problems}, naming the namespace whose file it is in
     */
    @Nonnull
    public static EntityChat load(@Nonnull Collection<Source> files, @Nonnull Consumer<String> problems) {
        // Files in our namespace first, so the others can add to and replace ours
        final List<Source> ordered = new ArrayList<>(files);
        ordered.sort(Comparator.comparing(file -> !file.namespace.equals("dsurround")));

        final Map<String, Draft> drafts = new LinkedHashMap<>();
        for (Source file : ordered) {
            final String source = "[" + file.namespace + "] " + FILE_NAME;
            if (!(file.content instanceof JsonObject)) {
                problems.accept(source + ": not an object of mobs");
                continue;
            }
            for (Map.Entry<String, JsonElement> entry : ((JsonObject) file.content).entrySet()) {
                final String key = entry.getKey();
                if (key.startsWith("_"))
                    continue;
                final String id = key.trim().startsWith("#") ? tagKey(key) : entityId(key);
                if (id == null) {
                    problems.accept(String.format("%s: '%s' is not an entity id or #tag", source, key));
                    continue;
                }
                final String where = String.format("%s: %s", source, id);
                if (!(entry.getValue() instanceof JsonObject)) {
                    problems.accept(where + " is not an object");
                    continue;
                }
                final Draft draft = drafts.computeIfAbsent(id, k -> new Draft());
                apply(draft, (JsonObject) entry.getValue(), where, true, problems);
            }
        }

        final Map<String, Chatter> chatters = new LinkedHashMap<>();
        final Map<String, Timing> timings = new HashMap<>();
        for (Map.Entry<String, Draft> entry : drafts.entrySet()) {
            final Chatter chatter = entry.getValue().build();
            if (chatter != null) {
                chatters.put(entry.getKey(), chatter);
            } else if (entry.getKey().charAt(0) != '#') {
                final Timing timing = entry.getValue().timing();
                if (timing != null)
                    timings.put(entry.getKey(), timing);
            }
        }
        return new EntityChat(Collections.unmodifiableMap(chatters), timings);
    }

    /**
     * An entity id as the game has it, or null if the key can't be one
     */
    @Nullable
    static String entityId(@Nonnull String key) {
        String id = key.trim().toLowerCase(Locale.ROOT);
        if (id.indexOf(':') < 0)
            id = "minecraft:" + id;
        return ENTITY_ID.matcher(id).matches() ? id : null;
    }

    /**
     * An entity tag key as kept, {@code #dsurround:zombies}, or null if it can't be one
     */
    @Nullable
    static String tagKey(@Nonnull String key) {
        String name = key.trim().substring(1).trim().toLowerCase(Locale.ROOT);
        if (name.indexOf(':') < 0)
            name = "dsurround:" + name;
        return ENTITY_ID.matcher(name).matches() ? "#" + name : null;
    }

    private static void apply(Draft draft, JsonObject object, String where, boolean mayFlee, Consumer<String> problems) {
        // Before the lines, wherever in the object it is
        final JsonElement clear = object.get("clearLines");
        if (clear != null) {
            if (clear.isJsonPrimitive() && clear.getAsJsonPrimitive().isBoolean()) {
                if (clear.getAsBoolean()) {
                    draft.lines.clear();
                    draft.splash = 0;
                }
            } else {
                problems.accept(where + ": 'clearLines' is not true or false");
            }
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            final String key = entry.getKey();
            final JsonElement value = entry.getValue();
            if (key.startsWith("_"))
                continue;
            switch (key) {
                case "clearLines":
                    break;
                case "interval": {
                    final Integer ticks = whole(value, 1, MAX_TICKS);
                    if (ticks == null)
                        problems.accept(String.format("%s: 'interval' is not a whole number of ticks from 1 to %d", where, MAX_TICKS));
                    else
                        draft.interval = ticks;
                    break;
                }
                case "random": {
                    final Integer ticks = whole(value, 1, MAX_TICKS);
                    if (ticks == null)
                        problems.accept(String.format("%s: 'random' is not a whole number of ticks from 1 to %d", where, MAX_TICKS));
                    else
                        draft.random = ticks;
                    break;
                }
                case "splash": {
                    final Integer weight = whole(value, 0, MAX_WEIGHT);
                    if (weight == null)
                        problems.accept(String.format("%s: 'splash' is not a whole weight from 0 to %d", where, MAX_WEIGHT));
                    else
                        draft.splash = weight;
                    break;
                }
                case "lines":
                    lines(draft, value, where, problems);
                    break;
                case "flee":
                    if (!mayFlee) {
                        problems.accept(where + ": unknown key 'flee' (fleeing has no flee of its own)");
                    } else if (!(value instanceof JsonObject)) {
                        problems.accept(where + ": 'flee' is not an object");
                    } else {
                        if (draft.flee == null)
                            draft.flee = new Draft();
                        apply(draft.flee, (JsonObject) value, where + " flee", false, problems);
                    }
                    break;
                default:
                    problems.accept(String.format("%s: unknown key '%s' (interval, random, lines, splash, clearLines%s)",
                            where, key, mayFlee ? ", flee" : ""));
            }
        }
    }

    private static void lines(Draft draft, JsonElement value, String where, Consumer<String> problems) {
        if (!(value instanceof JsonArray)) {
            problems.accept(where + ": 'lines' is not a list of [text, weight]");
            return;
        }
        final JsonArray lines = (JsonArray) value;
        for (int i = 0; i < lines.size(); i++) {
            final JsonElement line = lines.get(i);
            if (!(line instanceof JsonArray) || line.getAsJsonArray().size() != 2
                    || !line.getAsJsonArray().get(0).isJsonPrimitive()
                    || !line.getAsJsonArray().get(0).getAsJsonPrimitive().isString()) {
                problems.accept(String.format("%s: line %d is not [text, weight]", where, i + 1));
                continue;
            }
            final String text = line.getAsJsonArray().get(0).getAsString().trim();
            final Integer weight = whole(line.getAsJsonArray().get(1), 0, MAX_WEIGHT);
            if (text.isEmpty()) {
                problems.accept(String.format("%s: line %d has no text", where, i + 1));
            } else if (weight == null) {
                problems.accept(String.format("%s: line %d ('%s') needs a whole weight from 0 to %d", where, i + 1, text, MAX_WEIGHT));
            } else {
                // A line given again moves to where it is now given, with its new weight
                draft.lines.remove(text);
                draft.lines.put(text, weight);
            }
        }
    }

    @Nullable
    private static Integer whole(JsonElement value, int min, int max) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            return null;
        final double number = value.getAsDouble();
        if (number != Math.rint(number) || number < min || number > max)
            return null;
        return (int) number;
    }
}
