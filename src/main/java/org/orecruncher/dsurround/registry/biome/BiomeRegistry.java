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

package org.orecruncher.dsurround.registry.biome;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.lib.RuleGuard;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.lib.math.MathStuff;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Biomes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class BiomeRegistry extends Registry {

	private static final int INSIDE_Y_ADJUST = 3;

	public static final FakeBiome UNDERGROUND = new FakeBiome("Underground");
	public static final FakeBiome PLAYER = new FakeBiome("Player");
	public static final FakeBiome UNDERWATER = new FakeBiome("Underwater");
	public static final FakeBiome UNDEROCEAN = new FakeBiome("UnderOCN");
	public static final FakeBiome UNDERDEEPOCEAN = new FakeBiome("UnderDOCN");
	public static final FakeBiome UNDERRIVER = new FakeBiome("UnderRVR");
	public static final FakeBiome OUTERSPACE = new FakeBiome("OuterSpace");
	public static final FakeBiome CLOUDS = new FakeBiome("Clouds");
	public static final FakeBiome VILLAGE = new FakeBiome("Village");
	public static final FakeBiome BATTLE_MUSIC = new FakeBiome("BattleMusic");

	public BiomeInfo UNDERGROUND_INFO;
	public BiomeInfo PLAYER_INFO;
	public BiomeInfo UNDERRIVER_INFO;
	public BiomeInfo UNDEROCEAN_INFO;
	public BiomeInfo UNDERDEEPOCEAN_INFO;
	public BiomeInfo UNDERWATER_INFO;

	public BiomeInfo VILLAGE_INFO;
	public BiomeInfo CLOUDS_INFO;
	public BiomeInfo OUTERSPACE_INFO;
	public BiomeInfo BATTLE_MUSIC_INFO;
	public BiomeInfo WTF_INFO;

	// This is for cases when the biome coming in doesn't make sense
	// and should default to something to avoid crap.
	private static final FakeBiome WTF = new WTFFakeBiome();

	private final Map<String, String> biomeAliases = new Object2ObjectOpenHashMap<>();
	// The aliased biomes and what each is an alias of, worked out once every config's aliases are in
	private Map<BiomeInfo, BiomeInfo> aliased = java.util.Collections.emptyMap();
	private final ObjectOpenHashSet<FakeBiome> theFakes = new ObjectOpenHashSet<>();
	// Every rule that compiled, in the order applied: for the biomes met later that weren't registered (resolve)
	private final List<Map.Entry<BiomeConfig, BiomeMatcher>> rules = new ArrayList<>();

	public BiomeRegistry() {
		super("Biome Registry");
	}

	@Override
	protected void preInit() {
		this.biomeAliases.clear();
		this.aliased = java.util.Collections.emptyMap();
		this.theFakes.clear();
		this.rules.clear();
		BiomeUtil.clearBiomeData();

		for (final String entry : ModOptions.generalOptions.biomeAliases) {
			final String[] parts = StringUtils.split(entry, "=");
			if (parts.length == 2) {
				this.biomeAliases.put(parts[0], parts[1]);
			}
		}

		ForgeRegistries.BIOMES.getValuesCollection().forEach(this::register);

		// Add our fake biomes
		register(UNDERWATER);
		register(UNDEROCEAN);
		register(UNDERDEEPOCEAN);
		register(UNDERRIVER);
		register(PLAYER);
		register(VILLAGE);
		register(UNDERGROUND);
		register(CLOUDS);
		register(OUTERSPACE);
		register(BATTLE_MUSIC);

		this.UNDERGROUND_INFO = resolve(UNDERGROUND);
		this.PLAYER_INFO = resolve(PLAYER);
		this.UNDERRIVER_INFO = resolve(UNDERRIVER);
		this.UNDEROCEAN_INFO = resolve(UNDEROCEAN);
		this.UNDERDEEPOCEAN_INFO = resolve(UNDERDEEPOCEAN);

		this.UNDERWATER_INFO = resolve(UNDERWATER);
		this.VILLAGE_INFO = resolve(VILLAGE);
		this.CLOUDS_INFO = resolve(CLOUDS);
		this.OUTERSPACE_INFO = resolve(OUTERSPACE);
		this.BATTLE_MUSIC_INFO = resolve(BATTLE_MUSIC);

		// WTF is a strange animal
		register(WTF);
		this.WTF_INFO = resolve(WTF);
	}

	/**
	 * Every config's aliases, before any rule is applied: taken a config at a time, an alias reached only the rules
	 * read after it, and the new layout's biome_aliases.json is read after its biomes.json, so none of them
	 */
	@Override
	protected void beforeConfigs(@Nonnull final Iterable<ModConfiguration> configs) {
		for (final ModConfiguration cfg : configs)
			// A bad entry costs only itself, not the whole registry
			RuleGuard.forEach(cfg.biomeAlias, this::registerBiomeAlias,
					(alias, t) -> ModBase.log().error("Skipping biome alias '" + alias + "'", t));
		this.aliased = resolveAliases(getCombinedStream());
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {

		final List<BiomeInfo> infoList = getCombinedStream();
		final Map<BiomeInfo, BiomeInfo> aliased = this.aliased;

		RuleGuard.forEach(cfg.biomes, c -> {
			final BiomeMatcher matcher = BiomeMatcher.getMatcher(c);
			this.rules.add(new AbstractMap.SimpleImmutableEntry<>(c, matcher));
			for (final BiomeInfo bi : infoList) {
				if (matcher.match(bi))
					bi.update(c);
			}
			// An aliased biome gets what the biome it is an alias of matches as well
			for (final Map.Entry<BiomeInfo, BiomeInfo> alias : aliased.entrySet())
				if (!matcher.match(alias.getKey()) && matcher.match(alias.getValue()))
					alias.getKey().update(c);
		}, (c, t) -> ModBase.log().error("Skipping biome entry with conditions '" + c.conditions + "'", t));

		addStormWind(infoList);

		// Make sure the default PLAINS biome is set. OTG can do some squirrelly things
		final ResourceLocation plainsLoc = new ResourceLocation("plains");
		final Biome plains = ForgeRegistries.BIOMES.getValue(plainsLoc);
		if (plains != null) {
			final BiomeInfo info = BiomeUtil.getBiomeData(plains);
			BiomeUtil.setBiomeData(Biomes.PLAINS, info);
		} else {
			ModBase.log().warn("Biome PLAINS cannot be found in Forge registry!");
		}
	}

	/**
	 * The storm wind, for each biome left with no wind of its own once every rule is in, as loud as the wind blows
	 * ({@code followsWind}). It was the first rule in mcp.json, and a later rule that starts a biome's sounds over (the
	 * jungles', the savannas', Traverse's, a pack's own) took it away: no wind in a thunderstorm there. Not in the
	 * Nether, the End or the mod's own fake biomes (underground, the clouds...).
	 */
	/**
	 * The game's music among the biomes' music choices, once every config's rules are in: init runs once a config
	 * file, and added there each biome had it as many times as there were files
	 */
	@Override
	protected void postInit() {
		GameMusicRule.addTo(getCombinedStream());
	}

	static void addStormWind(@Nonnull final List<BiomeInfo> infoList) {
		final SoundConfig config = new SoundConfig();
		config.sound = "dsurround:wind";
		config.conditions = "weather.isStormWind";
		config.followsWind = true;
		if (RegistryManager.SOUND != null && RegistryManager.SOUND.isSoundBlocked(new ResourceLocation(config.sound)))
			return;
		final SoundEffect wind = new SoundEffect.Builder(config).build();
		wind.compileConditions("the storm wind");
		for (final BiomeInfo bi : infoList) {
			if (bi.isFake() || bi.isBiomeType(BiomeDictionary.Type.NETHER) || bi.isBiomeType(BiomeDictionary.Type.END)
					|| bi.hasWindOfItsOwn())
				continue;
			bi.addComment("Storm wind, where the biome has no wind of its own: as loud as the wind blows");
			bi.addSound(wind);
		}
	}

	@Override
	protected void complete() {
		if (ModOptions.diagnostics.enableDebugLogging) {
			ModBase.log().info("*** BIOME REGISTRY ***");
			getCombinedStream().stream().sorted().map(Object::toString).forEach(ModBase.log()::info);
		}

		// Free memory because we no longer need
		this.biomeAliases.clear();
	}

	private void register(@Nonnull final Biome biome) {
		final BiomeHandler handler = new BiomeHandler(biome);
		final BiomeInfo info = new BiomeInfo(handler);
		BiomeUtil.setBiomeData(biome, info);
	}

	private void register(@Nonnull final IBiome biome) {
		if (biome.isFake()) {
			final FakeBiome fb = (FakeBiome) biome;
			final BiomeInfo info = new BiomeInfo(fb);
			fb.setBiomeData(info);
			this.theFakes.add(fb);
		}
	}

	/**
	 * A biome the registry didn't load (a mod's, made without being registered, as OTG can): worked out from the rules
	 * as it is first met, with the storm wind, and kept. Not the aliases, which name registered biomes
	 */
	@Nonnull
	public BiomeInfo resolve(@Nonnull final Biome biome) {
		BiomeInfo info;
		try {
			final BiomeInfo late = new BiomeInfo(new BiomeHandler(biome));
			for (final Map.Entry<BiomeConfig, BiomeMatcher> rule : this.rules) {
				try {
					if (rule.getValue().match(late))
						late.update(rule.getKey());
				} catch (final RuntimeException e) {
					ModBase.log().error("Skipping biome entry with conditions '" + rule.getKey().conditions + "'", e);
				}
			}
			addStormWind(Collections.singletonList(late));
			GameMusicRule.addTo(Collections.singletonList(late));
			ModBase.log().info("Biome [%s] wasn't registered when the biome registry loaded: worked out from the rules",
					biome.getRegistryName());
			info = late;
		} catch (final RuntimeException e) {
			ModBase.log().error("Unable to work out biome [" + biome.getRegistryName() + "]", e);
			info = this.WTF_INFO;
		}
		BiomeUtil.setBiomeData(biome, info);
		return info;
	}

	@Nullable
	private BiomeInfo resolve(@Nonnull final IBiome biome) {
		if (biome.isFake()) {
			final FakeBiome fb = (FakeBiome) biome;
			return fb.getBiomeData();
		}
		return null;
	}

	@Nonnull
	public BiomeInfo getPlayerBiome(@Nonnull final EntityPlayer player, final boolean getTrue) {
		final Biome biome = player.getEntityWorld().getBiome(new BlockPos(player.posX, 0, player.posZ));
		BiomeInfo info = BiomeUtil.getBiomeData(biome);

		if (!getTrue) {
			if (player.isInsideOfMaterial(Material.WATER)) {
				if (info.isRiver())
					info = this.UNDERRIVER_INFO;
				else if (info.isDeepOcean())
					info = this.UNDERDEEPOCEAN_INFO;
				else if (info.isOcean())
					info = this.UNDEROCEAN_INFO;
				else
					info = this.UNDERWATER_INFO;
			} else {
				final IDimensionInfo dimInfo = EnvironState.getDimensionInfo();
				final int theY = MathStuff.floor(player.posY);
				if ((theY + INSIDE_Y_ADJUST) <= dimInfo.getSeaLevel())
					info = this.UNDERGROUND_INFO;
				else if (theY >= dimInfo.getSpaceHeight())
					info = this.OUTERSPACE_INFO;
				else if (theY >= dimInfo.getCloudHeight())
					info = this.CLOUDS_INFO;
			}
		}

		return info;
	}

	/**
	 * The aliases (the options' and the configuration's), each biome with the biome it is an alias of, found by
	 * registry id or by name. They were read and never used after biomes came to be matched by scripts; the old
	 * matching by name let an alias match the other biome's entries, which this gives back
	 */
	@Nonnull
	private Map<BiomeInfo, BiomeInfo> resolveAliases(@Nonnull final List<BiomeInfo> infos) {
		final Map<BiomeInfo, BiomeInfo> resolved = new java.util.LinkedHashMap<>();
		for (final Map.Entry<String, String> entry : this.biomeAliases.entrySet()) {
			final BiomeInfo biome = find(infos, entry.getKey().trim());
			final BiomeInfo as = find(infos, entry.getValue().trim());
			if (biome == null || as == null) {
				ModBase.log().warn("Biome alias %s=%s: no biome %s", entry.getKey(), entry.getValue(),
						biome == null ? entry.getKey() : entry.getValue());
			} else if (biome != as) {
				resolved.put(biome, as);
			}
		}
		return resolved;
	}

	@javax.annotation.Nullable
	private static BiomeInfo find(@Nonnull final List<BiomeInfo> infos, @Nonnull final String idOrName) {
		for (final BiomeInfo info : infos)
			if (info.getKey().toString().equalsIgnoreCase(idOrName))
				return info;
		for (final BiomeInfo info : infos)
			if (info.getBiomeName().equalsIgnoreCase(idOrName))
				return info;
		return null;
	}

	private void registerBiomeAlias(@Nonnull final String alias, @Nonnull final String biome) {
		this.biomeAliases.put(alias, biome);
	}

	List<BiomeInfo> getCombinedStream() {
		final ArrayList<BiomeInfo> infos = new ArrayList<>();

		for (final Biome b : ForgeRegistries.BIOMES.getValuesCollection()) {
			final BiomeInfo info = BiomeUtil.getBiomeData(b);
			infos.add(info);
		}

		for (final FakeBiome b : this.theFakes) {
			final BiomeInfo info = b.getBiomeData();
			if (info != null) {
				infos.add(info);
			}
		}

		return infos;
	}
}
