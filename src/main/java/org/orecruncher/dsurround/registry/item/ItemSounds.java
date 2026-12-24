// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/libraries/impl/ItemLibrary.java @ c5c3773e2e
// 26.x package: not followed (the item data's package, beside ItemClass and the registry it serves)
// 26.x not taken: 1da8d6eccf the equippable component 1.12.2 hasn't; armor's sound is its material's
// 26.x not taken: a409e08eae the mod survey's tag hints; /dsdump items (CommandDSDump) writes a file
// 26.x not taken: 02dd908016 ItemAudit is CommandDSDump.dumpItems; its armor families are ItemClass's armor classes
// 26.x not taken: 8f853d925e ArmorFamily is ItemClass's armor classes; their walking sounds stay this line's acoustics
// 26.x not taken: 34d7cf4f47 ItemClassType, tags and behavior are ItemClass, items.json and ItemBehavior here

package org.orecruncher.dsurround.registry.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.registry.RegistryDataEvent;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundFactory;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemBucketMilk;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.UniversalBucket;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The sounds of the item classes, made from their factories in sound_factories.json, and an item's own sound where no
 * class says what it is: a piece of armor's own equip sound, or a bucket's fill sound, as the 26.x line's
 * ItemLibrary.ownSound. Made once and kept until the registries reload. Client thread only.
 */
@SideOnly(Side.CLIENT)
@EventBusSubscriber(modid = ModInfo.MOD_ID, value = Side.CLIENT)
public final class ItemSounds {

	// An item's own sound plays quietly, its pitch varied, as 26.x's
	static final float OWN_VOLUME = 0.25F;
	static final float OWN_PITCH_MIN = 0.8F;
	static final float OWN_PITCH_MAX = 1.2F;

	// Optional.empty() records a factory that isn't there, so it isn't looked for again
	@Lifetime(value = Lifetime.Scope.GAME, note = "one a sound name the configs give")
	private static final Map<ResourceLocation, Optional<SoundEffect>> FACTORIES = new HashMap<>();
	@Lifetime(value = Lifetime.Scope.GAME, note = "one a sound name the configs give")
	private static final Map<ResourceLocation, SoundEffect> OWN = new HashMap<>();

	private ItemSounds() {
	}

	@SubscribeEvent
	public static void registryReload(@Nonnull final RegistryDataEvent.Reload event) {
		// The factories and the sounds behind them can change with any registry's reload
		FACTORIES.clear();
		OWN.clear();
	}

	/**
	 * The sound of a factory, or null for none: no id, or no such factory (a pack took it away)
	 */
	@Nullable
	static SoundEffect factory(@Nullable final ResourceLocation id) {
		if (id == null || RegistryManager.SOUND == null)
			return null;
		return FACTORIES.computeIfAbsent(id, k -> {
			final SoundFactory factory = RegistryManager.SOUND.getSoundFactory(k);
			if (factory == null)
				return Optional.empty();
			return Optional.of(new SoundEffect.Builder(factory.getSoundEvent(), factory.getCategory())
					.setVolume(factory.getVolume()).setPitchRange(factory.getPitchMin(), factory.getPitchMax())
					.build());
		}).orElse(null);
	}

	/**
	 * The item's own sound, played quietly: for an item no class claims, in the hotbar and swung
	 */
	@Nullable
	static SoundEffect own(@Nonnull final ItemStack stack) {
		final SoundEvent event = ownSoundEvent(stack);
		if (event == null || RegistryManager.SOUND == null)
			return null;
		return OWN.computeIfAbsent(event.getSoundName(),
				k -> new SoundEffect.Builder(k, SoundCategory.PLAYERS).setVolume(OWN_VOLUME)
						.setPitchRange(OWN_PITCH_MIN, OWN_PITCH_MAX).build());
	}

	/**
	 * What an item sounds like of its own, or null for nothing: the equip sound of a piece of armor's material (one in
	 * no armor class: a mod's own sound, or vanilla's generic one), or a bucket's fill sound by what is in it
	 */
	@Nullable
	public static SoundEvent ownSoundEvent(@Nonnull final ItemStack stack) {
		if (stack.isEmpty())
			return null;
		final Item item = stack.getItem();
		if (item instanceof ItemArmor)
			return ((ItemArmor) item).getArmorMaterial().getSoundEvent();
		return bucketSound(stack);
	}

	/**
	 * A bucket's fill sound by what is in it, or null for an empty bucket or anything else. Vanilla's own by item
	 * (milk isn't a fluid in 1.12.2); a mod's bucket or Forge's universal bucket by its fluid's fill sound, so a
	 * modded lava sounds as lava where its mod says so.
	 */
	@Nullable
	static SoundEvent bucketSound(@Nonnull final ItemStack stack) {
		final Item item = stack.getItem();
		if (item == Items.LAVA_BUCKET)
			return SoundEvents.ITEM_BUCKET_FILL_LAVA;
		if (item == Items.WATER_BUCKET || item instanceof ItemBucketMilk)
			return SoundEvents.ITEM_BUCKET_FILL;
		if (item != Items.BUCKET && (item instanceof ItemBucket || item instanceof UniversalBucket)) {
			try {
				final FluidStack fluid = FluidUtil.getFluidContained(stack);
				if (fluid != null && fluid.getFluid() != null)
					return fluid.getFluid().getFillSound(fluid);
			} catch (final RuntimeException e) {
				// A mod's bucket that can't say what is in it (or Forge's capabilities not set up: unit tests)
			}
		}
		return null;
	}
}
