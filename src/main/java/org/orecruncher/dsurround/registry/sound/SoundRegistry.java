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

package org.orecruncher.dsurround.registry.sound;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.ModOptions.Trace;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.sound.ConfigSoundInstance;
import org.orecruncher.dsurround.client.sound.FootstepSounds;
import org.orecruncher.dsurround.client.sound.SoundBuilder;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.sound.Sounds;
import org.orecruncher.dsurround.client.sound.VolumeCategories;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;
import org.orecruncher.dsurround.config.SoundAction;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.lib.RuleGuard;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;
import org.orecruncher.lib.compat.PositionedSoundUtil;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class SoundRegistry extends Registry {

	private static final ResourceLocation THUNDER = new ResourceLocation("minecraft:entity.lightning.thunder");

	public static final float DEFAULT_SOUNDFACTOR = 1F;

	private final Set<ResourceLocation> blockedSounds = new ObjectOpenHashSet<>(32);
	private final Object2IntOpenHashMap<ResourceLocation> soundCull = new Object2IntOpenHashMap<>(32);
	private final Object2FloatOpenHashMap<ResourceLocation> volumeControl = new Object2FloatOpenHashMap<>(32);
	private final Map<ResourceLocation, SoundMetadata> soundMetadata = new Object2ObjectOpenHashMap<>();
	private final Map<ResourceLocation, SoundEvent> myRegistry = new Object2ObjectOpenHashMap<>();
	private final SoundMappings soundMappings = new SoundMappings();
	// The sound factories, for what plays one as it goes (the world actors); a later config's replaces
	private final Map<ResourceLocation, SoundFactory> soundFactories = new Object2ObjectOpenHashMap<>();

	public SoundRegistry() {
		super("Sound Registry");
		this.volumeControl.defaultReturnValue(DEFAULT_SOUNDFACTOR);
	}

	@Override
	protected void preInit() {
		this.soundMetadata.clear();
		this.myRegistry.clear();
		this.soundMappings.clear();
		this.soundFactories.clear();

		bakeSoundRegistry();

		applySoundSettings();
	}

	/**
	 * Reads the individual sound settings ({@code soundOptions.soundSettings}) into the tables of sounds culled,
	 * blocked and turned up or down, in place of what they held: as the registry loads, and from the sound settings
	 * screen's Done (posting the config changed events there reloaded every registry, 2-3 s on the client thread in
	 * RLCraft, most of it the tags). Client thread.
	 *
	 * @return whether the sounds blocked changed: the biome, block and music rules leave a blocked sound out as they
	 *         load (the mod's own sounds skip the check as they play), so the registries must load again for them
	 */
	public boolean applySoundSettings() {
		final Set<ResourceLocation> before = new ObjectOpenHashSet<>(this.blockedSounds);
		applySoundSettings(ModOptions.soundOptions.soundSettings, ModOptions.soundSystem.cullInterval, this.blockedSounds,
				this.soundCull, this.volumeControl, problem -> ModBase.log().warn("%s", problem));
		return !before.equals(this.blockedSounds);
	}

	/**
	 * The settings' lines read into the tables, each cleared first (for tests)
	 */
	static void applySoundSettings(@Nonnull final String[] lines, final int cullInterval,
			@Nonnull final Set<ResourceLocation> blocked, @Nonnull final Object2IntMap<ResourceLocation> cull,
			@Nonnull final Object2FloatMap<ResourceLocation> volume, @Nonnull final Consumer<String> problems) {
		blocked.clear();
		cull.clear();
		volume.clear();
		for (final String line : lines) {
			final IndividualSoundConfigEntry entry = IndividualSoundConfigEntry.parse(line, problems);
			if (entry == null)
				continue;
			final ResourceLocation res = entry.soundEventId;
			if (entry.action == SoundAction.CULL)
				cull.put(res, -cullInterval);
			else if (entry.action == SoundAction.BLOCK)
				blocked.add(res);
			if (entry.volumeScale != IndividualSoundConfigEntry.DEFAULT_VOLUME)
				volume.put(res, entry.volumeScale / 100F);
		}
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		//@formatter:off
		this.soundMetadata.putAll(
			cfg.sounds.entrySet().stream()
				.collect(
					Collectors.toMap(e -> new ResourceLocation(e.getKey()), e -> new SoundMetadata(e.getValue()))
				)
		);
		//@formatter:on

		RuleGuard.forEach(cfg.soundMappings, this.soundMappings::add,
				(m, t) -> ModBase.log().warn("Skipping sound mapping for %s in %s: %s", m.soundEvent, cfg.source,
						t.getMessage()));

		RuleGuard.forEach(cfg.soundFactories.entrySet(), e -> {
			final ResourceLocation location = new ResourceLocation(e.getKey());
			this.soundFactories.put(location, new SoundFactory(location, e.getValue()));
		}, (e, t) -> ModBase.log().warn("Skipping sound factory %s in %s: %s", e.getKey(), cfg.source, t.getMessage()));
	}

	/**
	 * A sound factory by its location (sound_factories.json), or null if there is none
	 */
	@Nullable
	public SoundFactory getSoundFactory(@Nonnull final ResourceLocation location) {
		return this.soundFactories.get(location);
	}

	@Override
	protected void complete() {
		// A mapping to a sound the game doesn't have would play nothing in place of the sound
		final List<ResourceLocation> missing = new ArrayList<>();
		this.soundMappings.all().forEach((event, sound) -> {
			if (!this.myRegistry.containsKey(sound)) {
				ModBase.log().warn("[%s] Sound mapping for %s names sound %s, which isn't registered; not mapped",
						getName(), event, sound);
				missing.add(event);
			}
		});
		missing.forEach(this.soundMappings::remove);

		// The category volumes: the sounds the metadata tags, and every block's step sound for the footsteps
		final Map<ResourceLocation, VolumeCategory> tagged = new HashMap<>();
		this.soundMetadata.forEach((sound, meta) -> {
			if (meta.getVolumeCategory() != null)
				tagged.put(sound, meta.getVolumeCategory());
		});
		VolumeCategories.rebuild(tagged);
		FootstepSounds.rebuild(tagged.entrySet().stream().filter(e -> e.getValue() == VolumeCategory.FOOTSTEPS)
				.map(Map.Entry::getKey).collect(Collectors.toList()));

		ModBase.log().info("[%s] %d sound events in private registry", getName(), this.myRegistry.size());
		ModBase.log().info("[%s] %d sound mappings", getName(), this.soundMappings.size());
	}

	private void bakeSoundRegistry() {
		// Every entry of the mod's own, from its jar
		final String asset = "/assets/" + ModInfo.RESOURCE_ID + "/sounds.json";
		try (final java.io.InputStream stream = SoundRegistry.class.getResourceAsStream(asset)) {
			if (stream == null)
				ModBase.log().warn("[%s] The mod's sounds.json (%s) isn't there", getName(), asset);
			else
				SoundMetadataConfig.readAll(stream).forEach((sound, meta) -> this.soundMetadata
						.put(new ResourceLocation(ModInfo.RESOURCE_ID, sound), new SoundMetadata(meta)));
		} catch (@Nonnull final Exception ex) {
			ModBase.log().error(String.format("[%s] Unable to read the mod's sounds.json", getName()), ex);
		}

		bakeOtherMetadata();

		SoundEngine.instance().getSoundRegistry().getKeys().forEach(rl -> this.myRegistry.put(rl, new SoundEvent(rl)));
	}

	// The keys of the mod's own in a sounds.json entry: a title, credits, a category volume
	private static final String[] MOD_KEYS = { "ds_title", "ds_credits", "credits", "ds_volume_category" };

	/**
	 * Whether a sounds.json entry carries any of the mod's own keys
	 */
	public static boolean carriesModKeys(@Nonnull final JsonObject entry) {
		for (final String key : MOD_KEYS)
			if (entry.has(key))
				return true;
		return false;
	}

	/**
	 * Every namespace's sounds.json from the resource manager, mods' and resource packs' (26.3's packs' music, with
	 * its titles and credits; a pack's own entries for the mod's sounds): only the entries carrying the mod's own
	 * keys, so the game's and other mods' sounds keep the categories they are guessed in. An entry without a category
	 * keeps the one the sound had (the mod's own), else is guessed as they are. A later pack's entry replaces an
	 * earlier one's.
	 */
	private void bakeOtherMetadata() {
		final Minecraft mc = Minecraft.getMinecraft();
		if (mc == null || mc.getResourceManager() == null)
			return;
		final IResourceManager manager = mc.getResourceManager();
		final Gson gson = new Gson();
		for (final String domain : manager.getResourceDomains()) {
			final List<IResource> files;
			try {
				files = manager.getAllResources(new ResourceLocation(domain, "sounds.json"));
			} catch (final Exception e) {
				continue;
			}
			for (final IResource file : files) {
				try (final IResource r = file;
						final Reader reader = new InputStreamReader(r.getInputStream(), StandardCharsets.UTF_8)) {
					final JsonElement root = new JsonParser().parse(reader);
					if (!root.isJsonObject())
						continue;
					for (final Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
						if (!e.getValue().isJsonObject() || !carriesModKeys(e.getValue().getAsJsonObject()))
							continue;
						final ResourceLocation id = new ResourceLocation(domain, e.getKey());
						final SoundMetadataConfig cfg = gson.fromJson(e.getValue(), SoundMetadataConfig.class);
						if (!e.getValue().getAsJsonObject().has("category")) {
							final SoundMetadata had = this.soundMetadata.get(id);
							cfg.category = had != null ? had.getCategory().getName() : estimateCategory(id).getName();
						}
						this.soundMetadata.put(id, new SoundMetadata(cfg));
					}
				} catch (final Exception ex) {
					ModBase.log().warn("[%s] Unable to read the sound metadata in %s's sounds.json (%s): %s", getName(),
							domain, file.getResourcePackName(), ex.getMessage());
				}
			}
		}
	}

	@Nonnull
	public SoundEvent getSound(final ResourceLocation sound) {
		final SoundEvent evt = this.myRegistry.get(sound);
		if (evt == null) {
			ModBase.log().warn("Cannot find sound that should be registered [%s]", sound.toString());
			return new SoundEvent(sound);
		}
		return evt;
	}

	public boolean isSoundBlocked(@Nonnull final ResourceLocation sound) {
		return this.blockedSounds.contains(sound);
	}

	public float getVolumeScale(@Nonnull final ISound sound) {
		return sound instanceof ConfigSoundInstance ? 1F
				: this.volumeControl.getFloat(sound.getSoundLocation());
	}

	@Nullable
	public SoundMetadata getSoundMetadata(@Nullable final ResourceLocation resource) {
		return resource != null  ? this.soundMetadata.get(resource) : null;
	}

	/**
	 * The category a sound plays in: its metadata's (the mod's sounds, and those a config gives metadata), else
	 * worked out from its id. Ported from the 26.x line's SoundLibrary.getSoundCategory.
	 */
	@Nonnull
	public SoundCategory getSoundCategory(@Nonnull final ResourceLocation sound) {
		final SoundMetadata metadata = this.soundMetadata.get(sound);
		return metadata != null ? metadata.getCategory() : estimateCategory(sound);
	}

	/**
	 * A sound's likely category from its id, for a sound with no metadata. The 26.x line's, with 1.12.2's record
	 * sounds (record.cat) on the Jukebox/Note Blocks slider.
	 */
	@Nonnull
	public static SoundCategory estimateCategory(@Nonnull final ResourceLocation sound) {
		final String path = sound.getResourcePath();
		if (path.startsWith("music"))
			return SoundCategory.MUSIC;
		if (path.startsWith("record"))
			return SoundCategory.RECORDS;
		if (path.startsWith("footsteps."))
			return SoundCategory.PLAYERS;
		if (path.startsWith("block"))
			return SoundCategory.BLOCKS;
		if (path.startsWith("entity") && path.endsWith("step"))
			return SoundCategory.NEUTRAL;
		if (path.startsWith("entity"))
			return SoundCategory.HOSTILE;
		if (path.startsWith("weather"))
			return SoundCategory.WEATHER;
		// Including "ambient" sounds
		return SoundCategory.AMBIENT;
	}

	private boolean isSoundCulledLogical(@Nonnull final ResourceLocation res) {
		if (ModOptions.soundSystem.cullInterval > 0) {
			// Get the last time the sound was seen
			if (this.soundCull.containsKey(res)) {
				final int lastOccurance = this.soundCull.getInt(res);
				final int currentTick = EnvironState.getTickCounter();
				// The tick counter starts over each connect, so a time ahead of it is from
				// an earlier session
				final int elapsed = currentTick - lastOccurance;
				if (elapsed >= 0 && elapsed < ModOptions.soundSystem.cullInterval) {
					return true;
				} else {
					// Set when it happened and fall through for remapping and stuff
					this.soundCull.put(res, currentTick);
				}
			}
		}
		return false;
	}

	private boolean blockSoundProcess(@Nonnull final ResourceLocation res) {
		return isSoundBlocked(res) || isSoundCulledLogical(res);
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public void soundPlay(@Nonnull final PlaySoundEvent e) {
		// Don't mess with our ConfigSoundInstance instances from the config
		// menu
		final ISound theSound = e.getSound();
		if (theSound == null || theSound instanceof ConfigSoundInstance)
			return;

		// Check to see if we need to block sound processing
		final ResourceLocation soundResource = theSound.getSoundLocation();
		if (blockSoundProcess(soundResource)) {
			e.setResultSound(null);
			return;
		}

		// Check to see if the sound is mapped to another. Thunder has its own switch, as the 26.x line's
		if (!(THUNDER.equals(soundResource) ? ModOptions.soundOptions.replaceThunderSounds : ModOptions.soundOptions.remapSounds))
			return;
		final ResourceLocation mapped = this.soundMappings.get(soundResource);
		// A sound blocked in the sound settings isn't played in place of another: the original plays
		if (mapped == null || isSoundBlocked(mapped) || !(theSound instanceof PositionedSound))
			return;
		final PositionedSound sound = (PositionedSound) theSound;

		if (mapped.equals(Sounds.THUNDER.getSound().getSoundName())) {
			// Our thunder at the Thunder Volume option's volume, for thunder heard from afar (vanilla's lightning
			// plays it at 10000); quieter thunder is left alone
			if (PositionedSoundUtil.getVolume(sound) > 16) {
				final BlockPos pos = new BlockPos(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
				e.setResultSound(Sounds.THUNDER.createSoundAt(pos).setVolume(ModOptions.soundOptions.thunderVolume));
				ModBase.log().debug(Trace.SOUND_PLAY, "Sound mapping: %s played as %s", soundResource, mapped);
			}
			return;
		}

		// In the place of the sound it replaces: its position, volume, pitch and category
		e.setResultSound(SoundBuilder.builder(getSound(mapped)).from(sound).build());
		ModBase.log().debug(Trace.SOUND_PLAY, "Sound mapping: %s played as %s", soundResource, mapped);
	}
}
