// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/libraries/impl/ItemLibraryEquipSoundTests.java @ 592a40e649
// 26.x not taken: 1da8d6eccf the equippable component isn't in 1.12.2: an elytra or pumpkin has no own sound

package org.orecruncher.dsurround.registry.item;

import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.GameStandIn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * An item of no class sounds as itself: a piece of armor its own equip sound, a bucket its fill sound by what is in it
 */
public class ItemOwnSoundTests {

    static {
        GameStandIn.setUp();
    }

    @Test
    void anArmorPiecesEquipSoundIsFound() {
        assertEquals(SoundEvents.ITEM_ARMOR_EQUIP_IRON, ItemSounds.ownSoundEvent(new ItemStack(Items.IRON_CHESTPLATE)));
        assertNull(ItemSounds.ownSoundEvent(new ItemStack(Items.ELYTRA)), "an elytra isn't ItemArmor in 1.12.2");
    }

    @Test
    void aBucketSoundsAsWhatIsInIt() {
        assertEquals(SoundEvents.ITEM_BUCKET_FILL_LAVA, ItemSounds.ownSoundEvent(new ItemStack(Items.LAVA_BUCKET)));
        assertEquals(SoundEvents.ITEM_BUCKET_FILL, ItemSounds.ownSoundEvent(new ItemStack(Items.WATER_BUCKET)));
        assertEquals(SoundEvents.ITEM_BUCKET_FILL, ItemSounds.ownSoundEvent(new ItemStack(Items.MILK_BUCKET)));
        assertNull(ItemSounds.ownSoundEvent(new ItemStack(Items.BUCKET)), "an empty bucket has none");
    }

    @Test
    void anEverydayItemHasNone() {
        assertNull(ItemSounds.ownSoundEvent(new ItemStack(Items.STICK)));
        assertNull(ItemSounds.ownSoundEvent(ItemStack.EMPTY));
    }
}
