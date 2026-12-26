// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.tags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.entity.EntityList;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.effect.EntityEffectType;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The shipped entity tag files (every namespace's tags/entity_type) and entities.json "effects" lists: each tag file
 * read, each game entity id one the game has, each #tag defined, each effect word known; and that each check catches
 * a planted mistake.
 */
class EntityTagFilesTests {

    static {
        GameStandIn.setUp();
    }

    private static final String FOLDER = "dsconfigs/tags/" + TagResolver.ENTITY_TYPE + "/";

    private static String slashed(Path file) {
        return file.toString().replace(java.io.File.separatorChar, '/');
    }

    /**
     * Every shipped entity tag file's entries, by its tag's name (dsurround: and the path under tags/entity_type)
     */
    private static Map<String, List<String>> shippedTags() throws IOException {
        final Map<String, List<String>> tags = new HashMap<>();
        try (Stream<Path> files = Files.walk(ShippedConfigs.ASSETS)) {
            for (Path file : files.filter(f -> slashed(f).contains("/" + FOLDER)
                    && f.toString().endsWith(".json")).collect(Collectors.toList())) {
                final String path = slashed(file);
                final String name = path.substring(path.indexOf(FOLDER) + FOLDER.length(), path.length() - 5);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    tags.computeIfAbsent(TagResolver.normalize(name), k -> new ArrayList<>())
                            .addAll(TagResolver.parseFile(reader));
                }
            }
        }
        return tags;
    }

    private static List<String> problems(Map<String, List<String>> tags) {
        final List<String> problems = new ArrayList<>();
        tags.forEach((tag, entries) -> {
            for (String raw : entries) {
                final String entry = raw.trim();
                if (entry.startsWith("#")) {
                    if (!tags.containsKey(TagResolver.normalize(entry.substring(1))))
                        problems.add(tag + ": " + entry + " is not a tag");
                } else {
                    final String id = TagRegistry.entityId(entry);
                    if (id.startsWith("minecraft:") && !id.equals("minecraft:player")
                            && EntityList.getClass(new ResourceLocation(id)) == null)
                        problems.add(tag + ": " + entry + " is not an entity");
                }
            }
        });
        return problems;
    }

    @Test
    void theShippedEntityTagsNameRealEntitiesAndTags() throws IOException {
        final Map<String, List<String>> tags = shippedTags();
        for (String tag : EntityTags.ALL)
            if (!tag.contains("/footprints/") || tag.endsWith("/square"))
                assertTrue(tags.containsKey(tag), tag + " has no file");
        assertEquals(new ArrayList<String>(), problems(tags));
    }

    @Test
    void aMisspeltEntityOrTagIsCaught() {
        final Map<String, List<String>> tags = new HashMap<>();
        tags.put("dsurround:zombies", new ArrayList<>(java.util.Arrays.asList("minecraft:zombie", "minecraft:zombi")));
        tags.put("dsurround:effects/bow_pull", new ArrayList<>(java.util.Arrays.asList("#zombies", "#skeletons", "somemod:archer")));
        final List<String> problems = problems(tags);
        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.contains("dsurround:zombies: minecraft:zombi is not an entity"));
        assertTrue(problems.contains("dsurround:effects/bow_pull: #skeletons is not a tag"));
    }

    private static List<String> unknownEffectWords(String json) {
        final JsonReader reader = new JsonReader(new StringReader(json));
        reader.setLenient(true);
        final JsonElement root = new JsonParser().parse(reader);
        final List<String> unknown = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entity : root.getAsJsonObject().entrySet()) {
            if (entity.getKey().startsWith("_") || !entity.getValue().isJsonObject())
                continue;
            final JsonElement effects = ((JsonObject) entity.getValue()).get("effects");
            if (effects == null)
                continue;
            for (String word : effects.getAsString().split(","))
                if (!word.trim().isEmpty() && EntityEffectType.byOldName(word) == null
                        && !EntityEffectType.OLD_CHAT.equals(word.trim()))
                    unknown.add(entity.getKey() + ": " + word.trim());
        }
        return unknown;
    }

    @Test
    void everyShippedEntitiesJsonEffectIsKnown() throws IOException {
        final List<String> unknown = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ShippedConfigs.ASSETS)) {
            for (Path file : files.filter(f -> f.getFileName().toString().equals("entities.json"))
                    .collect(Collectors.toList()))
                unknown.addAll(unknownEffectWords(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
        }
        assertEquals(new ArrayList<String>(), unknown);
    }

    @Test
    void anUnknownEffectWordIsCaught() {
        assertEquals(java.util.Collections.singletonList("minecraft:zombie: breathe"),
                unknownEffectWords("{\"minecraft:zombie\": {\"effects\": \"bow,breathe,chat\"}}"));
    }
}
