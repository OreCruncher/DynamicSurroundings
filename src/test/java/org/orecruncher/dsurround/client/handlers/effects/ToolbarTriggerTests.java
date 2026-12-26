// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.effects;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.EnumHand;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.GameStandIn;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * When the toolbar plays: a slot selected, an item of another kind coming into a hand, the hands swapped; not an item
 * turning into another of its kind or going
 */
public class ToolbarTriggerTests {

    static {
        GameStandIn.setUp();
    }

    private static final Item AIR = Items.AIR;
    private static final Map<Item, String> KINDS = new HashMap<>();

    static {
        KINDS.put(Items.IRON_SWORD, "sword");
        KINDS.put(Items.IRON_AXE, "axe");
        KINDS.put(Items.DIAMOND_AXE, "axe");
        KINDS.put(Items.LAVA_BUCKET, "none");
        KINDS.put(Items.BUCKET, "none");
        KINDS.put(Items.ROTTEN_FLESH, "none");
        KINDS.put(Items.SHIELD, "shield");
    }

    private static final Function<Item, Object> KIND = item -> KINDS.getOrDefault(item, "empty");

    private static EnumHand main(Item before, Item now) {
        return PlayerToolBarSoundEffect.handToSound(0, 0, before, now, AIR, AIR, KIND);
    }

    @Test
    void anotherSlotSelectedSounds() {
        assertEquals(EnumHand.MAIN_HAND, PlayerToolBarSoundEffect.handToSound(0, 1, Items.IRON_SWORD, Items.IRON_SWORD,
                AIR, AIR, KIND), "even the same item in the slot");
        assertNull(PlayerToolBarSoundEffect.handToSound(0, 1, Items.IRON_SWORD, AIR, AIR, AIR, KIND),
                "an empty slot has nothing to sound");
    }

    @Test
    void anItemOfAnotherKindInTheSameSlotSounds() {
        assertEquals(EnumHand.MAIN_HAND, main(AIR, Items.ROTTEN_FLESH), "picked up into an empty hand");
        assertEquals(EnumHand.MAIN_HAND, main(Items.IRON_SWORD, Items.IRON_AXE));
    }

    @Test
    void anItemTurningIntoAnotherOfItsKindIsQuiet() {
        assertNull(main(Items.LAVA_BUCKET, Items.BUCKET), "a lava bucket emptied");
        assertNull(main(Items.IRON_AXE, Items.DIAMOND_AXE));
        assertNull(main(Items.ROTTEN_FLESH, AIR), "the last one eaten");
        assertNull(main(Items.IRON_SWORD, Items.IRON_SWORD));
    }

    @Test
    void theOffHandSoundsWhatComesIntoIt() {
        assertEquals(EnumHand.OFF_HAND,
                PlayerToolBarSoundEffect.handToSound(0, 0, AIR, AIR, AIR, Items.SHIELD, KIND));
        assertNull(PlayerToolBarSoundEffect.handToSound(0, 0, AIR, AIR, Items.LAVA_BUCKET, Items.BUCKET, KIND));
    }

    @Test
    void swappingHandsSoundsWhatWentToTheMainHand() {
        assertEquals(EnumHand.MAIN_HAND, PlayerToolBarSoundEffect.handToSound(0, 0, Items.IRON_SWORD, Items.SHIELD,
                Items.SHIELD, Items.IRON_SWORD, KIND));
        assertEquals(EnumHand.OFF_HAND, PlayerToolBarSoundEffect.handToSound(0, 0, Items.SHIELD, AIR, AIR,
                Items.SHIELD, KIND), "into the off hand, leaving the main one empty");
    }
}
