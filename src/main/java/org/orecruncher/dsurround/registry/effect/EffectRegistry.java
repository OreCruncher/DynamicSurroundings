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
package org.orecruncher.dsurround.registry.effect;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.EntityConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.tags.TagRegistry;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Each entity class's effects and footstep variator. The effects come from the entity tags, as the 26.x line's
 * EntityEffectLibrary has them ({@link EntityEffectType#getTags()}), and from an entities.json "effects" list
 * (mods' files and players' from before the tags: each word puts the entity in that effect, "chat" passed over, as
 * entity_chat.json's lines alone make a mob speak). The variator comes from entities.json.
 * <p>
 * Unlike 26.x, an entity no effect tag or entities.json entry names takes the effects of the nearest class it comes
 * from that one names, and the variator of the nearest with an entities.json entry: 1.12.2's mod mobs mostly come
 * from the game's (a mod's zombie from EntityZombie), and have always had its effects this way.
 */
@SideOnly(Side.CLIENT)
public class EffectRegistry extends Registry {

	public static final EntityEffectInfo DEFAULT = new EntityEffectInfo();

	protected final Map<Class<? extends Entity>, EntityEffectInfo> effects = new Reference2ObjectOpenHashMap<>();
	protected EntityEffectInfo playerEffects = DEFAULT;

	// From entities.json, as the files are read: the effects each lists, and the variator
	private final Map<Class<? extends Entity>, Set<EntityEffectType>> listed = new HashMap<>();
	private final Map<Class<? extends Entity>, String> variators = new HashMap<>();
	// For /dsdump entities: the class that named the effects each class took, where it isn't the class itself
	private final Map<Class<?>, Class<?>> effectsFrom = new HashMap<>();

	public EffectRegistry() {
		super("Effects Registry");
	}

	@Override
	protected void preInit() {
		this.playerEffects = DEFAULT;
		this.effects.clear();
		this.listed.clear();
		this.variators.clear();
		this.effectsFrom.clear();
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		for (final Entry<String, EntityConfig> e : cfg.entities.entrySet()) {
			final String entityName = e.getKey();
			final EntityConfig config = e.getValue();
			final Class<? extends Entity> clazz = classOf(entityName);
			if (clazz == null) {
				ModBase.log().warn("Unrecognized resource name for entity: %s", entityName);
				continue;
			}
			final Set<EntityEffectType> types = this.listed.computeIfAbsent(clazz,
					k -> EnumSet.noneOf(EntityEffectType.class));
			for (final String word : config.effects.split(",")) {
				if (word.trim().isEmpty())
					continue;
				final EntityEffectType type = EntityEffectType.byOldName(word);
				if (type != null)
					types.add(type);
				else if (!EntityEffectType.OLD_CHAT.equalsIgnoreCase(word.trim()))
					ModBase.log().warn("Unknown effect '%s' for entity %s", word.trim(), entityName);
			}
			this.variators.put(clazz, config.variator);
		}
	}

	@Nullable
	private static Class<? extends Entity> classOf(@Nonnull final String entityName) {
		if ("minecraft:player".equals(entityName) || "player".equals(entityName))
			return EntityPlayer.class;
		return EntityList.getClassFromName(entityName);
	}

	@Override
	protected void postInit() {
		final TagRegistry tags = RegistryManager.TAGS;
		final List<Class<? extends Entity>> classes = new ArrayList<>();
		classes.add(EntityPlayer.class);
		for (final ResourceLocation r : EntityList.getEntityNameList()) {
			final Class<? extends Entity> clazz = EntityList.getClass(r);
			if (clazz != null)
				classes.add(clazz);
		}

		// What names each class itself: the effect tags it is in, and entities.json
		final Map<Class<?>, Set<EntityEffectType>> named = new HashMap<>(this.listed);
		for (final Class<? extends Entity> clazz : classes) {
			for (final EntityEffectType type : EntityEffectType.values())
				for (final String tag : type.getTags())
					if (tags != null && tags.is(tag, clazz))
						named.computeIfAbsent(clazz, k -> EnumSet.noneOf(EntityEffectType.class)).add(type);
		}

		// Each class takes what names it, or else the nearest class it comes from that something names. It took the
		// first assignable class in a map's hash order before, so a mod's entity under two configured classes could
		// take either, from one run to the next.
		for (final Class<? extends Entity> clazz : classes) {
			final Set<EntityEffectType> types = nearest(clazz, named);
			final Class<?> from = nearestClass(clazz, named);
			if (from != null && from != clazz)
				this.effectsFrom.put(clazz, from);
			final String variator = nearest(clazz, this.variators);
			final EntityEffectInfo info = (types == null || types.isEmpty()) && variator == null ? DEFAULT
					: new EntityEffectInfo(types == null ? EnumSet.noneOf(EntityEffectType.class) : types,
							variator == null ? EntityEffectInfo.DEFAULT_VARIATOR : variator);
			if (clazz == EntityPlayer.class)
				this.playerEffects = info;
			else
				this.effects.put(clazz, info);
		}
	}

	@Nullable
	private static <T> T nearest(@Nonnull final Class<?> clazz, @Nonnull final Map<?, T> map) {
		for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
			final T found = map.get(c);
			if (found != null)
				return found;
		}
		return null;
	}

	@Nullable
	private static Class<?> nearestClass(@Nonnull final Class<?> clazz, @Nonnull final Map<?, ?> map) {
		for (Class<?> c = clazz; c != null; c = c.getSuperclass())
			if (map.containsKey(c))
				return c;
		return null;
	}

	@Override
	protected void complete() {
		if (ModOptions.diagnostics.enableDebugLogging) {
			// Iterate through the registered entities to see how they match up against
			// the config.
			ModBase.log().info("Entity Effect Configuration");
			ModBase.log().info("===========================");
			ModBase.log().info("minecraft:player = %s", this.playerEffects.toString());
			for (final ResourceLocation r : EntityList.getEntityNameList()) {
				final Class<?> clazz = EntityList.getClass(r);
				if (clazz != null) {
					final EntityEffectInfo info = this.effects.getOrDefault(clazz, DEFAULT);
					ModBase.log().info("%s = %s", r.toString(), info.toString());
				}
			}
		}
	}

	@Nonnull
	public EntityEffectInfo getEffects(@Nonnull final Entity entity) {
		if (entity instanceof EntityPlayer)
			return this.playerEffects;
		return this.effects.getOrDefault(entity.getClass(), DEFAULT);
	}

	/**
	 * An entity type's effects, by its class (a player's for EntityPlayer)
	 */
	@Nonnull
	public EntityEffectInfo getEffects(@Nonnull final Class<? extends Entity> entity) {
		if (entity == EntityPlayer.class)
			return this.playerEffects;
		return this.effects.getOrDefault(entity, DEFAULT);
	}

	/**
	 * The class whose tags or entities.json entry gave an entity type its effects, when it took them from a class it
	 * comes from; null where its own did, or nothing did
	 */
	@Nullable
	public Class<?> effectsFrom(@Nonnull final Class<? extends Entity> entity) {
		return this.effectsFrom.get(entity);
	}

}
