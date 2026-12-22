package org.orecruncher.dsurround.registry.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Chat in the old format, as RLMixins (RLCraft's) hands it over, turned into an entity_chat.json and merged after
 * ours: the mobs it names start over, the rest keep their lines.
 */
class LegacyChatLinesTests {

    private static EntityChat merged(Map<String, String> lines, Map<String, int[]> timers, List<String> problems) {
        final JsonObject ours = new JsonParser().parse("{"
                + "\"minecraft:zombie\": {\"lines\": [[\"dsurround.chat.zombie.brains\", 25]]},"
                + "\"minecraft:villager\": {\"lines\": [[\"dsurround.chat.zombie.brains\", 25]],"
                + " \"flee\": {\"lines\": [[\"dsurround.chat.zombie.brains\", 25]]}}}").getAsJsonObject();

        final JsonObject legacy = LegacyChatLines.toSource(lines, timers, problems::add);
        final List<EntityChat.Source> sources = new ArrayList<>();
        sources.add(new EntityChat.Source("dsurround", ours));
        if (legacy != null)
            sources.add(new EntityChat.Source("rlmixins", legacy));
        return EntityChat.load(sources, problems::add);
    }

    @Test
    void rlcraftFileReplacesTheMobsItNames() {
        final Map<String, String> lines = new LinkedHashMap<>();
        lines.put("chat.villager.0", "10,I like living in Dynamic Surroundings.");
        lines.put("chat.villager.1", "15, Beet soup for dinner.  Again.");
        lines.put("chat.villager.flee.0", "20,Run away! Run away!");
        lines.put("chat.squid.0", "20,$MINECRAFT$");
        lines.put("chat.pig.1", "20,Oink.");
        final Map<String, int[]> timers = new LinkedHashMap<>();
        timers.put("villager", new int[] { 600, 1200 });
        timers.put("squid", new int[] { 12000, 24000 });
        final List<String> problems = new ArrayList<>();

        final EntityChat chat = merged(lines, timers, problems);
        assertEquals(new ArrayList<String>(), problems);

        final EntityChat.Chatter villager = chat.chatterFor("minecraft:villager");
        assertEquals(Arrays.asList("I like living in Dynamic Surroundings.", "Beet soup for dinner.  Again."),
                villager.texts());
        assertEquals(15, villager.weightOf("Beet soup for dinner.  Again."));
        assertEquals(600, villager.interval());
        assertEquals(1200, villager.random());
        assertEquals(Arrays.asList("Run away! Run away!"), villager.flee().texts());
        // No timer for the flee lines: 4.0.x's, which its villager effect set
        assertEquals(LegacyChatLines.FLEE_INTERVAL, villager.flee().interval());
        assertEquals(LegacyChatLines.FLEE_RANDOM, villager.flee().random());

        final EntityChat.Chatter squid = chat.chatterFor("minecraft:squid");
        assertEquals(20, squid.splash());
        assertTrue(squid.texts().isEmpty());
        assertEquals(12000, squid.interval());
        assertNull(squid.pick(new Random(1)), "a splash text");

        assertEquals(Arrays.asList("Oink."), chat.chatterFor("minecraft:pig").texts());
        // Not named: keeps ours
        assertEquals(Arrays.asList("dsurround.chat.zombie.brains"), chat.chatterFor("minecraft:zombie").texts());
    }

    @Test
    void fleeLinesAloneLeaveTheVillagersOtherLines() {
        final Map<String, String> lines = new LinkedHashMap<>();
        lines.put("chat.villager.flee.0", "20,Help!");
        final List<String> problems = new ArrayList<>();
        final EntityChat.Chatter villager = merged(lines, new LinkedHashMap<>(), problems)
                .chatterFor("minecraft:villager");
        assertEquals(Arrays.asList("dsurround.chat.zombie.brains"), villager.texts());
        assertEquals(Arrays.asList("Help!"), villager.flee().texts());
    }

    @Test
    void aFleeTimerTimesTheFleeLines() {
        final Map<String, String> lines = new LinkedHashMap<>();
        lines.put("chat.villager.flee.0", "20,Help!");
        final Map<String, int[]> timers = new LinkedHashMap<>();
        timers.put("villager.flee", new int[] { 100, 50 });
        final List<String> problems = new ArrayList<>();
        final EntityChat.Chatter villager = merged(lines, timers, problems).chatterFor("minecraft:villager");
        assertEquals(new ArrayList<String>(), problems);
        assertEquals(100, villager.flee().interval());
        assertEquals(50, villager.flee().random());
    }

    @Test
    void aTimerAloneRetimesTheTagsLines() {
        // Ours keyed by the family's tag, RLMixins' timer for one of them with no lines of its own
        final JsonObject ours = new JsonParser().parse("{"
                + "\"#dsurround:zombies\": {\"interval\": 400, \"random\": 1200,"
                + " \"lines\": [[\"dsurround.chat.zombie.brains\", 25]]},"
                + "\"#dsurround:villagers\": {\"lines\": [[\"a\", 1]], \"flee\": {\"interval\": 100, \"random\": 50,"
                + " \"lines\": [[\"b\", 1]]}}}").getAsJsonObject();
        final Map<String, int[]> timers = new LinkedHashMap<>();
        timers.put("zombie", new int[] { 3000, 600 });
        timers.put("villager.flee", new int[] { 20, 10 });
        final List<String> problems = new ArrayList<>();
        final JsonObject legacy = LegacyChatLines.toSource(new LinkedHashMap<>(), timers, problems::add);
        final EntityChat chat = EntityChat.load(Arrays.asList(new EntityChat.Source("dsurround", ours),
                new EntityChat.Source("rlmixins", legacy)), problems::add);
        assertEquals(new ArrayList<String>(), problems);

        final EntityChat.Chatter zombie = chat.chatterFor("minecraft:zombie", "dsurround:zombies"::equals, t -> fail());
        assertEquals(3000, zombie.interval());
        assertEquals(600, zombie.random());
        assertEquals(25, zombie.weightOf("dsurround.chat.zombie.brains"));
        // The rest of the family keeps the tag's timing
        final EntityChat.Chatter husk = chat.chatterFor("minecraft:husk", "dsurround:zombies"::equals, t -> fail());
        assertEquals(400, husk.interval());
        // A flee timer alone retimes the flee only
        final EntityChat.Chatter villager = chat.chatterFor("minecraft:villager", "dsurround:villagers"::equals,
                t -> fail());
        assertEquals(EntityChat.DEFAULT_INTERVAL, villager.interval());
        assertEquals(20, villager.flee().interval());
        assertEquals(10, villager.flee().random());
        assertEquals(1, villager.flee().weightOf("b"));
        // Nothing to retime: still nothing
        assertNull(chat.chatterFor("minecraft:zombie", t -> false, t -> fail()));
    }

    @Test
    void nothingHandedOverIsNoSource() {
        assertNull(LegacyChatLines.toSource(new LinkedHashMap<>(), new LinkedHashMap<>(), p -> fail(p)));
    }

    @Test
    void badEntriesAreNamedAndLeftOut() {
        final Map<String, String> lines = new LinkedHashMap<>();
        lines.put("villager.0", "10,No prefix");
        lines.put("chat.villager.1", "no weight");
        lines.put("chat.villager.2", "10,   ");
        lines.put("chat.villager.3", "99999999,Heavy");
        final Map<String, int[]> timers = new LinkedHashMap<>();
        timers.put("witch", new int[] { 0, 100 });
        final List<String> problems = new ArrayList<>();
        final JsonObject source = LegacyChatLines.toSource(lines, timers, problems::add);
        assertEquals(4, problems.size(), problems.toString());
        final EntityChat chat = EntityChat.load(Arrays.asList(new EntityChat.Source("rlmixins", source)),
                problems::add);
        assertEquals(EntityChat.MAX_WEIGHT, chat.chatterFor("minecraft:villager").weightOf("Heavy"));
        assertNull(chat.chatterFor("minecraft:witch"));
    }
}
