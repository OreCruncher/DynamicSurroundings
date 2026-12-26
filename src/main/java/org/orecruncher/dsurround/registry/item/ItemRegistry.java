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

package org.orecruncher.dsurround.registry.item;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.item.ItemBehavior.Classification;
import org.orecruncher.dsurround.registry.item.compat.ItemDataProducer;
import org.orecruncher.lib.ItemStackUtil;
import org.orecruncher.lib.MCHelper;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ItemRegistry extends Registry {

	// https://www.regexplanet.com/advanced/java/index.html

	// Pattern for matching Java class names
	private static final String ID_PATTERN = "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*";
	private static final Pattern FQCN = Pattern.compile(ID_PATTERN + "(\\." + ID_PATTERN + ")*");

	// Pattern for matching ItemStack names
	private static final Pattern ITEM_PATTERN = Pattern.compile("([\\w\\-]+:[\\w\\.\\-/]+)[:]?(\\d+|\\*)?(\\{.*\\})?");

	private static final int SET_CAPACITY = 64;
	private static final int MAP_CAPACITY = 256;

	private SimpleItemData NONE_DATA;

	private EnumMap<ItemClass, Set<Class<?>>> classMap;
	private Map<Item, IItemData> items;
	// The items the configs name, and the class each is named under: kept for the item dump
	private final Map<Item, ItemClass> named = new IdentityHashMap<>(MAP_CAPACITY);

	public ItemRegistry() {
		super("Item Registry");
	}

	@Override
	protected void preInit() {
		this.classMap = new EnumMap<>(ItemClass.class);
		this.items = new IdentityHashMap<>(MAP_CAPACITY);
		this.named.clear();
		this.NONE_DATA = SimpleItemData.CACHE.get(ItemClass.NONE);

		ItemUtils.clear();
		Item.REGISTRY.iterator().forEachRemaining(item -> ItemUtils.setItemData(item, this.NONE_DATA));
		ItemUtils.setItemData(Items.AIR, SimpleItemData.CACHE.get(ItemClass.EMPTY));

		for (final ItemClass ic : ItemClass.values())
			this.classMap.put(ic, new ReferenceOpenHashSet<>(SET_CAPACITY));
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		for (final Entry<String, List<String>> entry : cfg.items.entrySet()) {
			process(entry.getValue(), entry.getKey());
		}
	}

	@Override
	protected void postInit() {

		// Iterate through the list of registered Items to see
		// if we know about them, or can infer based on class
		// matching.
		for (Item item : Item.REGISTRY) {
			if (!this.items.containsKey(item)) {
				final IItemData data = guardedData(item);
				if (data != null)
					this.items.put(item, data);
			}
		}

		// Set the cached field on the Item object with the data
		this.items.forEach(ItemUtils::setItemData);

		// Free up resources that are no longer needed; the classes are kept for the items met later (resolve)
		this.items = null;
	}

	/**
	 * An item the registry didn't load (registered after it did): sorted by its class as it is first met, and kept
	 */
	@Nonnull
	public IItemData resolve(@Nonnull final Item item) {
		final IItemData found = this.classMap == null ? null : guardedData(item);
		final IItemData data = found == null ? this.NONE_DATA : found;
		ItemUtils.setItemData(item, data);
		return data;
	}

	/**
	 * An item's data, or null for one of no class. Sorting an item asks the mod's code what it does (its use action,
	 * whether it is a shield, its tool classes and attributes, on a stack with no NBT), which may throw: that item is of
	 * no class, logged, and the rest are sorted. Unguarded, one throw in postInit ended it, and no item had its data
	 */
	@Nullable
	private IItemData guardedData(@Nonnull final Item item) {
		try {
			final ItemClass ic = resolveClass(item).type;
			return ic == ItemClass.NONE ? null : ItemDataProducer.create(item, ic);
		} catch (final VirtualMachineError e) {
			throw e;
		} catch (final Throwable t) {
			final String message = String.format("Item %s couldn't be sorted for its sounds; it sounds as an item of no class",
					item.getRegistryName());
			ModBase.log().warn("%s: %s", message, t);
			FailSafes.logged(message);
			return null;
		}
	}

	/**
	 * An item's class, and why, in the 26.x line's order: what the item configs say (an item's name, then its Java
	 * class, where 26.x has its tags), then what it does (ItemBehavior), then a piece of armor's class by its equip
	 * sound, else none
	 */
	@Nonnull
	private Classification resolveClass(@Nonnull final Item item) {
		final ItemClass byName = this.named.get(item);
		if (byName != null)
			return new Classification(byName, "named in the item configs");
		for (final ItemClass ic : ItemClass.values()) {
			final Set<Class<?>> itemSet = this.classMap.get(ic);
			if (doesBelong(itemSet, item))
				return new Classification(ic, "its Java class is in the item configs");
		}
		final ItemStack stack;
		try {
			stack = new ItemStack(item);
		} catch (final Throwable t) {
			return new Classification(ItemClass.NONE, "it can't be made into a stack");
		}
		final Classification byBehavior = ItemBehavior.explain(stack);
		if (byBehavior.type != ItemClass.NONE)
			return byBehavior;
		final Classification byArmor = ItemBehavior.armor(stack);
		if (byArmor != null)
			return byArmor;
		return new Classification(ItemClass.NONE, "not in the item configs, and " + byBehavior.reason);
	}

	/**
	 * An item's class and why, for the item dump
	 */
	@Nonnull
	public Classification explain(@Nonnull final Item item) {
		if (item == Items.AIR)
			return new Classification(ItemClass.EMPTY, "air");
		if (this.classMap == null)
			return new Classification(ItemClass.NONE, "the registry isn't loaded");
		try {
			return resolveClass(item);
		} catch (final VirtualMachineError e) {
			throw e;
		} catch (final Throwable t) {
			return new Classification(ItemClass.NONE, "sorting it threw " + t);
		}
	}

	private boolean doesBelong(@Nonnull final Set<Class<?>> itemSet, @Nonnull final Item item) {

		final Class<?> itemClass = item.getClass();

		// If the item is in the collection already, return
		if (itemSet.contains(itemClass))
			return true;

		// Need to iterate to see if an item is a sub-class of an existing
		// item in the list.
		final Optional<Class<?>> result = itemSet.stream().filter(c -> c.isAssignableFrom(itemClass)).findFirst();
		if (result.isPresent()) {
			itemSet.add(itemClass);
			return true;
		}
		return false;
	}

	private void process(@Nullable final List<String> items, @Nonnull final String itemClass) {
		if (items == null || items.isEmpty())
			return;

		// The food class is gone, as in the 26.x line: food sounds as any item with no class (a pack's old list of it)
		if ("FOOD".equals(itemClass))
			return;

		final ItemClass ic;
		try {
			ic = ItemClass.valueOf(itemClass);
		} catch (final IllegalArgumentException e) {
			// A pack's typo would otherwise stop the whole registry loading
			ModBase.log().warn("Unknown item class [%s] in configuration, its items left out", itemClass);
			return;
		}

		final Set<Class<?>> theList = this.classMap.get(ic);

		for (final String c : items) {
			// If its not a like match it has to be a concrete item
			Matcher match = ITEM_PATTERN.matcher(c);
			if (match.matches()) {
				final String itemName = match.group(1);
				final Item item = MCHelper.getItemByName(itemName);
				if (item != null) {
					this.named.put(item, ic);
					this.items.put(item, ItemDataProducer.create(item, ic));
				} else {
					ModBase.log().warn("Cannot locate item [%s] for ItemRegistry", c);
				}
			} else {
				match = FQCN.matcher(c);
				if (match.matches()) {
					try {
						// If we don't have an Item assume its a class name. If it is an item
						// we want that class.
						final Class<?> clazz = Class.forName(c, false, ItemRegistry.class.getClassLoader());
						theList.add(clazz);
					} catch (@Nonnull final ClassNotFoundException e) {
						ModBase.log().warn("Cannot locate class '%s' for ItemRegistry", c);
					}
				} else {
					ModBase.log().warn("Unrecognized pattern '%s' for ItemRegistry", c);
				}
			}
		}
	}

	@Nonnull
	public IItemData getItemClass(@Nonnull final ItemStack stack) {
		return ItemStackUtil.isValidItemStack(stack) ? ItemUtils.getItemData(stack.getItem()) : this.NONE_DATA;
	}

}
