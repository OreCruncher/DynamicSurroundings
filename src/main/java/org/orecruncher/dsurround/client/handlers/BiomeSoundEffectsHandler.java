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

package org.orecruncher.dsurround.client.handlers;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.scanners.BiomeScanner;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.lib.compat.AmbientSoundsCompat;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeRegistry;
import org.orecruncher.dsurround.runtime.weather.WindService;
import org.orecruncher.lib.collections.ObjectArray;

import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class BiomeSoundEffectsHandler extends EffectHandlerBase {

	public static final int SCAN_INTERVAL = 4;

	protected final BiomeScanner biomes = new BiomeScanner();

	public BiomeSoundEffectsHandler() {
		super("Biome Sound Effects");
	}

	@Override
	public boolean doTick(final int tick) {
		return ModOptions.soundOptions.enableBiomeSounds && (tick % SCAN_INTERVAL) == 0
				&& EnvironState.getDimensionInfo().playBiomeSounds()
				&& EnvironState.getWorld().isBlockLoaded(EnvironState.getPlayerPosition());
	}

	private boolean doBiomeSounds() {
		return EnvironState.isPlayerUnderground() || EnvironState.getDimensionInfo().alwaysOutside()
				|| !EnvironState.isPlayerInside();
	}

	/**
	 * The biomes' background loops: their own option, and standing aside where AmbientSounds plays its own (its
	 * silent dimensions keep ours). The spot sounds don't ask.
	 */
	private static boolean doBiomeTracks(@Nonnull final EntityPlayer player) {
		return ModOptions.soundOptions.enableBiomeTracks
				&& !(FeatureConflict.BIOME_TRACKS.isBlocked() && AmbientSoundsCompat.playsIn(player.world));
	}

	private void getBiomeSounds(@Nonnull final Object2FloatOpenHashMap<SoundEffect> result) {
		// Need to collect sounds from all the applicable biomes along with their weights, and each sound's weight
		// times its own volume now (an acoustic's volume script: the day's and night's loops crossing at dusk and
		// dawn, as the 26.x line's)
		final Object2FloatOpenHashMap<SoundEffect> heard = new Object2FloatOpenHashMap<>();
		heard.defaultReturnValue(0);
		this.biomes.getBiomes().reference2FloatEntrySet()
				.forEach(e -> e.getKey().findSoundMatches().forEach(fx -> {
					result.addTo(fx, e.getFloatValue());
					final float own = fx.volumeScale();
					if (own > 0F)
						heard.addTo(fx, e.getFloatValue() * own);
				}));

		// Scale the volumes in the resulting list based on the weights, then by the sound's own volume (over the
		// biomes it comes from, by their weights); at 0 it isn't playing
		final float area = this.biomes.getBiomeArea();
		result.replaceAll((fx, v) -> v > 0F ? (0.1F + 0.9F * (v / area)) * (heard.getFloat(fx) / v) : 0F);
		result.object2FloatEntrySet().removeIf(e -> e.getFloatValue() <= 0F);

		// Wind loops rise and fall with the wind, and swell as gusts pass (WindSounds); where the air is still there is
		// no wind to hear
		final boolean still = WindService.isStill();
		final float windScale = WindService.loopScale();
		result.object2FloatEntrySet().removeIf(e -> e.getKey().followsWind() && still);
		result.replaceAll((fx, v) -> fx.followsWind() ? v * windScale : v);
	}

	@Override
	public void process(@Nonnull final EntityPlayer player) {

		this.biomes.update();

		final Object2FloatOpenHashMap<SoundEffect> sounds = new Object2FloatOpenHashMap<>();
		sounds.defaultReturnValue(0);

		// Only gather data if the player is alive. If the player is dead the biome
		// sounds will cease playing.
		if (player.isEntityAlive()) {

			if (doBiomeSounds() && doBiomeTracks(player))
				getBiomeSounds(sounds);

			final ObjectArray<SoundEffect> playerSounds = new ObjectArray<>();
			BiomeRegistry.PLAYER.getBiomeData().findSoundMatches(playerSounds);
			BiomeRegistry.BATTLE_MUSIC.getBiomeData().findSoundMatches(playerSounds);
			if (EnvironState.inVillage())
				BiomeRegistry.VILLAGE.getBiomeData().findSoundMatches(playerSounds);

			playerSounds.forEach(fx -> {
				final float own = fx.volumeScale();
				if (own > 0F)
					sounds.put(fx, own);
			});

			if (doBiomeSounds()) {
				final BiomeInfo playerBiome = EnvironState.getPlayerBiome();
				final SoundEffect sound = playerBiome.getSpotSound(this.RANDOM);
				if (sound != null)
					SoundEffectHandler.INSTANCE.playSoundAtPlayer(player, sound);
			}

			final SoundEffect sound = BiomeRegistry.PLAYER.getBiomeData().getSpotSound(this.RANDOM);
			if (sound != null)
				SoundEffectHandler.INSTANCE.playSoundAtPlayer(player, sound);
		}

		SoundEffectHandler.INSTANCE.queueAmbientSounds(sounds);
	}

}
