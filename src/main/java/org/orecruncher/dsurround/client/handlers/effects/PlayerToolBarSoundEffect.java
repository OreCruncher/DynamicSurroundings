/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/ToolbarEffect.java @ 592a40e649

package org.orecruncher.dsurround.client.handlers.effects;

import java.util.List;
import java.util.function.Function;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.client.sound.ISoundInstance;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.RLCombatCompat;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.dsurround.registry.effect.EntityEffectType;
import org.orecruncher.dsurround.registry.item.ItemUtils;

import com.google.common.collect.ImmutableList;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The sound of an item taken in hand, as the 26.x line's ToolbarEffect: when another hotbar slot is selected, and
 * (this line's own, the off hand too) when an item of another kind comes into a hand (its item class: picked up into
 * an empty hand, a sword put where an axe was) and when the hands swap what they hold. Not when the item in hand turns
 * into another of its kind (a lava bucket emptied, both of no class) or goes (the last of a stack eaten), which the
 * 26.x line doesn't play either, nor for a spectator.
 */
@SideOnly(Side.CLIENT)
public class PlayerToolBarSoundEffect extends EntityEffect {

	private int lastSlot;
	private Item lastMain;
	private Item lastOff;

	public PlayerToolBarSoundEffect(@Nonnull final EntityPlayer player) {
		this.lastSlot = player.inventory.currentItem;
		this.lastMain = player.getHeldItemMainhand().getItem();
		this.lastOff = player.getHeldItemOffhand().getItem();
	}

	/**
	 * Which hand's item to sound, or null for none: from what the hands held and the slot selected last tick and
	 * now, and how to tell an item's kind. On a swap, the hand the item went to, the main one if both hold something.
	 */
	static EnumHand handToSound(final int lastSlot, final int slot, @Nonnull final Item lastMain,
			@Nonnull final Item main, @Nonnull final Item lastOff, @Nonnull final Item off,
			@Nonnull final Function<Item, Object> kind) {
		final boolean swapped = main != lastMain && main == lastOff && off == lastMain;
		if (swapped)
			return main != Items.AIR ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
		if (main != Items.AIR && (slot != lastSlot || newKind(lastMain, main, kind)))
			return EnumHand.MAIN_HAND;
		if (off != Items.AIR && newKind(lastOff, off, kind))
			return EnumHand.OFF_HAND;
		return null;
	}

	private static boolean newKind(@Nonnull final Item before, @Nonnull final Item now,
			@Nonnull final Function<Item, Object> kind) {
		return before == Items.AIR || (now != before && kind.apply(now) != kind.apply(before));
	}

	private static Object kindOf(@Nonnull final Item item) {
		return ItemUtils.getItemData(item).getItemClass();
	}

	private static boolean standsAsideForRLCombat(@Nonnull final EntityPlayer player, @Nonnull final ItemStack stack) {
		return player == Minecraft.getMinecraft().player && FeatureConflict.PLAYER_EQUIP_SOUNDS.isBlocked()
				&& RLCombatCompat.soundsEquip(stack);
	}

	@Nonnull
	@Override
	public String name() {
		return "Toolbar";
	}

	@Override
	public void update(@Nonnull final Entity subject) {
		final EntityPlayer player = (EntityPlayer) subject;
		final int slot = player.inventory.currentItem;
		final Item main = player.getHeldItemMainhand().getItem();
		final Item off = player.getHeldItemOffhand().getItem();
		if (ModOptions.entityEffects.enablePlayerToolbarEffect && !player.isSpectator()) {
			final EnumHand hand = handToSound(this.lastSlot, slot, this.lastMain, main, this.lastOff, off,
					PlayerToolBarSoundEffect::kindOf);
			if (hand != null) {
				final ItemStack stack = player.getHeldItem(hand);
				// RLCombat sounds the player's own weapons of its list and shields itself
				final SoundEffect sound = standsAsideForRLCombat(player, stack) ? null
						: ItemUtils.getItemData(stack.getItem()).getEquipSound(stack);
				if (sound != null) {
					final ISoundInstance instance = getState().createSound(sound, player);
					getState().playSound(instance);
				}
			}
		}
		this.lastSlot = slot;
		this.lastMain = main;
		this.lastOff = off;
	}

	public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (@Nonnull final Entity e,
			@Nonnull final EntityEffectInfo eei) -> e instanceof EntityPlayer && eei.has(EntityEffectType.PLAYER_TOOLBAR);

	public static class Factory implements IEntityEffectFactory {
		@Nonnull
		@Override
		public List<EntityEffect> create(@Nonnull final Entity entity) {
			return ImmutableList.of(new PlayerToolBarSoundEffect((EntityPlayer) entity));
		}
	}

}
