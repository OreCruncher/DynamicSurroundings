/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.registry.item;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.lib.Lifetime;

import lain.mods.cos.api.CosArmorAPI;
import lain.mods.cos.api.inventory.CAStacksBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What kind of item an item is, for the sounds it makes in the hotbar, swung and used: the 26.x line's item classes
 * (ItemClassType) with its armor families (ArmorFamily) as the armor classes, whose walking sounds stay this line's
 * own acoustics (SimpleArmorItemData). Each sound is a factory in sound_factories.json, so a pack can change it:
 * {@code dsurround:toolbar.<name>.equip} and {@code .swing}, an armor class's {@code dsurround:armor.<name>.equip} for
 * both, as 26.x's. A factory taken away plays nothing.
 * <p>
 * The armor classes are in order of weight: the heavier of the chest and legs is the one heard
 * ({@link #effectiveArmorStack}).
 */
@SideOnly(Side.CLIENT)
public enum ItemClass {

	//@formatter:off
	EMPTY(null, false, null),	// For things that don't make an equip sound - like AIR
	NONE("none", false, null),
	LEATHER("leather", true, null),
	CHAIN("chain", true, null),
	CRYSTAL("crystal", true, null),
	PLATE("plate", true, null),
	SHIELD("shield", false, "dsurround:toolbar.shield.use"),
	SWORD("sword", false, null),
	AXE("axe", false, null),
	// Sounds as an axe (sound_factories.json), with a class of its own for a sound of its own later, as 26.x's
	PICKAXE("pickaxe", false, null),
	BOW("bow", false, "dsurround:bow_pull"),
	TOOL("tool", false, null),
	BOOK("book", false, null),
	POTION("potion", false, null);
	//@formatter:on

	// The armor class a piece of armor equips as, by its material's equip sound: nearly every mod's armor reuses one
	// of vanilla's, so a mod's bronze plate that equips with the iron sound clanks as plate with nothing to configure
	@Lifetime(Lifetime.Scope.GAME)
	private static final Map<ResourceLocation, ItemClass> BY_EQUIP_SOUND = new HashMap<>();

	static {
		BY_EQUIP_SOUND.put(SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.getSoundName(), LEATHER);
		BY_EQUIP_SOUND.put(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.getSoundName(), CHAIN);
		BY_EQUIP_SOUND.put(SoundEvents.ITEM_ARMOR_EQUIP_IRON.getSoundName(), PLATE);
		BY_EQUIP_SOUND.put(SoundEvents.ITEM_ARMOR_EQUIP_GOLD.getSoundName(), PLATE);
		BY_EQUIP_SOUND.put(SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND.getSoundName(), CRYSTAL);
	}

	@Nullable
	private final String name;
	private final boolean isArmor;
	@Nullable
	private final ResourceLocation equip;
	@Nullable
	private final ResourceLocation swing;
	@Nullable
	private final ResourceLocation use;

	ItemClass(@Nullable final String name, final boolean isArmor, @Nullable final String use) {
		this.name = name;
		this.isArmor = isArmor;
		if (name == null) {
			this.equip = this.swing = null;
		} else if (isArmor) {
			// Armor swings with its equip sound, as it sounds in the hotbar
			this.equip = this.swing = new ResourceLocation("dsurround", "armor." + name + ".equip");
		} else {
			this.equip = new ResourceLocation("dsurround", "toolbar." + name + ".equip");
			// An item of no class swings with its own sound or none (SimpleItemData), as the 26.x line's
			this.swing = "none".equals(name) ? null : new ResourceLocation("dsurround", "toolbar." + name + ".swing");
		}
		this.use = use == null ? null : new ResourceLocation(use);
	}

	/**
	 * The name it is known by in the factories and the item dump; null for EMPTY
	 */
	@Nullable
	public String getName() {
		return this.name;
	}

	/**
	 * The armor class whose pieces equip with this sound, or null for one no class claims
	 */
	@Nullable
	public static ItemClass byEquipSound(@Nullable final SoundEvent sound) {
		return sound == null ? null : BY_EQUIP_SOUND.get(sound.getSoundName());
	}

	@Nullable
	ResourceLocation equipFactory() {
		return this.equip;
	}

	@Nullable
	ResourceLocation swingFactory() {
		return this.swing;
	}

	// Package internal
	@Nullable
	SoundEffect getSwingSound() {
		return ItemSounds.factory(this.swing);
	}

	// Package internal
	@Nullable
	SoundEffect getUseSound() {
		return ItemSounds.factory(this.use);
	}

	// Package internal
	@Nullable
	SoundEffect getEquipSound() {
		return ItemSounds.factory(this.equip);
	}

	public boolean isArmor() {
		return this.isArmor;
	}

	@Nonnull
	private static ItemStack resolveSlot(@Nonnull final EntityLivingBase e, @Nonnull final EntityEquipmentSlot slot) {
		if (ModEnvironment.CosmeticArmorReworked.isLoaded()) {
			final CAStacksBase slots = CosArmorAPI.getCAStacksClient(e.getPersistentID());
			if (slots != null) {
				final ItemStack stack = slots.getStackInSlot(slot.getIndex());
				if (!stack.isEmpty())
					return stack;
			}
		}
		return e.getItemStackFromSlot(slot);
	}

	/**
	 * Determines the effective armor class of the Entity. Chest and legs are used
	 * to make the determination.
	 */
	public static ItemStack effectiveArmorStack(@Nonnull final EntityLivingBase entity) {
		final ItemStack chest = resolveSlot(entity, EntityEquipmentSlot.CHEST);
		final ItemStack legs = resolveSlot(entity, EntityEquipmentSlot.LEGS);
		final ItemClass chestic = RegistryManager.ITEMS.getItemClass(chest).getItemClass();
		final ItemClass legsic = RegistryManager.ITEMS.getItemClass(legs).getItemClass();
		return chestic.compareTo(legsic) > 0 ? chest.copy() : legs.copy();
	}

	/**
	 * Gets the armor class of the entities feet.
	 */
	public static ItemStack footArmorStack(@Nonnull final EntityLivingBase entity) {
		return resolveSlot(entity, EntityEquipmentSlot.FEET);
	}

}
