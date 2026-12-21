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
package org.orecruncher.dsurround.client.handlers.effects;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySpeechData;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.effect.EntityChat;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.dsurround.registry.effect.LegacyChatLines;
import org.orecruncher.dsurround.registry.tags.TagRegistry;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.Translations;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.random.XorShiftRandom;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IResource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A mob saying a line now and then, in a speech bubble: what and how often from dsconfigs/entity_chat.json
 * ({@link EntityChat}), read again with the entity effects' configs.
 * <p>
 * RLMixins (in RLCraft) hooks this class as it was before entity_chat.json, for its "Chat Bubble Config
 * (DSurroundings)": it redirects the {@link Translations#load(String, String...)} called in the static initializer to
 * its own config/rlmixins/dsurround_chat.cfg, and calls {@link #setTimers(String, int, int)} as the initializer
 * returns, from dsurround_chat_time.cfg. Its mixin is required: without that method (4.1.0 at first) the game crashed
 * at the main menu. So both stay, in that shape, and what it hands over is read as the last entity_chat.json
 * ({@link LegacyChatLines}). Without RLMixins the load finds nothing and nothing calls setTimers.
 * {@code EntityChatLegacyHookTests} holds the shape: keep the names, the descriptor and the call in the initializer.
 */
@SideOnly(Side.CLIENT)
public class EntityChatEffect extends EntityEffect {

	private static final ResourceLocation SPLASH_TEXT = new ResourceLocation("texts/splashes.txt");
	@Lifetime(Lifetime.Scope.GAME)
	private static final ObjectArray<String> minecraftSplashText = new ObjectArray<>();

	// Read on first use, then again with the entity effects' configs (FxHandler)
	private static volatile EntityChat lines;

	// RLMixins' hook (the class comment): a folder that no longer exists, so this loads nothing unless redirected
	private static final String LEGACY_CHAT_ROOT = "/assets/dsurround/dsurround/data/chat/";
	private static final Translations legacyLines = new Translations();
	@Lifetime(Lifetime.Scope.GAME)
	private static final Map<String, int[]> legacyTimers = new LinkedHashMap<>();
	private static boolean legacyLogged;

	static {
		// Called here, in the static initializer, for RLMixins' redirect to find
		legacyLines.load(LEGACY_CHAT_ROOT, Translations.DEFAULT_LANGUAGE);

		try (final IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(SPLASH_TEXT)) {
			final BufferedReader reader = new BufferedReader(
					new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8));
			String s;
			while ((s = reader.readLine()) != null) {
				s = s.trim();
				if (!s.isEmpty())
					minecraftSplashText.add(s);
			}
		} catch (final Throwable t) {
			// Squids then don't repeat the game's splash texts
			ModBase.log().debug("Unable to read the game's splash texts: %s", t.toString());
		}
	}

	/**
	 * RLMixins' timers (the class comment): a mob, by its entity id's path, speaks every base ticks plus up to random
	 * more. Called as the static initializer returns; keep the name and descriptor.
	 */
	static void setTimers(@Nonnull final String entity, final int base, final int random) {
		legacyTimers.put(entity.trim().toLowerCase(Locale.ROOT), new int[] { base, random });
	}

	/**
	 * What RLMixins handed over, as an entity_chat.json's contents, or null for nothing
	 */
	@Nullable
	private static JsonObject legacySource(@Nonnull final Consumer<String> problems) {
		final Map<String, String> entries = new LinkedHashMap<>();
		legacyLines.forAll(entry -> {
			if (entry != null)
				entries.put(entry.getKey(), entry.getValue());
			return true;
		});
		return LegacyChatLines.toSource(entries, legacyTimers,
				problem -> problems.accept("[rlmixins] dsurround_chat.cfg: " + problem));
	}

	@Nonnull
	static EntityChat lines() {
		EntityChat result = lines;
		if (result == null)
			lines = result = load();
		return result;
	}

	/**
	 * Reads the files again: a resource pack change or a config reload
	 */
	public static void reload() {
		lines = load();
	}

	@Nonnull
	private static EntityChat load() {
		final Consumer<String> problems = message -> ModBase.log().warn("[Entity Chat] %s", message);
		try {
			final Path folder = ModBase.dataDirectory() == null ? null
					: ModBase.dataDirectory().toPath().resolve("configs");
			final List<EntityChat.Source> sources = new ArrayList<>();
			for (final ConfigFile file : ConfigFiles.find(EntityChat.FILE_NAME, GameConfigSources.client(problems),
					folder, problems))
				sources.add(new EntityChat.Source(file.namespace(), ConfigReader.parse(file,
						problem -> problems.accept("[" + file.namespace() + "] " + EntityChat.FILE_NAME + " ("
								+ file.source() + "): " + problem))));
			// Last, so it replaces the lines of the mobs it names, as it replaced the old ones
			final JsonObject legacy = legacySource(problems);
			if (legacy != null) {
				sources.add(new EntityChat.Source("rlmixins", legacy));
				if (!legacyLogged) {
					legacyLogged = true;
					ModBase.log().info("[Entity Chat] lines and timing for %d mobs from RLMixins' Chat Bubble Config",
							legacy.size());
				}
			}
			final EntityChat result = EntityChat.load(sources, problems);
			ModBase.log().debug("[Entity Chat] lines for %d mobs loaded", result.chatters().size());
			return result;
		} catch (final VirtualMachineError e) {
			throw e;
		} catch (final Throwable t) {
			ModBase.log().error("Unable to read the entity chat lines", t);
			return EntityChat.NONE;
		}
	}

	/**
	 * The entity's id as entity_chat.json keys it, or null for one with none (a player)
	 */
	@Nullable
	static String entityId(@Nonnull final Entity entity) {
		final ResourceLocation key = EntityList.getKey(entity);
		return key == null ? null : key.toString();
	}

	// Each entity type in several tags with lines, logged once
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one an entity class, each logged once")
	private static final Set<Class<?>> SEVERAL_LOGGED = new HashSet<>();

	/**
	 * What the entity says, if anything: its id's lines, or its entity tags' (exactly its class's tags)
	 */
	@Nullable
	static EntityChat.Chatter chatterFor(@Nonnull final Entity entity) {
		if (entity instanceof EntityPlayer)
			return null;
		final Class<? extends Entity> type = entity.getClass();
		final TagRegistry tags = RegistryManager.TAGS;
		return lines().chatterFor(entityId(entity), tag -> tags != null && tags.is(tag, type), several -> {
			if (SEVERAL_LOGGED.add(type))
				ModBase.log().warn("[Entity Chat] %s is in several tags with lines (%s): it speaks the first's",
						entityId(entity), String.join(", ", several));
		});
	}

	/**
	 * For /dsdump entities: what an entity type's lines are keyed by in entity_chat.json (its id, or the first #tag it
	 * is in that has lines, as chatterFor picks), with the number of lines; null where it has none
	 */
	@Nullable
	public static String chatSourceOf(@Nullable final String entityId, @Nonnull final Class<? extends Entity> type) {
		final EntityChat chat = lines();
		final EntityChat.Chatter own = chat.chatterFor(entityId);
		if (own != null)
			return entityId + " (" + own.texts().size() + " lines)";
		final TagRegistry tags = RegistryManager.TAGS;
		if (tags == null)
			return null;
		for (final Map.Entry<String, EntityChat.Chatter> entry : chat.chatters().entrySet()) {
			final String key = entry.getKey();
			if (key.charAt(0) == '#' && tags.is(key.substring(1), type))
				return key + " (" + entry.getValue().texts().size() + " lines)";
		}
		return null;
	}

	/**
	 * A line's text to show: a language key translated, or the text as it is written. Null for a splash text the game
	 * didn't have.
	 */
	@Nullable
	static String textOf(@Nullable final String line, @Nonnull final Random random) {
		if (line == null)
			return minecraftSplashText.isEmpty() ? null
					: minecraftSplashText.get(random.nextInt(minecraftSplashText.size()));
		return I18n.hasKey(line) ? I18n.format(line) : line;
	}

	protected static final Random random = XorShiftRandom.current();

	protected final EntityChat.Chatter chatter;
	protected long nextChat;

	public EntityChatEffect(@Nonnull final Entity entity, @Nonnull final EntityChat.Chatter chatter) {
		this.chatter = chatter;
		this.nextChat = getWorldTicks(entity) + this.chatter.nextInterval(random);
	}

	@Nonnull
	@Override
	public String name() {
		return "Entity Chat";
	}

	protected long getWorldTicks(final Entity e) {
		return e.getEntityWorld().getTotalWorldTime();
	}

	@Override
	public void update(@Nonnull final Entity subject) {
		if (!ModOptions.speechBubbles.enableEntityChat || !this.chatter.speaks())
			return;

		final long ticks = getWorldTicks(subject);
		final long delta = this.nextChat - ticks;
		if (delta <= 0) {
			final String message = textOf(this.chatter.pick(random), random);
			if (message != null)
				CapabilitySpeechData.addMessage(subject, message);
			genNextChatTime();
		}

	}

	public void genNextChatTime() {
		getState().subject().ifPresent(e -> this.nextChat = getWorldTicks(e) + this.chatter.nextInterval(random));
	}

	public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (@Nonnull final Entity e,
			@Nonnull final EntityEffectInfo eei) -> !(e instanceof EntityVillager)
					&& chatterFor(e) != null;

	public static class Factory implements IEntityEffectFactory {

		@Nonnull
		@Override
		public List<EntityEffect> create(@Nonnull final Entity entity) {
			final EntityChat.Chatter chatter = chatterFor(entity);
			return chatter == null ? ImmutableList.of() : ImmutableList.of(new EntityChatEffect(entity, chatter));
		}
	}

}
