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

package org.orecruncher.dsurround.lib.compat;

import java.util.Locale;

import javax.annotation.Nonnull;

import net.minecraftforge.fml.common.Loader;

/**
 * Helper enum to track mods that Dynamic Surroundings is interested in.
 */
public enum ModEnvironment {

	//@formatter:off
	ToughAsNails("ToughAsNails"),
	SereneSeasons("sereneseasons"),
	CalendarAPI("CalendarAPI"),
	Weather2("weather2"),
	EnderIO("EnderIO"),
	Chisel("chisel"),
	ChiselAPI("ctm-api"),
	OpenTerrainGenerator("openterraingenerator"),
	ActualMusic("actualmusic"),
	GalacticraftCore("galacticraftcore"),
	GalacticraftPlanets("galacticraftplanets"),
	CoFHCore("cofhcore"),
	AmbientSounds("ambientsounds"),
	SoundPhysics("soundphysics"),
	BiomesOPlenty("biomesoplenty"),
	CubicChunks("cubicchunks"),
	Animania("animania"),
	CosmeticArmorReworked("cosmeticarmorreworked"),
	ConnectedTextures("ctm"),
	LittleTiles("littletiles"),
	ConstructArmory("conarm"),
	// AtomicStryker's Dynamic Lights: its module that lights burning entities
	DynamicLightsOnFire("dynamiclights_onfire"),
	// Wakes Reforged: wakes behind boats and swimmers
	Wakes("wakes"),
	// Living Horizons: light, air and small details, among them auroras, foam rolling in on the shores, mist where waterfalls land, and ripples from raindrops, players, mobs and boats
	LivingHorizons("livinghorizons"),
	// Sound Device Options (More Sound Config): the player picks the audio device
	SoundDeviceOptions("moresoundconfig"),
	// Sound Filters: reverb and occlusion of its own, through a sound library of its own in paulscode's place
	SoundFilters("soundfilters"),
	// Vampirism: its vampires, players among them, don't breathe, so they show no breath
	Vampirism("vampirism"),
	// RLCombat (RLCraft's Better Combat): swing, equip and sheathe sounds of its own for the player's weapons
	RLCombat("bettercombatmod");
	//@formatter:on

	protected final String modId;
	protected boolean isLoaded;

	ModEnvironment(@Nonnull final String modId) {
		this.modId = modId;
	}

	public boolean isLoaded() {
		return this.isLoaded;
	}

	/**
	 * The mod's id, as Forge knows it
	 */
	@Nonnull
	public String getModId() {
		return this.modId.toLowerCase(Locale.ROOT);
	}

	public static void initialize() {
		for (final ModEnvironment me : ModEnvironment.values())
			me.isLoaded = Loader.isModLoaded(me.modId.toLowerCase(Locale.ROOT));
	}

}
