// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundEvent;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * What every vanilla item sounds as, after our item configs (ItemRegistry, as the game loads it), and what it would be
 * by what it does alone (ItemBehavior): a change to either shows in the diff.
 */
public class ItemResultsTests {

    static {
        GameStandIn.setUp();
    }

    @Test
    void everyVanillaItemsSounds() throws IOException {
        List<ModConfiguration> configs = ShippedConfigs.ours().load(problem -> {
            throw new AssertionError(problem);
        });
        ItemRegistry registry = new ItemRegistry();
        registry.preInit();
        for (ModConfiguration config : configs)
            registry.init(config);
        registry.postInit();

        List<String> lines = new ArrayList<>();
        lines.add("# Each vanilla item: its class (why) | in hand | swung, with our item configs (ItemResultsTests);");
        lines.add("# then [by behavior alone] where that differs. own: the item's own sound, at 0.25");
        for (Item item : Item.REGISTRY) {
            ItemStack stack = new ItemStack(item);
            ItemBehavior.Classification why = registry.explain(item);
            ItemClass ic = why.type;
            String equip, swing;
            if (ic == ItemClass.NONE) {
                SoundEvent own = ItemSounds.ownSoundEvent(stack);
                equip = own != null ? "own " + own.getSoundName() : String.valueOf(ic.equipFactory());
                swing = own != null ? "own " + own.getSoundName() : "-";
            } else {
                equip = String.valueOf(ic.equipFactory());
                swing = String.valueOf(ic.swingFactory());
            }
            StringBuilder line = new StringBuilder();
            line.append(item.getRegistryName()).append(' ').append(ic).append(" (").append(why.reason).append(") | ")
                    .append(equip).append(" | ").append(swing);
            if (ic != ItemClass.EMPTY) {
                ItemBehavior.Classification alone = ItemBehavior.explain(stack);
                if (alone.type == ItemClass.NONE) {
                    ItemBehavior.Classification armor = ItemBehavior.armor(stack);
                    if (armor != null)
                        alone = armor;
                }
                if (alone.type != ic)
                    line.append(" [by behavior alone ").append(alone.type).append(']');
            }
            lines.add(line.toString());
        }
        Golden.check("org/orecruncher/dsurround/configs/item-results.golden", lines);
    }
}
