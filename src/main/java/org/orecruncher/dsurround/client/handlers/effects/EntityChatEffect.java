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
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySpeechData;
import org.orecruncher.dsurround.capabilities.speech.ISpeechData;
import org.orecruncher.dsurround.capabilities.speech.SpeechDuration;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.registry.effect.EntityChat;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.random.XorShiftRandom;

import com.google.common.collect.ImmutableList;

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
 */
@SideOnly(Side.CLIENT)
public class EntityChatEffect extends EntityEffect {

	private static final ResourceLocation SPLASH_TEXT = new ResourceLocation("texts/splashes.txt");
	private static final ObjectArray<String> minecraftSplashText = new ObjectArray<>();

	// Read on first use, then again with the entity effects' configs (FxHandler)
	private static volatile EntityChat lines;

	static {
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

	/**
	 * What the entity says, if anything
	 */
	@Nullable
	static EntityChat.Chatter chatterFor(@Nonnull final Entity entity) {
		if (entity instanceof EntityPlayer)
			return null;
		return lines().chatterFor(entityId(entity));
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
			final ISpeechData data = CapabilitySpeechData.getCapability(subject);
			if (data != null) {
				final String message = textOf(this.chatter.pick(random), random);
				if (message != null)
					data.addMessage(message, SpeechDuration.ticksFor(message));
			}
			genNextChatTime();
		}

	}

	public void genNextChatTime() {
		getState().subject().ifPresent(e -> this.nextChat = getWorldTicks(e) + this.chatter.nextInterval(random));
	}

	public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (@Nonnull final Entity e,
			@Nonnull final EntityEffectInfo eei) -> eei.effects.contains("chat") && !(e instanceof EntityVillager)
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
