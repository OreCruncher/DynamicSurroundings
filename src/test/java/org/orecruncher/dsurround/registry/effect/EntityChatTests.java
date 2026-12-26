// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What mobs say (dsconfigs/entity_chat.json): the files read and merged, a line picked by weight, and the shipped
 * file against the language files.
 */
class EntityChatTests {

    private static final Path MOD_FILE = ShippedConfigs.ASSETS.resolve("dsurround/dsconfigs/" + EntityChat.FILE_NAME);
    private static final Path LANG = ShippedConfigs.ASSETS.resolve("dsurround/lang");

    // Lenient, as the game reads config files (its // comments)
    private static JsonElement parse(Reader reader) {
        JsonReader json = new JsonReader(reader);
        json.setLenient(true);
        return new JsonParser().parse(json);
    }

    private static EntityChat.Source modFile() throws IOException {
        try (Reader reader = Files.newBufferedReader(MOD_FILE, StandardCharsets.UTF_8)) {
            return new EntityChat.Source("dsurround", parse(reader));
        }
    }

    private static EntityChat.Source file(String namespace, String json) {
        return new EntityChat.Source(namespace, parse(new StringReader(json)));
    }

    private static EntityChat load(List<String> problems, EntityChat.Source... files) {
        return EntityChat.load(Arrays.asList(files), problems::add);
    }

    /**
     * A language file's keys and texts
     */
    private static Map<String, String> lang(String name) throws IOException {
        Map<String, String> result = new HashMap<>();
        for (String line : Files.readAllLines(LANG.resolve(name + ".lang"), StandardCharsets.UTF_8)) {
            int equals = line.indexOf('=');
            if (!line.startsWith("#") && equals > 0)
                result.put(line.substring(0, equals), line.substring(equals + 1));
        }
        return result;
    }

    @Test
    void theShippedFileLoadsWithoutProblems() throws IOException {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems, modFile());
        assertEquals(Collections.emptyList(), problems);
        assertEquals(new HashSet<>(Arrays.asList("#dsurround:villagers", "#dsurround:zombies", "#dsurround:skeletons",
                "minecraft:witch", "minecraft:squid")), chat.chatters().keySet());
        EntityChat.Chatter villager = chat.chatterFor("#dsurround:villagers");
        assertNotNull(villager);
        assertEquals(66, villager.texts().size());
        assertNotNull(villager.flee());
        assertEquals(250, villager.flee().interval());
        assertEquals(20, villager.flee().texts().size());
        EntityChat.Chatter squid = chat.chatterFor("minecraft:squid");
        assertNotNull(squid);
        assertEquals(600, squid.interval());
        assertEquals(20, squid.splash());
        assertTrue(squid.texts().isEmpty());
    }

    @Test
    void everyShippedLineIsInEnglishAndReadsThroughTheGamesFormat() throws IOException {
        Map<String, String> english = lang("en_us");
        List<String> problems = new ArrayList<>();
        Set<String> named = new HashSet<>();
        for (EntityChat.Chatter chatter : load(new ArrayList<>(), modFile()).chatters().values()) {
            List<String> texts = new ArrayList<>(chatter.texts());
            if (chatter.flee() != null)
                texts.addAll(chatter.flee().texts());
            for (String key : texts) {
                named.add(key);
                String text = english.get(key);
                if (!key.startsWith("dsurround.chat."))
                    problems.add(key + ": not a dsurround.chat. key");
                else if (text == null)
                    problems.add(key + ": not in en_us.lang");
                else if (text.contains("%"))
                    // I18n.format runs String.format over the text
                    problems.add(key + ": has a %, which the game's I18n.format reads as a format");
            }
        }
        // And every chat line in the language file is one the file names
        for (String key : english.keySet())
            if (key.startsWith("dsurround.chat.") && !named.contains(key))
                problems.add(key + ": in en_us.lang, but entity_chat.json doesn't name it");
        assertEquals(Collections.emptyList(), problems);
    }

    @Test
    void translationsHaveOnlyEnglishsChatKeys() throws IOException {
        Set<String> english = lang("en_us").keySet();
        List<String> problems = new ArrayList<>();
        for (String language : Arrays.asList("ru_ru", "de_de"))
            for (Map.Entry<String, String> entry : lang(language).entrySet())
                if (entry.getKey().startsWith("dsurround.chat.") && !english.contains(entry.getKey()))
                    problems.add(language + ": " + entry.getKey());
        assertEquals(Collections.emptyList(), problems);
    }

    @Test
    void aLaterFileAddsLinesReplacesWeightsAndTiming() throws IOException {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems,
                file("apack", "{\"#dsurround:villagers\": {\"interval\": 100, \"lines\": [[\"Hello there.\", 7],"
                        + " [\"dsurround.chat.villager.gazebo\", 50], [\"dsurround.chat.villager.yeah\", 0]]}}"),
                modFile());
        assertEquals(Collections.emptyList(), problems);
        EntityChat.Chatter villager = chat.chatterFor("#dsurround:villagers");
        assertNotNull(villager);
        assertEquals(100, villager.interval());
        assertEquals(EntityChat.DEFAULT_RANDOM, villager.random());
        assertEquals(7, villager.weightOf("Hello there."));
        assertEquals(50, villager.weightOf("dsurround.chat.villager.gazebo"));
        assertFalse(villager.texts().contains("dsurround.chat.villager.yeah"));
        assertEquals(66, villager.texts().size());
        // Its flee is left as it was
        assertNotNull(villager.flee());
        assertEquals(20, villager.flee().texts().size());
    }

    @Test
    void clearLinesStartsTheMobOver() throws IOException {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems, modFile(),
                file("apack", "{\"squid\": {\"lines\": [[\"Blub.\", 1]], \"clearLines\": true},"
                        + " \"zombie\": {\"clearLines\": true}}"));
        assertEquals(Collections.emptyList(), problems);
        EntityChat.Chatter squid = chat.chatterFor("minecraft:squid");
        assertNotNull(squid);
        assertEquals(Collections.singletonList("Blub."), squid.texts());
        assertEquals(0, squid.splash());
        // A mob left with nothing to say isn't there at all
        assertNull(chat.chatterFor("minecraft:zombie"));
    }

    @Test
    void aModsMobIsKeyedByItsWholeId() {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems, file("somemod", "{\"somemod:zombie\": {\"lines\": [[\"Mod brains.\", 1]]}}"));
        assertEquals(Collections.emptyList(), problems);
        assertNotNull(chat.chatterFor("somemod:zombie"));
        assertNull(chat.chatterFor("minecraft:zombie"));
        assertEquals("minecraft:zombie_villager", EntityChat.entityId("Zombie_Villager"));
        assertNull(EntityChat.entityId("not an id"));
    }

    @Test
    void mistakesAreNamedAndCostOnlyThemselves() {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems, file("apack", "{"
                + "\"minecraft:zombie\": {\"interval\": 0, \"random\": 2.5, \"splash\": -1, \"talks\": true,"
                + "  \"lines\": [[\"Fine.\", 3], [\"No weight.\"], [\"Bad weight.\", \"ten\"], [\"\", 1], [12, 1]],"
                + "  \"flee\": {}},"
                + "\"minecraft:villager\": {\"flee\": {\"flee\": {}, \"lines\": [[\"Eek!\", 1]]}},"
                + "\"Not An Id!\": {},"
                + "\"minecraft:witch\": [\"Cackle.\"]"
                + "}"), file("other", "[1, 2]"));
        EntityChat.Chatter zombie = chat.chatterFor("minecraft:zombie");
        assertNotNull(zombie);
        assertEquals(Collections.singletonList("Fine."), zombie.texts());
        assertEquals(EntityChat.DEFAULT_INTERVAL, zombie.interval());
        assertEquals(EntityChat.DEFAULT_RANDOM, zombie.random());
        assertNull(zombie.flee(), "an empty flee says nothing");
        EntityChat.Chatter villager = chat.chatterFor("minecraft:villager");
        assertNotNull(villager);
        assertFalse(villager.speaks(), "only what it says fleeing");
        assertNull(villager.pick(new Random(1)));
        assertNotNull(villager.flee());
        assertTrue(villager.flee().speaks());
        assertEquals(Arrays.asList(
                "[apack] entity_chat.json: minecraft:zombie: 'interval' is not a whole number of ticks from 1 to 240000",
                "[apack] entity_chat.json: minecraft:zombie: 'random' is not a whole number of ticks from 1 to 240000",
                "[apack] entity_chat.json: minecraft:zombie: 'splash' is not a whole weight from 0 to 10000",
                "[apack] entity_chat.json: minecraft:zombie: unknown key 'talks' (interval, random, lines, splash, clearLines, flee)",
                "[apack] entity_chat.json: minecraft:zombie: line 2 is not [text, weight]",
                "[apack] entity_chat.json: minecraft:zombie: line 3 ('Bad weight.') needs a whole weight from 0 to 10000",
                "[apack] entity_chat.json: minecraft:zombie: line 4 has no text",
                "[apack] entity_chat.json: minecraft:zombie: line 5 is not [text, weight]",
                "[apack] entity_chat.json: minecraft:villager flee: unknown key 'flee' (fleeing has no flee of its own)",
                "[apack] entity_chat.json: 'Not An Id!' is not an entity id or #tag",
                "[apack] entity_chat.json: minecraft:witch is not an object",
                "[other] entity_chat.json: not an object of mobs"), problems);
    }

    @Test
    void linesArePickedByWeightAndSplashesTakeTheirShare() {
        EntityChat chat = load(new ArrayList<>(),
                file("apack", "{\"squid\": {\"splash\": 1, \"lines\": [[\"rare\", 1], [\"common\", 8]]}}"));
        EntityChat.Chatter squid = chat.chatterFor("minecraft:squid");
        assertNotNull(squid);
        Map<String, Integer> counts = new HashMap<>();
        Random random = new Random(42);
        for (int i = 0; i < 10000; i++)
            counts.merge(String.valueOf(squid.pick(random)), 1, Integer::sum);
        // 1:8:1 out of 10, within a few percent
        assertEquals(1000, counts.get("rare"), 150);
        assertEquals(8000, counts.get("common"), 250);
        assertEquals(1000, counts.get("null"), 150);
        for (int i = 0; i < 100; i++) {
            int ticks = squid.nextInterval(random);
            assertTrue(ticks >= EntityChat.DEFAULT_INTERVAL && ticks < EntityChat.DEFAULT_INTERVAL + EntityChat.DEFAULT_RANDOM);
        }
    }

    @Test
    void aFamilySpeaksThroughItsTagAndAMobsOwnIdWins() {
        List<String> problems = new ArrayList<>();
        EntityChat chat = load(problems, file("dsurround", "{"
                + "\"#zombies\": {\"lines\": [[\"Brains.\", 1]]},"
                + "\"minecraft:husk\": {\"lines\": [[\"Sand.\", 1]]},"
                + "\"#Undead\": {\"lines\": [[\"Boo.\", 1]]},"
                + "\"#not a tag\": {}}"));
        assertEquals(Collections.singletonList("[dsurround] entity_chat.json: '#not a tag' is not an entity id or #tag"),
                problems);
        assertTrue(chat.chatters().containsKey("#dsurround:zombies"));
        assertTrue(chat.chatters().containsKey("#dsurround:undead"));

        Set<String> zombieTags = new HashSet<>(Arrays.asList("dsurround:zombies", "dsurround:undead"));
        List<List<String>> several = new ArrayList<>();
        // A zombie villager: in both tags, no entry of its own: the first tag's lines, and told of both
        EntityChat.Chatter villager = chat.chatterFor("minecraft:zombie_villager", zombieTags::contains, several::add);
        assertEquals(Collections.singletonList("Brains."), villager.texts());
        assertEquals(Collections.singletonList(Arrays.asList("dsurround:zombies", "dsurround:undead")), several);
        // A husk: its own
        assertEquals(Collections.singletonList("Sand."),
                chat.chatterFor("minecraft:husk", zombieTags::contains, s -> fail("own id")).texts());
        // In no tag, no entry: silent
        assertNull(chat.chatterFor("minecraft:pig", t -> false, s -> fail("none")));
    }
}
