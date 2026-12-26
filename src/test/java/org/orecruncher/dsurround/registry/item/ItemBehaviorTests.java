// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/libraries/impl/ItemBehaviorTests.java @ 9ddadca1da
// 26.x not taken: 34d7cf4f47 components, crossbows, spears and mining tags aren't in 1.12.2: a mod's tool by its harvest levels
// 26.x not taken: 9ddadca1 newer Minecraft's item components: here a bow is an item that draws a pull (onlyAnItemThatDrawsAPullIsABow), this line's own bf1f18d30

package org.orecruncher.dsurround.registry.item;

import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.GameStandIn;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What an item is by what it does, for one no item config names: 1.12.2 has no components, so ItemBehavior asks how
 * the item is used, Forge's shield check, its tool classes and whether it adds attack damage in the hand.
 */
public class ItemBehaviorTests {

    static {
        GameStandIn.setUp();
    }

    private static ItemClass of(Item item) {
        return ItemBehavior.classify(new ItemStack(item));
    }

    @Test
    void vanillaItemsAreKnownByWhatTheyDo() {
        assertEquals(ItemClass.BOW, of(Items.BOW));
        assertEquals(ItemClass.SHIELD, of(Items.SHIELD));
        assertEquals(ItemClass.POTION, ItemBehavior.classify(
                PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.SWIFTNESS)));
        assertEquals(ItemClass.AXE, of(Items.IRON_AXE));
        assertEquals(ItemClass.PICKAXE, of(Items.IRON_PICKAXE));
        assertEquals(ItemClass.TOOL, of(Items.IRON_SHOVEL));
        assertEquals(ItemClass.SWORD, of(Items.IRON_SWORD), "a sword mines nothing by class: its damage says it");
    }

    @Test
    void everydayItemsAreNothing() {
        assertEquals(ItemClass.NONE, of(Items.STICK));
        assertEquals(ItemClass.NONE, of(Items.BREAD));
        assertEquals(ItemClass.NONE, of(Items.MILK_BUCKET), "a drink without a potion in it isn't a potion");
        assertEquals(ItemClass.NONE, of(Items.IRON_CHESTPLATE), "armor is classed by its sound, not what it does");
        assertEquals(ItemClass.NONE, of(Items.IRON_HOE), "a hoe adds no damage and has no tool class (items.json)");
        assertEquals(ItemClass.NONE, ItemBehavior.classify(ItemStack.EMPTY));
    }

    @Test
    void aModdedItemIsKnownByWhatItDoes() {
        // A mod's own pickaxe and weapon, not of vanilla's classes, that no config names
        Item pickaxe = new Item() {
        };
        pickaxe.setHarvestLevel("pickaxe", 2);
        assertEquals(ItemClass.PICKAXE, of(pickaxe));
        Item chopper = new Item() {
        };
        chopper.setHarvestLevel("axe", 2);
        chopper.setHarvestLevel("pickaxe", 2);
        assertEquals(ItemClass.AXE, of(chopper), "a tool that chops sounds as an axe, as 26.x's");
    }

    // Held down to use as a bow is, optionally drawing a pull as a bow does
    private static Item heldDown(boolean pull) {
        Item item = new Item() {
            @Override
            public EnumAction getItemUseAction(ItemStack stack) {
                return EnumAction.BOW;
            }
        };
        if (pull)
            item.addPropertyOverride(new ResourceLocation("pull"), (stack, world, entity) -> 0F);
        return item;
    }

    @Test
    void onlyAnItemThatDrawsAPullIsABow() {
        assertEquals(ItemClass.BOW, of(heldDown(true)), "a mod's bow draws its pull as vanilla's does");
        assertEquals(ItemClass.NONE, of(heldDown(false)), "a medkit or scroll held down to use isn't a bow");
    }
}
