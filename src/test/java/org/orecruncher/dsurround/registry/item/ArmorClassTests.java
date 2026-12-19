// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/ArmorFamilyTests.java @ 592a40e649
// 26.x not taken: 8f853d925e copper, netherite, turtle helmets and equippable components aren't in 1.12.2

package org.orecruncher.dsurround.registry.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.GameStandIn;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The armor classes are the 26.x line's armor families, a piece found by its material's equip sound
 */
public class ArmorClassTests {

    static {
        GameStandIn.setUp();
    }

    private static ItemClass of(Item item) {
        ItemBehavior.Classification c = ItemBehavior.armor(new ItemStack(item));
        return c == null ? null : c.type;
    }

    @Test
    void vanillaArmorFallsIntoItsClass() {
        assertEquals(ItemClass.LEATHER, of(Items.LEATHER_BOOTS));
        assertEquals(ItemClass.LEATHER, of(Items.LEATHER_CHESTPLATE));
        assertEquals(ItemClass.CHAIN, of(Items.CHAINMAIL_LEGGINGS));
        assertEquals(ItemClass.PLATE, of(Items.IRON_LEGGINGS));
        assertEquals(ItemClass.PLATE, of(Items.GOLDEN_BOOTS));
        assertEquals(ItemClass.CRYSTAL, of(Items.DIAMOND_HELMET));
    }

    @Test
    void piecesOfNoClassKeepTheirOwnSound() {
        assertNull(of(Items.ELYTRA));
        assertNull(of(Item.getItemFromBlock(Blocks.PUMPKIN)));
        assertNull(of(Items.STICK));
        assertNull(ItemClass.byEquipSound(null));
    }

    @Test
    void theArmorClassesAreInOrderOfWeight() {
        // effectiveArmorStack hears the heavier of the chest and legs
        assertTrue(ItemClass.LEATHER.compareTo(ItemClass.CHAIN) < 0);
        assertTrue(ItemClass.CHAIN.compareTo(ItemClass.CRYSTAL) < 0);
        assertTrue(ItemClass.CRYSTAL.compareTo(ItemClass.PLATE) < 0);
    }

    @Test
    void everyClassHasItsSoundFactories() throws Exception {
        Set<String> locations = new HashSet<>();
        try (Reader reader = Files.newBufferedReader(
                Paths.get("src/main/resources/assets/dsurround/dsconfigs/sound_factories.json"), StandardCharsets.UTF_8)) {
            JsonReader json = new JsonReader(reader);
            json.setLenient(true);
            JsonArray factories = new JsonParser().parse(json).getAsJsonArray();
            for (JsonElement factory : factories)
                locations.add(factory.getAsJsonObject().get("location").getAsString());
        }
        for (ItemClass ic : ItemClass.values()) {
            if (ic == ItemClass.EMPTY)
                continue;
            ResourceLocation equip = ic.equipFactory();
            assertTrue(equip != null && locations.contains(equip.toString()), ic + ": no factory " + equip);
            // An item of no class swings with its own sound, or none
            ResourceLocation swing = ic.swingFactory();
            if (ic == ItemClass.NONE)
                assertNull(swing);
            else
                assertTrue(swing != null && locations.contains(swing.toString()), ic + ": no factory " + swing);
        }
        assertTrue(locations.contains("dsurround:bow_pull"));
        assertTrue(locations.contains("dsurround:toolbar.shield.use"));
    }
}
