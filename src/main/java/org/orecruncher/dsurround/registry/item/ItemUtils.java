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

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.lib.Lifetime;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

import net.minecraft.item.Item;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ItemUtils {

	/**
	 * Each item's IItemData, kept by identity in a map the item registry fills as it loads, as 26.3 caches in maps. It
	 * was a field mixed into Item, reached by casting the item, and a miss reloaded the whole registry; an item the
	 * registry didn't load is now sorted by its class as it is first met. Read and written on the client thread only.
	 */
	@Lifetime(value = Lifetime.Scope.GAME, note = "one an item")
	private static final Reference2ObjectOpenHashMap<Item, IItemData> DATA = new Reference2ObjectOpenHashMap<>(1024);

	@Nonnull
	public static IItemData getItemData(@Nonnull final Item item) {
		final IItemData data = DATA.get(item);
		return data != null ? data : RegistryManager.ITEMS.resolve(item);
	}

	static void setItemData(@Nonnull final Item item, @Nonnull final IItemData data) {
		DATA.put(item, data);
	}

	static void clear() {
		DATA.clear();
	}
}
