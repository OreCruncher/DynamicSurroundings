// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.effect;

import net.minecraft.entity.EntityList;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.tags.TagRegistry;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The effects and footstep variator each of the game's entities (and the player) gets from the shipped configs, as
 * the effects registry resolves them: held through moving the effects from entities.json to entity tags.
 */
class EntityEffectResultsTests {

    static {
        GameStandIn.setUp();
    }

    private static EffectRegistry loaded() {
        final List<ModConfiguration> configs = ShippedConfigs.all().load(problem -> {
            throw new AssertionError(problem);
        });
        // The tags first, as the game loads them, from the shipped files
        final TagRegistry tags = new TagRegistry(problems -> ShippedConfigs.all(), null);
        GameStandIn.call(tags, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(tags, "init", config);
        GameStandIn.call(tags, "postInit");
        RegistryManager.TAGS = tags;

        final EffectRegistry registry = new EffectRegistry();
        GameStandIn.call(registry, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(registry, "init", config);
        GameStandIn.call(registry, "postInit");
        return registry;
    }

    // An info's effects by their entity tag names, sorted, and its variator
    private static String describe(EntityEffectInfo info) {
        final TreeSet<String> names = new TreeSet<>(EntityEffectResults.effectNames(info));
        return (names.isEmpty() ? "<none>" : String.join(",", names)) + "; variator=" + info.variator;
    }

    @Test
    @SuppressWarnings("unchecked")
    void theShippedConfigsGiveTheSameEntityEffects() throws IOException {
        final EffectRegistry registry = loaded();
        final Map<Class<?>, EntityEffectInfo> effects = (Map<Class<?>, EntityEffectInfo>) GameStandIn.get(registry, "effects");
        final List<String> lines = new ArrayList<>();
        lines.add("# Each of the game's entities' effects and footstep variator from the shipped configs");
        lines.add("# (EntityEffectResultsTests), the player's first");
        lines.add("minecraft:player = " + describe((EntityEffectInfo) GameStandIn.get(registry, "playerEffects")));
        final TreeSet<String> ids = new TreeSet<>();
        for (ResourceLocation id : EntityList.getEntityNameList())
            ids.add(id.toString());
        for (String id : ids) {
            final Class<?> type = EntityList.getClass(new ResourceLocation(id));
            if (type != null)
                lines.add(id + " = " + describe(effects.getOrDefault(type, EffectRegistry.DEFAULT)));
        }
        Golden.check("org/orecruncher/dsurround/configs/entity-effect-results.golden", lines);
    }

    private static EffectRegistry loadedWith(String json) {
        final ModConfiguration extra = new com.google.gson.Gson().fromJson(json, ModConfiguration.class);
        final List<ModConfiguration> configs = new ArrayList<>(ShippedConfigs.all().load(problem -> {
            throw new AssertionError(problem);
        }));
        configs.add(extra);
        final TagRegistry tags = new TagRegistry(problems -> ShippedConfigs.all(), null);
        GameStandIn.call(tags, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(tags, "init", config);
        GameStandIn.call(tags, "postInit");
        RegistryManager.TAGS = tags;
        final EffectRegistry registry = new EffectRegistry();
        GameStandIn.call(registry, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(registry, "init", config);
        GameStandIn.call(registry, "postInit");
        return registry;
    }

    @SuppressWarnings("unchecked")
    private static EntityEffectInfo infoOf(EffectRegistry registry, Class<?> type) {
        return ((Map<Class<?>, EntityEffectInfo>) GameStandIn.get(registry, "effects")).getOrDefault(type, EffectRegistry.DEFAULT);
    }

    @Test
    void anEntitiesJsonListPutsTheMobInTheEffectsAndAnUnnamedSubclassTakesThem() {
        // The guardian named the old way; the elder guardian, which comes from it, named by nothing
        final EffectRegistry registry = loadedWith(
                "{\"entities\": {\"minecraft:guardian\": {\"effects\": \"bow,chat,breath\", \"variator\": \"skeleton\"}}}");
        final EntityEffectInfo guardian = infoOf(registry, net.minecraft.entity.monster.EntityGuardian.class);
        assertTrue(guardian.has(EntityEffectType.BOW_PULL));
        assertTrue(guardian.has(EntityEffectType.FROST_BREATH));
        assertEquals(2, guardian.effects().size(), "chat is passed over");
        assertEquals("skeleton", guardian.variator);
        final EntityEffectInfo elder = infoOf(registry, net.minecraft.entity.monster.EntityElderGuardian.class);
        assertEquals(guardian.effects(), elder.effects());
        assertEquals("skeleton", elder.variator);
    }

    @Test
    void aTagNamesTheMobAndAnUnnamedSubclassTakesItsEffects() {
        // A config's entityTags section adding the spider to a shipped effect tag; the cave spider comes from it
        final EffectRegistry registry = loadedWith(
                "{\"entityTags\": {\"effects/item_swing\": [\"minecraft:spider\"]}}");
        assertTrue(infoOf(registry, net.minecraft.entity.monster.EntitySpider.class).has(EntityEffectType.ITEM_SWING));
        assertTrue(infoOf(registry, net.minecraft.entity.monster.EntityCaveSpider.class).has(EntityEffectType.ITEM_SWING));
        assertEquals(EntityEffectInfo.DEFAULT_VARIATOR,
                infoOf(registry, net.minecraft.entity.monster.EntityCaveSpider.class).variator);
    }

    @Test
    void aSubclassNamedItselfKeepsItsOwn() {
        // The husk comes from the zombie, and its own tags give it what it has: the zombie's added breath isn't its
        final EffectRegistry registry = loadedWith(
                "{\"entityTags\": {\"effects/frost_breath\": [\"minecraft:zombie\"]}}");
        assertTrue(infoOf(registry, net.minecraft.entity.monster.EntityZombie.class).has(EntityEffectType.FROST_BREATH));
        assertFalse(infoOf(registry, net.minecraft.entity.monster.EntityHusk.class).has(EntityEffectType.FROST_BREATH));
    }
}
