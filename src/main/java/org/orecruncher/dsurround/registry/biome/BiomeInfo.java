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

package org.orecruncher.dsurround.registry.biome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.capabilities.season.TemperatureRating;
import org.orecruncher.dsurround.client.handlers.BiomeSoundEffectsHandler;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.config.ActorEntry;
import org.orecruncher.dsurround.config.ActorKind;
import org.orecruncher.dsurround.config.data.ActorConfig;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.traits.BiomeTraits;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.config.SoundType;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.Color;
import org.orecruncher.lib.MyUtils;
import org.orecruncher.lib.WeightTable;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.scripting.Script;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Lists;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class BiomeInfo implements Comparable<BiomeInfo> {

	private final static float DEFAULT_FOG_DENSITY = 0.4F;
	private final static Color DEFAULT_FOG_COLOR = new Color(64, 96, 64).asImmutable();
	private final static Color DEFAULT_DUST_COLOR = new Color(255, 234, 151).asImmutable();

	public final static int DEFAULT_SPOT_CHANCE = 1000 / BiomeSoundEffectsHandler.SCAN_INTERVAL;
	public final static SoundEffect[] NO_SOUNDS = {};

	protected final IBiome biome;

	protected boolean hasPrecipitation;
	protected boolean hasDust;
	protected boolean hasAurora;
	protected boolean hasFog;

	private Color dustColor = DEFAULT_DUST_COLOR;
	private Color fogColor = DEFAULT_FOG_COLOR;
	private float fogDensity = DEFAULT_FOG_DENSITY;
	private GroundFogDensity groundFog = GroundFogDensity.NONE;
	// How strong its heat haze is at its sunniest, 0 to 1 (heatHaze in the biome configs)
	private float heatHaze = 0F;
	// The world actors it gives (biomes.json's actors), each kind once, in the order first given
	private final List<ActorEntry> actors = new ArrayList<>();

	protected SoundEffect[] sounds = NO_SOUNDS;
	protected SoundEffect[] spotSounds = NO_SOUNDS;
	// The songs the music manager chooses from here (the 26.x line's music acoustics); the biome sounds don't play them
	protected SoundEffect[] music = NO_SOUNDS;
	protected int spotSoundChance = DEFAULT_SPOT_CHANCE;
	// The 26.x line's mood sound chance, the chance a try plays a spot sound, in place of spotSoundChance when given
	@Nullable
	private Script moodSoundChance;

	protected final List<String> comments = Lists.newArrayList();

	protected final boolean isRiver;
	protected final boolean isOcean;
	protected final boolean isDeepOcean;
	
	protected final String traits;

	public BiomeInfo(@Nonnull final IBiome biome) {
		this.biome = biome;

		if (!isFake()) {
			this.hasPrecipitation = canRain() || getEnableSnow();
		}

		// If it is a BOP biome initialize from the BoP Biome
		// instance. May be overwritten by DS config.
		if (!biome.isFake()) {
			final Biome b = biome.getBiome();
			if (BiomeUtil.isBoPBiome(b)) {
				final int color = BiomeUtil.getBoPBiomeFogColor(b);
				if (color > 0) {
					this.hasFog = true;
					this.fogColor = new Color(color);
					this.fogDensity = BiomeUtil.getBoPBiomeFogDensity(b);
				}
			}
		}

		this.isRiver = this.biome.getTypes().contains(Type.RIVER);
		this.isOcean = this.biome.getTypes().contains(Type.OCEAN);
		this.isDeepOcean = isDeepOcean(getBiomeTypes(), getBiomeName());
	
		this.traits = getBiomeTypes().stream().map(BiomeDictionary.Type::getName).collect(Collectors.joining(" "));
	}

	/**
	 * How many background sounds and spot sounds the config gives the biome, for /dsdump biomes
	 */
	public int getSoundCount() {
		return this.sounds.length;
	}

	public int getSpotSoundCount() {
		return this.spotSounds.length;
	}

	/**
	 * The sounds the config gives the biome of a type, for the diagnostics overlay's biome page
	 */
	@Nonnull
	public List<SoundEffect> getSounds(@Nonnull final SoundType type) {
		if (type == SoundType.SPOT)
			return Arrays.asList(this.spotSounds);
		if (type == SoundType.MUSIC)
			return Arrays.asList(this.music);
		return Arrays.stream(this.sounds).filter(s -> s.getSoundType() == type).collect(Collectors.toList());
	}

	public int getSpotSoundChance() {
		return this.spotSoundChance;
	}

	/**
	 * How often a spot sound plays, for the diagnostics overlay: "1 in 250", or the mood sound chance's script and
	 * what it gives now
	 */
	@Nonnull
	public String describeSpotSoundChance() {
		if (this.moodSoundChance == null)
			return "1 in " + this.spotSoundChance;
		final double chance = moodSoundChance();
		return String.format("%s = %.4f%s", this.moodSoundChance.asString(), chance,
				chance > 0 ? String.format(", 1 in %.0f", 1D / chance) : "");
	}

	// The mood sound chance now: 0 where the script gives no number
	private double moodSoundChance() {
		final Object value = ExpressionEngine.instance().eval(this.moodSoundChance);
		if (value instanceof Number) {
			final double chance = ((Number) value).doubleValue();
			if (!Double.isNaN(chance))
				return chance;
		}
		return 0D;
	}

	public boolean isRiver() {
		return this.isRiver;
	}

	public boolean isOcean() {
		return this.isOcean;
	}

	/**
	 * Forge has no deep ocean type: an ocean with a deep ocean's name ({@code def.isDeepOcean()} in scripts.json too)
	 */
	static boolean isDeepOcean(@Nonnull final Set<Type> types, @Nonnull final String name) {
		return types.contains(Type.OCEAN) && name.matches("(?i).*deep.*ocean.*|.*abyss.*");
	}

	public boolean isDeepOcean() {
		return this.isDeepOcean;
	}

	public ResourceLocation getKey() {
		return this.biome.getKey();
	}

	public int getBiomeId() {
		return this.biome.getId();
	}

	public Biome getBiome() {
		return this.biome.getBiome();
	}

	public Set<Type> getBiomeTypes() {
		return this.biome.getTypes();
	}
	
	public String getBiomeTraits() {
		return this.traits;
	}

	/**
	 * Where the biome's types came from, or null for a fake biome
	 */
	@Nullable
	public BiomeTraits getTraits() {
		return this.biome.getTraits();
	}

	void addComment(@Nonnull final String comment) {
		if (!StringUtils.isEmpty(comment))
			this.comments.add(comment);
	}

	public List<String> getComments() {
		return this.comments;
	}

	public String getBiomeName() {
		return this.biome.getName();
	}

	public boolean hasWeatherEffect() {
		return getHasPrecipitation() || getHasDust();
	}

	public boolean getHasPrecipitation() {
		return this.hasPrecipitation;
	}

	public boolean canRain() {
		return this.biome.canRain();
	}

	public boolean getEnableSnow() {
		return this.biome.getEnableSnow();
	}

	void setHasPrecipitation(final boolean flag) {
		this.hasPrecipitation = flag;
	}

	public boolean getHasDust() {
		return this.hasDust;
	}

	void setHasDust(final boolean flag) {
		this.hasDust = flag;
	}

	public boolean getHasAurora() {
		return this.hasAurora;
	}

	void setHasAurora(final boolean flag) {
		this.hasAurora = flag;
	}

	public boolean getHasFog() {
		return this.hasFog;
	}

	void setHasFog(final boolean flag) {
		this.hasFog = flag;
	}

	public Color getDustColor() {
		return this.dustColor;
	}

	void setDustColor(final Color color) {
		this.dustColor = color;
	}

	public Color getFogColor() {
		return this.fogColor;
	}

	void setFogColor(@Nonnull final Color color) {
		this.fogColor = color;
	}

	public float getFogDensity() {
		return this.fogDensity;
	}

	void setFogDensity(final float density) {
		this.fogDensity = density;
	}

	/**
	 * How thick its ground fog is (groundFog in the biome configs)
	 */
	@Nonnull
	public GroundFogDensity getGroundFog() {
		return this.groundFog;
	}

	/**
	 * How strong its heat haze is with the sun high in a clear sky, 0 to 1 (heatHaze in the biome configs)
	 */
	public float getHeatHaze() {
		return this.heatHaze;
	}

	void setSpotSoundChance(final int chance) {
		this.spotSoundChance = chance;
		this.moodSoundChance = null;
	}

	void addSound(final SoundEffect sound) {
		this.sounds = MyUtils.append(this.sounds, sound);
	}

	// DS's wind recordings: a biome playing one has wind of its own, whether or not a rule made it follow the wind
	@Lifetime(Lifetime.Scope.GAME)
	private static final Set<String> WIND_SOUNDS = ImmutableSet.of("dsurround:wind", "dsurround:desert.wind",
			"dsurround:wind.arctic");

	/**
	 * Whether the biome has a wind sound of its own: one that follows the wind, or one of DS's wind recordings
	 */
	boolean hasWindOfItsOwn() {
		for (final SoundEffect s : this.sounds)
			if (s.followsWind() || WIND_SOUNDS.contains(s.getSoundName()))
				return true;
		return false;
	}

	void addSpotSound(final SoundEffect sound) {
		this.spotSounds = MyUtils.append(this.spotSounds, sound);
	}

	public boolean isFake() {
		return this.biome instanceof FakeBiome;
	}

	public float getFloatTemperature(@Nonnull final BlockPos pos) {
		return this.biome.getFloatTemperature(pos);
	}

	public float getTemperature() {
		return this.biome.getTemperature();
	}


	public TemperatureRating getTemperatureRating() {
		return TemperatureRating.fromTemp(getTemperature());
	}

	public boolean isHighHumidity() {
		return this.biome.isHighHumidity();
	}

	public float getRainfall() {
		return this.biome.getRainfall();
	}

	@Nonnull
	public Collection<SoundEffect> findSoundMatches() {
		return findSoundMatches(new ObjectArray<>(8));
	}

	@Nonnull
	public Collection<SoundEffect> findSoundMatches(@Nonnull final Collection<SoundEffect> results) {
		for (final SoundEffect sound : this.sounds) {
			if (sound.matches())
				results.add(sound);
		}
		return results;
	}

	/**
	 * The songs the music manager may choose from here, all of them: their conditions are checked as one is chosen
	 */
	@Nonnull
	public SoundEffect[] getMusicChoices() {
		return this.music;
	}

	void addMusic(@Nonnull final SoundEffect sound) {
		this.music = MyUtils.append(this.music, sound);
	}

	@Nullable
	public SoundEffect getSpotSound(@Nonnull final Random random) {
		if (this.spotSounds == NO_SOUNDS)
			return null;
		if (this.moodSoundChance != null) {
			if (!(random.nextDouble() < moodSoundChance()))
				return null;
		} else if (this.spotSoundChance <= 0 || random.nextInt(this.spotSoundChance) != 0) {
			// A chance of 0 or less plays none (nextInt would throw every time)
			return null;
		}
		return new WeightTable<>(this.spotSounds).next();
	}

	void resetSounds() {
		this.sounds = NO_SOUNDS;
		this.spotSounds = NO_SOUNDS;
		this.music = NO_SOUNDS;
		this.spotSoundChance = DEFAULT_SPOT_CHANCE;
		this.moodSoundChance = null;
	}

	public boolean isBiomeType(@Nonnull final BiomeDictionary.Type type) {
		return getBiomeTypes().contains(type);
	}

	public boolean areBiomesSameClass(@Nonnull final Biome biome) {
		return BiomeUtil.areBiomesSimilar(this.biome.getBiome(), biome);
	}

	// "r,g,b", spaces allowed around the numbers; null, with a warning, if it isn't
	@Nullable
	static Color parseColor(@Nonnull final String text) {
		// The 26.x line's "#RRGGBB"
		final String trimmed = text.trim();
		if (trimmed.length() == 7 && trimmed.charAt(0) == '#') {
			try {
				final int rgb = Integer.parseInt(trimmed.substring(1), 16);
				return new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
			} catch (final NumberFormatException ignored) {
			}
		}
		final String[] parts = StringUtils.split(text, ',');
		if (parts != null && parts.length == 3) {
			try {
				return new Color(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
						Integer.parseInt(parts[2].trim()));
			} catch (final NumberFormatException ignored) {
			}
		}
		ModBase.log().warn("'%s' is not a color: three numbers separated by commas, like \"255,128,0\", or \"#FF8000\"", text);
		return null;
	}

	public void update(@Nonnull final BiomeConfig entry) {
		addComment(entry.comment);
		if (entry.hasPrecipitation != null)
			setHasPrecipitation(entry.hasPrecipitation);
		if (entry.hasAurora != null)
			setHasAurora(entry.hasAurora);
		if (entry.hasDust != null)
			setHasDust(entry.hasDust);
		if (entry.hasFog != null)
			setHasFog(entry.hasFog);
		if (entry.fogDensity != null)
			setFogDensity(entry.fogDensity);
		if (entry.groundFog != null) {
			final GroundFogDensity density = GroundFogDensity.of(entry.groundFog);
			if (density != null)
				this.groundFog = density;
			else
				ModBase.log().warn("'%s' is not a ground fog: none, light, normal, medium or heavy", entry.groundFog);
		}
		if (entry.heatHaze != null)
			this.heatHaze = Math.max(0F, Math.min(1F, entry.heatHaze));
		if (entry.fogColor != null) {
			final Color color = parseColor(entry.fogColor);
			if (color != null)
				setFogColor(color);
		}
		if (entry.dustColor != null) {
			final Color color = parseColor(entry.dustColor);
			if (color != null)
				setDustColor(color);
		}
		if (entry.soundReset != null && entry.soundReset) {
			addComment("> Sound Reset");
			resetSounds();
		}

		if (entry.spotSoundChance != null)
			setSpotSoundChance(entry.spotSoundChance);

		final String where = entry.comment != null ? "biome rule '" + entry.comment + "'"
				: "the biome rule with conditions '" + entry.conditions + "'";
		if (entry.moodSoundChance != null) {
			this.moodSoundChance = ExpressionEngine.instance().compile(entry.moodSoundChance);
			ExpressionEngine.instance().reportIfBroken(this.moodSoundChance, where);
		}
		for (final ActorConfig actor : entry.actors)
			updateActor(actor, where);

		for (final SoundConfig sr : entry.sounds) {
			if (StringUtils.isEmpty(sr.sound)) {
				ModBase.log().warn("A sound in the biome entry with conditions '%s' has no sound name", entry.conditions);
				continue;
			}
			// No sound registry without the game (the tests that resolve the shipped configs): nothing is blocked
			if (RegistryManager.SOUND != null && RegistryManager.SOUND.isSoundBlocked(new ResourceLocation(sr.sound)))
				continue;
			final SoundEffect.Builder b = new SoundEffect.Builder(sr);
			final SoundEffect s = b.build();
			s.compileConditions(entry.comment != null ? "biome rule '" + entry.comment + "'"
					: "the biome rule with conditions '" + entry.conditions + "'");
			if (s.getSoundType() == SoundType.SPOT)
				addSpotSound(s);
			else if (s.getSoundType() == SoundType.MUSIC)
				addMusic(s);
			else
				addSound(s);
		}

	}

	// A later rule's entry for a kind takes the place of an earlier one's; a chance of nothing takes it away
	private void updateActor(@Nonnull final ActorConfig config, @Nonnull final String where) {
		final String problem = config.problem();
		if (problem != null) {
			ModBase.log().warn("[%s] %s in %s, left out", getBiomeName(), problem, where);
			return;
		}
		final ActorKind kind = ActorKind.byId(new ResourceLocation(config.actor.trim()));
		if (kind == null) {
			ModBase.log().warn("[%s] Unknown world actor: %s", getBiomeName(), config.actor);
			return;
		}
		this.actors.removeIf(actor -> actor.kind() == kind);
		if (config.removes())
			return;
		final ExpressionEngine engine = ExpressionEngine.instance();
		final ActorEntry entry = new ActorEntry(kind, config, engine);
		engine.reportIfBroken(entry.conditions(), where);
		engine.reportIfBroken(entry.chanceScript(), where);
		this.actors.add(entry);
	}

	/**
	 * The world actors the biome gives
	 */
	@Nonnull
	public Collection<ActorEntry> getActors() {
		return this.actors;
	}

	/**
	 * The biome's entry for a kind of world actor, or null if it gives none
	 */
	@Nullable
	public ActorEntry getActor(@Nonnull final ActorKind kind) {
		for (final ActorEntry actor : this.actors)
			if (actor.kind() == kind)
				return actor;
		return null;
	}

	@Override
	@Nonnull
	public String toString() {
		final ResourceLocation rl = this.biome.getKey();
		final String registryName = rl == null ? (isFake() ? "FAKE" : "UNKNOWN") : rl.toString();

		final StringBuilder builder = new StringBuilder();
		builder.append("Biome [").append(getBiomeName()).append('/').append(registryName).append("] (")
				.append(getBiomeId()).append("):");
		if (!isFake()) {
			builder.append("\n+ ").append('<');
			builder.append(getBiomeTraits());
			builder.append('>').append('\n');
			builder.append("+ temp: ").append(getTemperature()).append(" (").append(getTemperatureRating().getValue())
					.append(")");
			builder.append(" rain: ").append(getRainfall());
		}

		if (this.hasPrecipitation)
			builder.append(" PRECIPITATION");
		if (this.hasDust)
			builder.append(" DUST");
		if (this.hasAurora)
			builder.append(" AURORA");
		if (this.hasFog)
			builder.append(" FOG");
		if (this.hasDust && this.dustColor != null)
			builder.append(" dustColor:").append(this.dustColor.toString());
		if (this.hasFog && this.fogColor != null) {
			builder.append(" fogColor:").append(this.fogColor.toString());
			builder.append(" fogDensity:").append(this.fogDensity);
		}
		if (this.groundFog != GroundFogDensity.NONE)
			builder.append(" groundFog:").append(this.groundFog.getName());
		if (this.heatHaze > 0F)
			builder.append(" heatHaze:").append(this.heatHaze);

		if (this.sounds.length > 0) {
			builder.append("\n+ sounds [\n");
			builder.append(
					Arrays.stream(this.sounds).map(c -> "+   " + c.toString()).collect(Collectors.joining("\n")));
			builder.append("\n+ ]");
		}

		if (!this.actors.isEmpty())
			builder.append("\n+ actors: ")
					.append(this.actors.stream().map(ActorEntry::toString).collect(Collectors.joining(", ")));

		if (this.spotSounds.length > 0) {
			builder.append("\n+ spot sound chance:")
					.append(this.moodSoundChance != null ? this.moodSoundChance.asString() : this.spotSoundChance);
			builder.append("\n+ spot sounds [\n");
			builder.append(
					Arrays.stream(this.spotSounds).map(c -> "+   " + c.toString()).collect(Collectors.joining("\n")));
			builder.append("\n+ ]");
		}

		if (this.music.length > 0) {
			builder.append("\n+ music [\n");
			builder.append(
					Arrays.stream(this.music).map(c -> "+   " + c.toString()).collect(Collectors.joining("\n")));
			builder.append("\n+ ]");
		}

		if (this.comments.size() > 0) {
			builder.append("\n+ comments:\n");
			builder.append(this.comments.stream().map(c -> "+   " + c).collect(Collectors.joining("\n")));
			builder.append('\n');
		}

		return builder.toString();
	}

	@Override
	public int compareTo(@Nonnull final BiomeInfo o) {
		return getBiomeName().compareTo(o.getBiomeName());
	}
}
