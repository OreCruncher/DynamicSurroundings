// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/libraries/impl/ItemBehavior.java @ 592a40e649
// 26.x package: not followed (the item data's package, beside ItemClass and the registry it serves)
// 26.x not taken: 02dd908016 its tag and crossbow checks; 1.12.2 has neither (the why is here, ItemRegistry.explain)
// 26.x not taken: 34d7cf4f47 its components and mining tags; 1.12.2 asks the use action, tool classes and attack damage

package org.orecruncher.dsurround.registry.item;

import java.util.Collection;
import java.util.Set;

import javax.annotation.Nonnull;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.init.PotionTypes;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What kind of item a stack is by what it does, for items the item configs don't name: a modded weapon or tool its
 * author's mod has no config for. The 26.x line reads an item's components for it; 1.12.2 has none, so this asks what
 * the game and Forge ask of an item to make it work: how it is used (drawn like a bow, raised like a shield, drunk),
 * whether Forge takes it for a shield, its tool classes (what mines with it), and whether it adds attack damage in the
 * hand. The item configs come first (ItemRegistry), so a pack can still put any item where it likes. Then an armor
 * piece's class by its equip sound.
 */
@SideOnly(Side.CLIENT)
public final class ItemBehavior {

	// The model property a bow draws its pulled-back frames by (vanilla's ItemBow, and mods' bows after it)
	private static final ResourceLocation PULL = new ResourceLocation("pull");

	private ItemBehavior() {
	}

	/**
	 * What kind of item it is, and why: the reason goes into the item dump
	 */
	public static final class Classification {
		static final Classification NONE = new Classification(ItemClass.NONE, "nothing it does says");

		@Nonnull
		public final ItemClass type;
		@Nonnull
		public final String reason;

		Classification(@Nonnull final ItemClass type, @Nonnull final String reason) {
			this.type = type;
			this.reason = reason;
		}

		@Override
		public String toString() {
			return this.type + " (" + this.reason + ")";
		}
	}

	@Nonnull
	static ItemClass classify(@Nonnull final ItemStack stack) {
		return explain(stack).type;
	}

	@Nonnull
	static Classification explain(@Nonnull final ItemStack stack) {
		if (stack.isEmpty())
			return Classification.NONE;
		final Item item = stack.getItem();

		switch (stack.getItemUseAction()) {
			case BOW:
				// Mods use the bow's action for anything held down to use (RLCraft: some 100 medkits, scrolls, guns,
				// instruments); a bow also draws its pull, the rest fall through to what else they do
				if (item.getPropertyGetter(PULL) != null)
					return new Classification(ItemClass.BOW, "drawn like a bow");
				break;
			case BLOCK:
				return new Classification(ItemClass.SHIELD, "raised like a shield");
			case DRINK:
				// A drink is a potion only with a potion in it: milk isn't
				if (PotionUtils.getPotionFromItem(stack) != PotionTypes.EMPTY)
					return new Classification(ItemClass.POTION, "a drink with a potion in it");
				break;
			default:
				break;
		}

		if (item.isShield(stack, null))
			return new Classification(ItemClass.SHIELD, "Forge takes it for a shield");

		// What it mines: a sword mines nothing by class, so only a tool's classes say it is one
		final Set<String> tools = item.getToolClasses(stack);
		if (tools.contains("axe"))
			return new Classification(ItemClass.AXE, "its tool class is axe");
		if (tools.contains("pickaxe"))
			return new Classification(ItemClass.PICKAXE, "its tool class is pickaxe");
		if (tools.contains("shovel"))
			return new Classification(ItemClass.TOOL, "its tool class is shovel");

		// Worn armor adds no damage in the hand: a weapon does
		if (!(item instanceof ItemArmor) && addsAttackDamage(item, stack))
			return new Classification(ItemClass.SWORD, "a weapon (it adds attack damage in the hand)");

		return Classification.NONE;
	}

	/**
	 * An armor piece's class by its material's equip sound, or null for one in no class (a mod's own sound, the
	 * generic one) or an item that isn't armor
	 */
	static Classification armor(@Nonnull final ItemStack stack) {
		if (!(stack.getItem() instanceof ItemArmor))
			return null;
		final ItemArmor armor = (ItemArmor) stack.getItem();
		final ItemClass type = ItemClass.byEquipSound(armor.getArmorMaterial().getSoundEvent());
		return type == null ? null
				: new Classification(type,
						"armor equipping with " + armor.getArmorMaterial().getSoundEvent().getSoundName());
	}

	private static boolean addsAttackDamage(@Nonnull final Item item, @Nonnull final ItemStack stack) {
		final Collection<AttributeModifier> damage = item
				.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack)
				.get(SharedMonsterAttributes.ATTACK_DAMAGE.getName());
		for (final AttributeModifier modifier : damage)
			if (modifier.getAmount() > 0)
				return true;
		return false;
	}
}
