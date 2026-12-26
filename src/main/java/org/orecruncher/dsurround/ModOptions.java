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

package org.orecruncher.dsurround;

import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.client.fx.particle.mote.RippleStyle;
import org.orecruncher.dsurround.config.AuroraQuality;
import org.orecruncher.dsurround.config.AuroraStyle;
import org.orecruncher.dsurround.config.GroundFogQuality;
import org.orecruncher.dsurround.config.SkyStyle;
import org.orecruncher.dsurround.config.DustStyle;
import org.orecruncher.dsurround.config.WindowFrostStyle;
import org.orecruncher.dsurround.config.PuffStyle;
import org.orecruncher.dsurround.registry.config.Profiles;
import org.orecruncher.dsurround.registry.footstep.FootprintStyle;
import org.orecruncher.lib.ConfigProcessor;
import org.orecruncher.lib.ConfigProcessor.Category;
import org.orecruncher.lib.ConfigProcessor.Comment;
import org.orecruncher.lib.ConfigProcessor.DefaultValue;
import org.orecruncher.lib.ConfigProcessor.Hidden;
import org.orecruncher.lib.ConfigProcessor.LangKey;
import org.orecruncher.lib.ConfigProcessor.MovedFrom;
import org.orecruncher.lib.ConfigProcessor.Option;
import org.orecruncher.lib.ConfigProcessor.RangeFloat;
import org.orecruncher.lib.ConfigProcessor.RangeInt;
import org.orecruncher.lib.ConfigProcessor.RestartRequired;
import org.orecruncher.lib.ConfigProcessor.Slider;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

// http://www.minecraftforge.net/forum/topic/67260-1122-forge-config-system-and-setconfigentryclass/
public final class ModOptions {
	
	protected static final String PREFIX = ModInfo.MOD_ID + ".cfg";

	public static class Trace {
		public static final int SOUND_PLAY = 0x1;
		public static final int FOOTSTEP_ACOUSTIC = 0x2;
		public static final int WORLD_CAPABILITIES = 0x4;
	}

	// The categories, as the config file names them
	public static final String CATEGORY_GENERAL = "general";
	public static final String CATEGORY_SOUND_SYSTEM = "soundsystem";
	public static final String CATEGORY_SOUND = "sound";
	public static final String CATEGORY_ENHANCED_SOUNDS = "enhancedsounds";
	public static final String CATEGORY_SCARY_CONTENT = "scarycontent";
	public static final String CATEGORY_WORLD_ACTORS = "worldactors";
	public static final String CATEGORY_MUSIC_MANAGER = "musicmanager";
	public static final String CATEGORY_FOOTSTEPS = "footsteps";
	public static final String CATEGORY_BLOCK_EFFECTS = "blockeffects";
	public static final String CATEGORY_WATERFALLS = "waterfalls";
	public static final String CATEGORY_FLAME_JETS = "flamejets";
	public static final String CATEGORY_FIREFLIES = "fireflies";
	public static final String CATEGORY_ENTITY_EFFECTS = "entityeffects";
	public static final String CATEGORY_PARTICLES = "particles";
	public static final String CATEGORY_WEATHER = "weather";
	public static final String CATEGORY_SOUND_VOLUMES = "sound.categoryvolumes";
	public static final String CATEGORY_SEASONS = "seasons";
	public static final String CATEGORY_FOG = "fog";
	public static final String CATEGORY_AURORA = "aurora";
	public static final String CATEGORY_SPEECH_BUBBLES = "speechbubbles";
	public static final String CATEGORY_DIAGNOSTICS = "diagnostics";
	public static final String CATEGORY_COMMANDS = "commands";
	public static final String CATEGORY_PROFILES = "profiles";
	public static final String CATEGORY_COMPATIBILITY = "compatibility";
	public static final String CONFIG_USE_OURS_ANYWAY = "Use Ours Anyway";
	public static final String CONFIG_SOUND_SETTINGS = "Sound Settings";

	// The options keep the language keys they had before they were grouped as the 26.x line's are, so that
	// every translation still finds them
	private static final String LANG_ASM = PREFIX + ".asm";
	private static final String LANG_LOGGING = PREFIX + ".logging";
	private static final String LANG_RAIN = PREFIX + ".rain";
	private static final String LANG_FOG = PREFIX + ".fog";
	private static final String LANG_GENERAL = PREFIX + ".general";
	private static final String LANG_COMPATIBILITY = PREFIX + ".compatibility";
	private static final String LANG_AURORA = PREFIX + ".aurora";
	private static final String LANG_BIOMES = PREFIX + ".biomes";
	private static final String LANG_EFFECTS = PREFIX + ".effects";
	private static final String LANG_SOUND = PREFIX + ".sound";
	private static final String LANG_ENHANCED_SOUNDS = PREFIX + ".enhancedsounds";
	private static final String LANG_PLAYER = PREFIX + ".player";
	private static final String LANG_SPEECH = PREFIX + ".speech";

	@Category(CATEGORY_GENERAL)
	@LangKey(LANG_GENERAL)
	@Comment("General options for the mod")
	public static class generalOptions {

		@Option("Enable Online Version Check")
		@DefaultValue("true")
		@LangKey(LANG_LOGGING + ".VersionCheck")
		@Comment("Enables/disables display of version check information")
		@RestartRequired
		@MovedFrom(category = "logging")
		public static boolean enableModUpdateChatMessage = true;

		@Option("Performance Hints")
		@DefaultValue("true")
		@LangKey(LANG_GENERAL + ".PerformanceHints")
		@Comment("A chat hint when one of the mod's effects takes a large share of each frame while the game runs slowly, at most once for each effect each time the game starts. /dsperf shows the advice at any time")
		public static boolean performanceHints = true;

		@Option("External Configuration Files")
		@DefaultValue("")
		@LangKey(LANG_GENERAL + ".ExternalScripts")
		@Comment("Configuration files for customization")
		public static String[] externalScriptFiles = {};

		@Option("Startup Sound List")
		@DefaultValue("minecraft:entity.experience_orb.pickup,minecraft:entity.chicken.egg")
		@LangKey(LANG_GENERAL + ".StartupSounds")
		@Comment("Possible sounds to play when client finishes loading and reaches the main game menu")
		//@formatter:off
		public static String[] startupSoundList = {
				"minecraft:entity.experience_orb.pickup",
				"minecraft:entity.chicken.egg"
			};
		//@formatter:on

		@Option("Enable Client Chunk Caching")
		@DefaultValue("true")
		@LangKey(LANG_GENERAL + ".ChunkCaching")
		@Comment("Enable/disable client side chunk caching (performance)")
		public static boolean enableClientChunkCaching = true;

		@Option("Overworld Sealevel Override")
		@DefaultValue("0")
		@LangKey(LANG_BIOMES + ".Sealevel")
		@RangeInt(min = 0, max = 255)
		@Comment("Sealevel to set for Overworld (0 use default for World)")
		@MovedFrom(category = "biomes")
		public static int worldSealevelOverride = 0;

		@Option("Biomes Alias")
		@DefaultValue("")
		@LangKey(LANG_BIOMES + ".Aliases")
		@Comment("Biomes treated as another: biome=other, each by registry id (minecraft:plains) or name; the first also gets what the other's configuration gives it")
		@MovedFrom(category = "biomes")
		public static String[] biomeAliases = {};

		@Option("Disable Potion Icons in Inventory Display")
		@DefaultValue("false")
		@LangKey(LANG_ASM + ".DisablePotionIcons")
		@Comment("Disable Potion Icons in Inventory Display")
		@MovedFrom(category = "asm")
		public static boolean disablePotionIconsInInventory = false;

		@Option("Enable Search Option in Configuration")
		@DefaultValue("true")
		@LangKey(LANG_ASM + ".EnableOptionSearch")
		@Comment("Enable a search field on other mods' Forge config screens (this mod's own screen folds its sections instead)")
		@MovedFrom(category = "asm")
		public static boolean enableOptionSearchASM = true;
	}

	@Category(CATEGORY_SOUND_SYSTEM)
	@LangKey(ModOptions.PREFIX + ".soundsystem")
	@Comment("Options for Minecraft's sound system: its channels and stream buffers")
	public static class soundSystem {

		@Option("Autoconfigure Channels")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".AutoConfig")
		@Comment("Automatically configure sound channels")
		@RestartRequired(server = true)
		@MovedFrom(category = "sound")
		public static boolean autoConfigureChannels = true;

		@Option("Number Normal Channels")
		@DefaultValue("28")
		@LangKey(LANG_SOUND + ".NormalChannels")
		@RangeInt(min = 28, max = 255)
		@Comment("Number of normal sound channels to configure in the sound system (manual)")
		@RestartRequired(server = true)
		@MovedFrom(category = "sound")
		public static int normalSoundChannelCount = 28;

		@Option("Number Streaming Channels")
		@DefaultValue("4")
		@LangKey(LANG_SOUND + ".StreamingChannels")
		@RangeInt(min = 4, max = 255)
		@Comment("Number of streaming sound channels to configure in the sound system (manual)")
		@RestartRequired(server = true)
		@MovedFrom(category = "sound")
		public static int streamingChannels = 4;

		@Option("Stream Buffer Size")
		@DefaultValue("32")
		@LangKey(LANG_SOUND + ".StreamBufferSize")
		@RangeInt(min = 0)
		@Comment("Size of a stream buffer in kilobytes (0: system default - usually 128K bytes)")
		@RestartRequired(server = true)
		@MovedFrom(category = "sound")
		public static int streamBufferSize = 32;

		@Option("Number of Stream Buffers per Channel")
		@DefaultValue("0")
		@LangKey(LANG_SOUND + ".StreamBufferCount")
		@RangeInt(min = 0, max = 8)
		@Comment("Number of stream buffers per channel (0: system default - usually 3 buffers)")
		@RestartRequired(server = true)
		@MovedFrom(category = "sound")
		public static int streamBufferCount = 0;

		@Option("Sound Culling Threshold")
		@DefaultValue("20")
		@LangKey(LANG_SOUND + ".CullInterval")
		@RangeInt(min = 0, max = 200)
		@Comment("Ticks between culled sound events (0 to disable culling)")
		@MovedFrom(category = "sound")
		@Slider
		public static int cullInterval = 20;

		@Option("Enable Sound Pruning")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".EnableSoundPruning")
		@Comment("Enables/disables cancellation of sound that a player will not hear")
		public static boolean enableSoundPruning = true;

		@Option("Follow Audio Device")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".FollowAudioDevice")
		@Comment("Restart the sound system on the system's default audio device when it changes (headphones turned on or off); off, sound stays on the device it started on, as in vanilla")
		public static boolean followDefaultDevice = true;

		@Option("Mute when Background")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Mute")
		@Comment("Mute sound when Minecraft is in the background")
		@MovedFrom(category = "sound")
		public static boolean muteWhenBackground = true;
	}

	// From the 26.x line's Configuration.EnhancedSounds (26.3), its names and defaults
	@Category(CATEGORY_ENHANCED_SOUNDS)
	@LangKey(LANG_ENHANCED_SOUNDS)
	@Comment("Options for enhanced sound processing: reverb from the blocks around a sound, occlusion, and sound under water")
	public static class enhancedSounds {

		@Option("Enable Enhanced Sounds")
		@DefaultValue("true")
		@LangKey(LANG_ENHANCED_SOUNDS + ".Enable")
		@Comment("Enable/disable enhanced sound processing (reverb, occlusion, etc)")
		@RestartRequired(server = true)
		public static boolean enableEnhancedSounds = true;

		@Option("Background Thread Workers")
		@DefaultValue("0")
		@LangKey(LANG_ENHANCED_SOUNDS + ".Threads")
		@RangeInt(min = 0, max = 8)
		@Comment("Number of background threads to use for enhanced sound processing (0 means use internal default, 1)")
		@RestartRequired(server = true)
		@Slider
		public static int backgroundThreadWorkers = 0;

		@Option("Enable Occlusion Processing")
		@DefaultValue("false")
		@LangKey(LANG_ENHANCED_SOUNDS + ".Occlusion")
		@Comment("Enable/disable sound occlusion processing (sound muffling behind blocks)")
		public static boolean enableOcclusionProcessing = false;

		@Option("Simplified Shared Airspace")
		@DefaultValue("false")
		@LangKey(LANG_ENHANCED_SOUNDS + ".SimplifiedAirspace")
		@Comment("Check whether reflections reach the player only from each reverb ray's last reflection, instead of from every reflection. Cheaper; may sound different")
		public static boolean simplifiedSharedAirspace = false;

		// 26.x's (26.3): scale every reverb's decay time and gain, applied as they change (Efx.setShape). Sound Physics
		// plays longer tails on 1.12.2, Sound Filters up to 8 s
		@Option("Reverb Tail Length")
		@DefaultValue("100")
		@LangKey(LANG_ENHANCED_SOUNDS + ".ReverbTail")
		@RangeInt(min = 50, max = 400)
		@Comment("How long reverb rings on after a sound, in percent: 100 is the mod's own, higher gives longer echoes in caves and large rooms (about 115 matches Sound Physics, about 200 Sound Filters)")
		@Slider
		public static int reverbTailLength = 100;

		@Option("Reverb Level")
		@DefaultValue("100")
		@LangKey(LANG_ENHANCED_SOUNDS + ".ReverbLevel")
		@RangeInt(min = 50, max = 400)
		@Comment("How loud reverb is against the sound itself, in percent: 100 is the mod's own")
		@Slider
		public static int reverbLevel = 100;

		@Option("Reverb Rays")
		@DefaultValue("32")
		@LangKey(LANG_ENHANCED_SOUNDS + ".ReverbRays")
		@RangeInt(min = 16, max = 64)
		@Comment("The number of rays to project around a sound location to calculate reverb effect")
		@RestartRequired(server = true)
		public static int reverbRays = 32;

		@Option("Reverb Bounces")
		@DefaultValue("4")
		@LangKey(LANG_ENHANCED_SOUNDS + ".ReverbBounces")
		@RangeInt(min = 2, max = 8)
		@Comment("The number of reflections the ray calculation will perform before ending a ray calculation")
		@RestartRequired(server = true)
		public static int reverbBounces = 4;

		// Beyond about 70-100 blocks a longer ray no longer changes which reverb a reflection feeds, only whether a
		// distant surface is found to bounce off; an open-air ray costs in proportion to its length (26.x's note)
		@Option("Reverb Ray Trace Distance")
		@DefaultValue("128")
		@LangKey(LANG_ENHANCED_SOUNDS + ".ReverbDistance")
		@RangeInt(min = 64, max = 256)
		@Comment("Total distance a reverb ray will traverse before ending calculation")
		@RestartRequired(server = true)
		public static int reverbRayTraceDistance = 128;
	}

	@Category(CATEGORY_SOUND)
	@LangKey(LANG_SOUND)
	@Comment("Options for sounds in general")
	public static class soundOptions {

		@Option("Discard Off-Thread Sounds")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".DiscardNonClient")
		@Comment("Discard sounds that are played from a non-client thread")
		public static boolean discardNonClientSoundPlays = true;

		@Option("Log Discarded Sounds' Stack Trace")
		@DefaultValue("false")
		@LangKey(LANG_SOUND + ".DiscardStackTrace")
		@Comment("Emit stack trace when discarding sounds")
		public static boolean logStacktraceWhenDiscarding = false;

		@Option("Enable Biomes Sounds")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".BiomeSounds")
		@Comment("Enable biome background and spot sounds")
		public static boolean enableBiomeSounds = true;

		@Option("Biome Tracks")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".BiomeTracks")
		@Comment("Play the biomes' background loops (forests, plains, oceans, rivers, wind, caves, underwater); the spot sounds (birds and other animals) are Biome Sounds' own. Off by itself where AmbientSounds plays its own")
		public static boolean enableBiomeTracks = true;

		@Option("Dimension Blacklist")
		@DefaultValue("")
		@LangKey(LANG_BIOMES + ".DimBlacklist")
		@Comment("Dimension IDs where biome sounds will not be played")
		@MovedFrom(category = "biomes")
		public static String[] dimensionBlacklist = {};

		@Option("Battle Music")
		@DefaultValue("false")
		@LangKey(LANG_SOUND + ".BattleMusic")
		@Comment("Enable/disable Battle Music (must also have BattleMusic resource pack installed to hear)")
		public static boolean enableBattleMusic = false;

		@Option("Replace Thunder")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".ReplaceThunder")
		@Comment("Replace Minecraft's thunder with Dynamic Surroundings' thunder")
		public static boolean replaceThunderSounds = true;

		@Option("Thunder Volume")
		@DefaultValue("10000")
		@LangKey(LANG_SOUND + ".ThunderVolume")
		@Comment("Sound Volume of Thunder")
		@RangeFloat(min = 15F, max = 10000F)
		public static float thunderVolume = 10000F;

		@Option("Remap Sounds")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".RemapSounds")
		@Comment("Play sounds the configs map to other sounds (bow shots) as those sounds")
		public static boolean remapSounds = true;

		@Option("Crafting Sound")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Craft")
		@Comment("Enable Item Crafted sound effect")
		public static boolean enableCraftingSound = true;

		@Option("Footstep Sounds")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".FootstepSounds")
		@Comment("Play the mod's footsteps, which sound like what is stepped on, in place of the game's; off, the game's own play. The Footsteps volume scales either")
		public static boolean enableFootstepSounds = true;

		@Option("Footsteps as Quadruped")
		@DefaultValue("false")
		@LangKey(LANG_SOUND + ".FootstepQuad")
		@Comment("Simulate quadruped with Footstep effects (horse)")
		public static boolean foostepsQuadruped = false;

		@Option("First Person Footstep Cadence")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".FootstepCadence")
		@Comment("true to match first person arm swing; false to match 3rd person leg animation")
		public static boolean firstPersonFootstepCadence = true;

		@Option("Hurt Threshold")
		@DefaultValue("0.25")
		@LangKey(LANG_PLAYER + ".HurtThreshold")
		@Comment("Percentage of player health bar remaining to trigger player hurt sound (0 disable)")
		@RangeFloat(min = 0, max = 0.5F)
		@MovedFrom(category = "player")
		@Slider(decimals = 2)
		public static float playerHurtThreshold = 0.25F;

		@Option("Hunger Threshold")
		@DefaultValue("8")
		@LangKey(LANG_PLAYER + ".HungerThreshold")
		@Comment("Amount of food bar remaining to trigger player hunger sound (0 disable)")
		@RangeInt(min = 0, max = 10)
		@MovedFrom(category = "player")
		@Slider
		public static int playerHungerThreshold = 8;

		@Option(CONFIG_SOUND_SETTINGS)
		@Hidden
		@DefaultValue("minecraft:block.water.ambient cull,minecraft:block.lava.ambient cull,minecraft:entity.sheep.ambient cull,minecraft:entity.chicken.ambient cull,minecraft:entity.cow.ambient cull,minecraft:entity.pig.ambient cull,dsurround:bison block,dsurround:elephant block,dsurround:gnatt block,dsurround:insectbuzz block,dsurround:hiss block,dsurround:rattlesnake block")
		@LangKey(LANG_SOUND + ".SoundSettings")
		@Comment("Configure how each individual sound will be handled (block, cull, and volume scale)")
		//@formatter:off
		public static String[] soundSettings = {
				"minecraft:block.water.ambient cull",
				"minecraft:block.lava.ambient cull",
				"minecraft:entity.sheep.ambient cull",
				"minecraft:entity.chicken.ambient cull",
				"minecraft:entity.cow.ambient cull",
				"minecraft:entity.pig.ambient cull",
				"dsurround:bison block",
				"dsurround:elephant block",
				"dsurround:gnatt block",
				"dsurround:insectbuzz block",
				"dsurround:hiss block",
				"dsurround:rattlesnake block"
			};
		//@formatter:on

		@Option("Volume Under Records")
		@DefaultValue("30")
		@LangKey(LANG_SOUND + ".RecordDucking")
		@RangeInt(min = 0, max = 100)
		@Comment("While a jukebox plays a record nearby, the mod's biome ambience, animal calls and weather sounds play at this volume, in percent, and music lower still (its square: 30 leaves music at 9). Whole within 8 blocks of the record, easing to none at 64, and less as the game's Jukebox/Note Blocks slider turns records down. 100 turns it off. Also on the game's Music & Sounds screen")
		@Slider
		public static int recordDucking = 30;

		// As the 26.x line's Configuration.CategoryVolumes: groups of sounds the game's own sliders don't set apart
		@Category("categoryvolumes")
		@LangKey(ModOptions.PREFIX + ".sound.categoryvolumes")
		@Comment("Volumes for groups of sounds the game's own sliders don't set apart, each multiplying the sliders a sound already has. Also on the game's Music & Sounds screen")
		public static class categoryVolumes {

			@Option("Footsteps")
			@DefaultValue("100")
			@LangKey(LANG_SOUND + ".VolumeFootsteps")
			@RangeInt(min = 0, max = 400)
			@Comment("Volume of footsteps, in percent: every step sound, the game's, the mod's and other mods', and the mod's footstep accents. 100 plays them as they are; it multiplies the Players, Hostile and Friendly Creatures sliders. At 0 they're silent, and the mod's own footsteps aren't worked out at all")
			@Slider
			public static int footsteps = 100;

			@Option("Biomes")
			@DefaultValue("100")
			@LangKey(LANG_SOUND + ".VolumeBiomes")
			@RangeInt(min = 0, max = 400)
			@Comment("Volume of the mod's biome ambience, in percent: forests, oceans, rivers, wind, caves, crickets, villages. 100 plays it as it is; it multiplies the Ambient slider. At 0 it isn't played at all")
			@Slider
			public static int biomes = 100;

			@Option("Animals")
			@DefaultValue("100")
			@LangKey(LANG_SOUND + ".VolumeAnimals")
			@RangeInt(min = 0, max = 400)
			@Comment("Volume of the animal calls the mod plays: birds, owls, wolves, coyotes, jackals, seagulls, whales, frogs, insects. 100 plays them as they are; it multiplies the slider each plays under. At 0 they aren't played at all")
			@Slider
			public static int animals = 100;

			@Option("Block Ambience")
			@DefaultValue("100")
			@LangKey(LANG_SOUND + ".VolumeBlockAmbience")
			@RangeInt(min = 0, max = 400)
			@Comment("Volume of the sounds blocks around the player make: waterfalls, dripping water, ice, soul sand, nether brick, bookshelves. 100 plays them as they are; it multiplies the slider each plays under. At 0 they aren't played at all")
			@Slider
			public static int blockAmbience = 100;
		}
	}

	@Category(CATEGORY_SCARY_CONTENT)
	@LangKey(ModOptions.PREFIX + ".scarycontent")
	@Comment("Content some find scary")
	public static class scaryContent {

		@Option("Allow Scary Content")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".scarycontent.AllowScaryContent")
		@Comment("Enables content that is considered scary: scary sounds (wolves howling at night, a growl underground, a heartbeat when hurt), branched lightning, and apparitions")
		public static boolean allowScaryContent = true;

		/**
		 * Whether branched lightning is drawn as far as the options go: switched on, and scary content allowed (the
		 * 26.x line's lightningAllowed)
		 */
		public static boolean lightningAllowed() {
			return allowScaryContent && weatherOptions.storms.enableLightning;
		}
	}

	@Category(CATEGORY_FOOTSTEPS)
	@LangKey(ModOptions.PREFIX + ".footsteps")
	@Comment("Options for the sounds added to footsteps")
	public static class footstepAccents {

		@Option("Footstep Accents")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Accents")
		@Comment("Enable/disable foot step accents globally: armor, wet steps and floor squeaks")
		public static boolean enableAccents = true;

		@Option("Armor Sound")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Armor")
		@Comment("Enable/disable armor sounds when moving")
		@MovedFrom(category = "sound")
		public static boolean enableArmorAccents = true;

		@Option("Wet Steps")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Puddle")
		@Comment("Enable/disable the sound of steps in shallow water and on ground wet from the rain: a splash, a squelch on mud, a light slap on hard ground")
		@MovedFrom(category = "sound")
		public static boolean enableWetSurfaceAccents = true;

		@Option("Floor Squeaks")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".FloorSqueaks")
		@Comment("Enable/disable the occasional squeak of a wooden floor underfoot")
		@MovedFrom(category = "sound")
		public static boolean enableFloorSqueaks = true;
	}

	@Category(CATEGORY_BLOCK_EFFECTS)
	@LangKey(ModOptions.PREFIX + ".blockeffects")
	@Comment("Options for block effects")
	public static class blockEffects {

		@Option("Block Effect Range")
		@DefaultValue("40")
		@LangKey(LANG_EFFECTS + ".BlockEffectRange")
		@RangeInt(min = 16, max = 64)
		@Comment("Radius around the player, in blocks, where always-on block effects (waterfalls, steam, fountains) are found and shown; past 32, at more cost")
		@MovedFrom(category = "effects", value = "Block Effect Range")
		@MovedFrom(category = "effects", value = "Special Effect Range")
		@Slider
		public static int blockEffectRange = 40;

		@Option("Enable Steam")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Steam")
		@Comment("Enable Steam Jets where lava meets water")
		@MovedFrom(category = "effects")
		public static boolean steamColumnEnabled = true;

		@Option("Enable Bubbles")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Bubble")
		@Comment("Enable BubbleJetEffect Jets under water")
		@MovedFrom(category = "effects")
		public static boolean bubbleColumnEnabled = true;

		@Option("Enable DustJetEffect Motes")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Dust")
		@Comment("Enable DustJetEffect motes dropping from blocks")
		@MovedFrom(category = "effects")
		public static boolean enableDustJets = true;

		@Option("Enable FountainJetEffect")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Fountain")
		@Comment("Enable FountainJetEffect jets")
		@MovedFrom(category = "effects")
		public static boolean enableFountainJets = true;

		@Option("Style of rain water ripple")
		@DefaultValue("pixelated")
		@LangKey(LANG_RAIN + ".RippleStyle")
		@Comment("original (round), circle (darker round), square or pixelated")
		@MovedFrom(category = "rain")
		public static RippleStyle waterRippleStyle = RippleStyle.PIXELATED;

		@Option("Enable Beach Waves")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".BeachWaves")
		@Comment("Enable/disable waves lapping on the shores of oceans and large lakes, bigger in a storm")
		@MovedFrom(category = "effects")
		public static boolean enableBeachWaves = true;
	}

	@Category(CATEGORY_WATERFALLS)
	@LangKey(ModOptions.PREFIX + ".waterfalls")
	@Comment("Options for waterfalls")
	public static class waterfallOptions {

		@Option("Enable Water Splash")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Splash")
		@Comment("Enable Water Splash effects when water spills down")
		@MovedFrom(category = "effects")
		public static boolean enableWaterfalls = true;

		@Option("Waterfall Sounds")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WaterfallSounds")
		@Comment("Enable/disable sounds from waterfalls, and from water stepping down a block")
		public static boolean enableSounds = true;

		@Option("Waterfall Particles")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WaterfallParticles")
		@Comment("Enable/disable particles from waterfalls: their splashes, and the mist, foam and rings where they land")
		public static boolean enableParticles = true;

		@Option("Waterfall Cutoff")
		@DefaultValue("0")
		@LangKey(LANG_EFFECTS + ".WaterfallCutoff")
		@RangeInt(min = 0, max = 16)
		@Comment("Waterfall strength below which sounds will not play (> 10 to turn off)")
		@MovedFrom(category = "effects")
		@Slider
		public static int waterfallCutoff = 0;

		@Option("Enable Waterfall Mist")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WaterfallMist")
		@Comment("Enable/disable mist where waterfalls land: puffs that churn in the air the falling water drives, fading softly into the rock")
		@MovedFrom(category = "effects")
		public static boolean enableMist = true;

		@Option("Waterfall Mist Style")
		@DefaultValue("mist")
		@LangKey(LANG_EFFECTS + ".WaterfallMistStyle")
		@Comment("How waterfall mist looks: mist, soft puffs that fade into the water and rock, or vanilla, the game's own smoke puffs, tinted by the water")
		public static PuffStyle mistStyle = PuffStyle.MIST;

		@Option("Enable Water Froth")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WaterFroth")
		@Comment("Enable/disable water froth: foam on the water, carried along by the current, around where waterfalls land and on every step where flowing water drops a block (with a gentle sound)")
		@MovedFrom(category = "effects")
		public static boolean enableFroth = true;

		@Option("Enable Waterfall Rings")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WaterfallRings")
		@Comment("Enable/disable rings spreading on still water where waterfalls land, in the rain ripples' style")
		@MovedFrom(category = "effects")
		public static boolean enableRings = true;
	}

	@Category(CATEGORY_FLAME_JETS)
	@LangKey(ModOptions.PREFIX + ".flamejets")
	@Comment("Options for flame jets")
	public static class flameJetOptions {

		@Option("Enable FireJetEffect Jets")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Fire")
		@Comment("Enable/disable flame jets over lava and nether wart")
		@MovedFrom(category = "effects")
		@MovedFrom(category = "blockeffects")
		public static boolean enableFlameJets = true;

		@Option("Enable Flame Jet Light")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".FlameJetLight")
		@Comment("Enable/disable the flicker of flame jets' and burning mobs' light on their surroundings (needs shaders; not with a shader pack)")
		public static boolean enableLight = true;
	}

	@Category(CATEGORY_FIREFLIES)
	@LangKey(ModOptions.PREFIX + ".fireflies")
	@Comment("Options for fireflies")
	public static class fireflyOptions {

		@Option("Enable Fireflies")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Fireflies")
		@Comment("Enable Firefly effect around plants")
		@MovedFrom(category = "effects")
		public static boolean enableFireflies = true;

		@Option("Enable Firefly Glow")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".FireflyGlow")
		@Comment("Enable/disable a soft glow around fireflies")
		@MovedFrom(category = "effects")
		public static boolean enableGlow = true;

		@Option("Enable Firefly Light")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".FireflyLight")
		@Comment("Enable/disable fireflies lighting the grass, leaves and ground close to them (needs shaders; not with a shader pack)")
		@MovedFrom(category = "effects")
		public static boolean enableLight = true;
	}

	@Category(CATEGORY_ENTITY_EFFECTS)
	@LangKey(ModOptions.PREFIX + ".entityeffects")
	@Comment("Options for entity effects")
	public static class entityEffects {

		@Option("Entity Effect Range")
		@DefaultValue("32")
		@LangKey(LANG_EFFECTS + ".EntityEffectRange")
		@RangeInt(min = 16, max = 64)
		@Comment("Radius around the player, in blocks, within which entities have their effects (footsteps, breath, chat, badges)")
		@MovedFrom(category = "effects", value = "Entity Effect Range")
		@MovedFrom(category = "effects", value = "Special Effect Range")
		@Slider
		public static int entityEffectRange = 32;

		@Option("Show Frost Breath")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".ShowBreath")
		@Comment("Show player breath in cold weather and underwater")
		@MovedFrom(category = "effects")
		public static boolean enableBreathEffect = true;

		@Option("Jump Sound")
		@DefaultValue("false")
		@LangKey(LANG_SOUND + ".Jump")
		@Comment("Enable player Jump sound effect")
		@MovedFrom(category = "sound")
		public static boolean enableJumpSound = false;

		@Option("Swing Sound")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Swing")
		@Comment("Enable/disable item swing sounds")
		@MovedFrom(category = "sound")
		public static boolean enableSwingEffect = true;

		@Option("Toolbar Sound")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".Equip")
		@Comment("Play an item's sound as it is taken in hand: another hotbar slot selected, an empty hand taking something up")
		@MovedFrom(category = "sound", value = "Equip Sound")
		public static boolean enablePlayerToolbarEffect = true;

		@Option("Bow Pull Sound")
		@DefaultValue("true")
		@LangKey(LANG_SOUND + ".BowPull")
		@Comment("Play the sound of a bow drawn")
		public static boolean enableBowPull = true;

		@Option("Damage Popoffs")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Popoffs")
		@Comment("Controls display of damage pop-offs when an entity is damaged/healed")
		@MovedFrom(category = "effects")
		public static boolean enableDamagePopoffs = true;

		@Option("Show Crit Words")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".CritWords")
		@Comment("Display random power word on critical hit")
		@MovedFrom(category = "effects")
		public static boolean showCritWords = true;

		@Option("Footprints")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".Footprints")
		@Comment("Enable player footprints")
		@MovedFrom(category = "effects")
		public static boolean enableFootprints = true;

		@Option("Footprint Style")
		@DefaultValue("lowres_square")
		@LangKey(LANG_EFFECTS + ".FootprintStyle")
		@Comment("shoe (shoe print), square (square print), horseshoe (horse hoof), bird, paw, square_solid (solid square) or lowres_square (low resolution square)")
		@MovedFrom(category = "effects")
		public static FootprintStyle footprintStyle = FootprintStyle.LOWRES_SQUARE;

		@Option("Enable Splash Rings")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".SplashRings")
		@Comment("Enable/disable rings spreading on still water where a player or mob falls in")
		@MovedFrom(category = "effects")
		public static boolean enableSplashRings = true;

		@Option("Enable Bobbing Rings")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".BobbingRings")
		@Comment("Enable/disable rings on the water from a player or mob bobbing at the surface, and the wake of one moving through it")
		@MovedFrom(category = "effects")
		public static boolean enableBobbingRings = true;

		@Option("Burning Mob Flames")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".BurningEffect")
		@Comment("Enable/disable flames like a flame jet's on burning mobs, in place of vanilla's flat fire. Vanilla's fire stays past the entity effect range, with Particles on Minimal and while a shader pack is in use")
		public static boolean enableBurningEffect = true;

		@Option("Death Mist")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".DeathPuffs")
		@Comment("Enable/disable dark mist where a mob's body vanishes when it dies, in place of vanilla's white puffs")
		public static boolean enableDeathPuffs = true;
	}

	@Category(CATEGORY_PARTICLES)
	@LangKey(ModOptions.PREFIX + ".particles")
	@Comment("Options for tweaking particle behavior")
	public static class particleTweaks {

		@Option("Wind Blows Particles")
		@DefaultValue("true")
		@LangKey(LANG_EFFECTS + ".WindBlowsParticles")
		@Comment("Smoke, steam, breath and flames drift with the wind, as far as they are out in the weather")
		@MovedFrom(category = "effects")
		public static boolean windBlowsParticles = true;

		@Option("Leaves Settle")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".particles.LeavesSettle")
		@Comment("Falling leaves settle where they land and fade a few seconds later; on water they float, drifting with the wind and the current, and a strong wind picks them up again")
		public static boolean leavesSettle = true;

		@Option("Disable Arrow Critical Particle Trail")
		@DefaultValue("false")
		@LangKey(LANG_ASM + ".DisableArrow")
		@Comment("Disable particle trail left by an arrow when it flies")
		@MovedFrom(category = "asm")
		public static boolean suppressProjectileParticleTrails = false;

		@Option("Suppress Potion Particles")
		@DefaultValue("false")
		@LangKey(LANG_PLAYER + ".PotionParticles")
		@Comment("Suppress rendering of player's potion particles")
		@MovedFrom(category = "player")
		public static boolean suppressPotionParticles = false;

		@Option("Disable Water Suspend Particles")
		@DefaultValue("false")
		@LangKey(LANG_EFFECTS + ".Suspend")
		@Comment("Enable/disable water depth particle effect")
		@RestartRequired(server = true)
		@MovedFrom(category = "effects")
		public static boolean disableWaterSuspendParticle = false;
	}

	@Category(CATEGORY_WEATHER)
	@LangKey(ModOptions.PREFIX + ".weather")
	@Comment("Options for weather")
	public static class weatherOptions {

		@Option("Enable Weather Control")
		@DefaultValue("true")
		@LangKey(LANG_ASM + ".EnableWeather")
		@Comment("Enable weather rendering and handling")
		@MovedFrom(category = "asm")
		public static boolean enableWeatherASM = true;

		@Option("Window Frost")
		@DefaultValue("true")
		@LangKey(LANG_RAIN + ".WindowFrost")
		@Comment("Frost on the outside of windows in the cold, thickest before sunrise (needs shaders; off under a shader pack)")
		@MovedFrom(category = "rain")
		public static boolean enableWindowFrost = true;

		@Option("Window Frost Style")
		@DefaultValue("overall")
		@LangKey(LANG_RAIN + ".WindowFrostStyle")
		@Comment("How frost covers a window: overall, in from the edges until the whole pane is frosted, or frame, thick along the window's edges and deepest in its corners, the middle staying clear, with snow banked on the sill")
		public static WindowFrostStyle windowFrostStyle = WindowFrostStyle.OVERALL;

		@Option("Wind-Blown Debris")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".weather.WindDebris")
		@Comment("A strong wind picks up bits of the plants around you: petals first, then blades of grass, and in a gale the twigs of dead bushes, and whole dead bushes break off and roll away as tumbleweeds. They settle when the wind drops and fade, and float on water")
		public static boolean enableWindDebris = true;

		@Option("Wind Debris Density")
		@DefaultValue("100")
		@RangeInt(min = 25, max = 100)
		@LangKey(ModOptions.PREFIX + ".weather.WindDebrisDensity")
		@Comment("How much debris the wind picks up, and the most pieces about at once, as a percent of the most (300 pieces and 8 tumbleweeds)")
		@Slider
		public static int windDebrisDensity = 100;

		@Category("storms")
		@LangKey(ModOptions.PREFIX + ".weather.storms")
		@Comment("Options for storms: their strength, sounds and lightning")
		public static class storms {

			@Option("Use Vanilla Algorithms")
			@DefaultValue("false")
			@LangKey(LANG_RAIN + ".VanillaRain")
			@Comment("Let Vanilla handle rain intensity and time windows")
			@RestartRequired
			@MovedFrom(category = "rain")
			public static boolean doVanillaRain = false;

			@Option("Default Minimum Rain Strength")
			@DefaultValue("0.0")
			@LangKey(LANG_RAIN + ".MinRainStrength")
			@RangeFloat(min = 0.0F, max = 1.0F)
			@Comment("Default minimum rain strength for a dimension")
			@MovedFrom(category = "rain")
			@Slider(decimals = 2)
			public static float defaultMinRainStrength = 0.0F;

			@Option("Default Maximum Rain Strength")
			@DefaultValue("1.0")
			@LangKey(LANG_RAIN + ".MaxRainStrength")
			@RangeFloat(min = 0.0F, max = 1.0F)
			@Comment("Default maximum rain strength for a dimension")
			@MovedFrom(category = "rain")
			@Slider(decimals = 2)
			public static float defaultMaxRainStrength = 1.0F;

			@Option("Use Vanilla Rain Sound")
			@DefaultValue("false")
			@LangKey(LANG_RAIN + ".UseVanillaSound")
			@Comment("Use the Vanilla rain sound rather than the modified one")
			@RestartRequired(server = true)
			@MovedFrom(category = "rain")
			public static boolean useVanillaRainSound = false;

			@Option("Rain on Surfaces")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".RainSurfaces")
			@Comment("The rain sounds like what it falls on: duller on grass and sand, ringing on metal, ticking on glass, pattering on leaves, hissing on water")
			@MovedFrom(category = "rain")
			public static boolean enableRainSurfaces = true;

			@Option("Branched Lightning")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".EnableLightning")
			@Comment("Enable/disable lightning in the sky of a thunderstorm (bolts, spider lightning, flashes in the cloud) with its thunder, and the game's bolts drawn branched; needs shaders, and its thunder takes the place of the background thunder")
			@MovedFrom(category = "rain")
			public static boolean enableLightning = true;

			@Option("Enable Background Thunder")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".EnableThunder")
			@Comment("Allow background thunder when storming")
			@MovedFrom(category = "rain")
			public static boolean allowBackgroundThunder = true;

			@Option("Rain Intensity for Background Thunder")
			@DefaultValue("0.75")
			@LangKey(LANG_RAIN + ".ThunderThreshold")
			@RangeFloat(min = 0)
			@Comment("Minimum rain intensity level for background thunder to occur")
			@MovedFrom(category = "rain")
			public static float stormThunderThreshold = 0.75F;
		}

		@Category("precipitation")
		@LangKey(ModOptions.PREFIX + ".weather.precipitation")
		@Comment("Options for rain and snow as they fall and land")
		public static class precipitation {

			@Option("Particle Weather")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".ParticleWeather")
			@Comment("Draw rain and snow as single drops and flakes around the player rather than sheets (off under a shader pack)")
			@MovedFrom(category = "rain")
			public static boolean enableParticlePrecipitation = true;

			@Option("Particle Weather on the GPU")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".ParticleWeatherOnGpu")
			@Comment("Have the graphics card make particle weather's drops each frame, rather than the CPU (needs shaders)")
			@MovedFrom(category = "rain")
			public static boolean gpuDrops = true;

			@Option("Precipitation Density")
			@DefaultValue("100")
			@RangeInt(min = 25, max = 100)
			@LangKey(LANG_RAIN + ".PrecipitationDensity")
			@Comment("How many drops of particle rain and snow there are, as a percent of the most (the Particles video setting lowers it further)")
			@Slider
			public static int precipitationDensity = 100;

			@Option("Precipitation Range")
			@DefaultValue("14")
			@RangeInt(min = 8, max = 32)
			@LangKey(LANG_RAIN + ".PrecipitationRange")
			@Comment("How far from the player, in blocks, particle rain and snow are drawn")
			@Slider
			public static int precipitationRange = 14;

			@Option("Rain Drop Size")
			@DefaultValue("100")
			@RangeInt(min = 50, max = 250)
			@LangKey(LANG_RAIN + ".RainDropScale")
			@Comment("How big particle rain drops are drawn, as a percent of their usual size")
			@Slider
			public static int rainDropScale = 100;

			@Option("Rain Tint")
			@DefaultValue("15")
			@RangeInt(min = 0, max = 100)
			@LangKey(LANG_RAIN + ".RainTint")
			@Comment("How blue particle rain is, falling and running down windows: 0 is a nearly colorless pale gray, 100 a deep blue")
			@Slider
			public static int rainTint = 15;

			@Option("Snowflake Size")
			@DefaultValue("100")
			@RangeInt(min = 50, max = 200)
			@LangKey(LANG_RAIN + ".SnowflakeScale")
			@Comment("How big particle snowflakes are drawn, as a percent of their usual size")
			@Slider
			public static int snowflakeScale = 100;

			@Option("Dust Style")
			@DefaultValue("motes")
			@LangKey(LANG_RAIN + ".DustStyle")
			@Comment("How dust storms look with particle weather (Desert Fog on): puffs, large faint puffs, or motes, fine grains in shades of the dust's color filling the air and blowing with the wind, more of them as the storm grows")
			public static DustStyle dustStyle = DustStyle.MOTES;

			@Option("Snow on Sides")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".SnowOnSides")
			@Comment("With particle weather on, snowflakes blown against the side of a wall, leaves or a tree trunk stick there for a moment before melting, as they do on the ground")
			@MovedFrom(category = "rain")
			public static boolean enableSnowOnSides = true;

			@Option("Window Streaks")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".WindowStreaks")
			@Comment("Rain runs down the windward side of windows near the player, and drips off their bottom edge")
			@MovedFrom(category = "rain")
			public static boolean enableWindowStreaks = true;

			@Option("Drips After Rain")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".AfterRainDrips")
			@Comment("Water drips from leaves and overhanging edges for a while after the rain stops")
			public static boolean enableAfterRainDrips = true;

			@Option("Enable Netherrack and Magma Splash Effect")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".EnableMagmaNetherrack")
			@Comment("Enable lava particle rain splash effect on Netherrack and Magma blocks")
			@MovedFrom(category = "rain")
			public static boolean enableNetherrackMagmaSplashEffect = true;
		}

		@Category("sky")
		@LangKey(ModOptions.PREFIX + ".weather.sky")
		@Comment("Options for the sky: its clouds, rainbows and halos")
		public static class sky {

			@Option("Enable Dynamic Clouds")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".DynamicClouds")
			@Comment("Clouds that change with the weather: scattered puffs that build up through fair afternoons, a low dark deck in a storm, towering in a thunderstorm. Drawn in place of vanilla's clouds (needs shaders; not with a shader pack). Experimental")
			public static boolean enableDynamicClouds = true;

			@Option("Sky Style")
			@DefaultValue("blocky")
			@LangKey(LANG_RAIN + ".SkyStyle")
			@Comment("How rainbows, moonbows and halos look: blocky, flat stripes stepping in blocks to suit the game, or realistic, their colors worked out from how light passes through raindrops and ice")
			public static SkyStyle skyStyle = SkyStyle.BLOCKY;

			@Option("Enable Rainbows")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".Rainbows")
			@Comment("As rain eases off with the sun low, a rainbow can show in the sky opposite the sun; after a strong storm, a fainter second bow outside it. By a full moon, a pale moonbow (needs shaders; not with a shader pack). Experimental")
			public static boolean enableRainbows = true;

			@Option("Rainbow Chance")
			@DefaultValue("50")
			@RangeInt(min = 0, max = 100)
			@LangKey(LANG_RAIN + ".RainbowChance")
			@Comment("How likely rain clearing with the sun low is to leave a rainbow, as a percent")
			@Slider
			public static int rainbowChance = 50;

			@Option("Enable Halos")
			@DefaultValue("true")
			@LangKey(LANG_RAIN + ".Halos")
			@Comment("In cold biomes, under a clear sky, ice in the air can ring the sun with a halo, with a bright sun dog either side of it (needs shaders; not with a shader pack). Experimental")
			public static boolean enableHalos = true;

			@Option("Halo Chance")
			@DefaultValue("25")
			@RangeInt(min = 0, max = 100)
			@LangKey(LANG_RAIN + ".HaloChance")
			@Comment("How likely a quarter of a day of cold fair weather is to have a halo, as a percent")
			@Slider
			public static int haloChance = 25;
		}
	}

	@Category(CATEGORY_SEASONS)
	@LangKey(ModOptions.PREFIX + ".seasons")
	@Comment("What follows the season, and the mod's own simulated seasons, for when no seasons mod is installed")
	public static class seasonOptions {

		@Option("Seasonal Leaf Thinning")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".seasons.LeafThinning")
		@Comment("Trees thin out as their leaves fall in late autumn, are bare through winter and are in leaf again by spring. With simulated seasons or Serene Seasons, and Fancy graphics only")
		public static boolean seasonalLeafThinning = true;

		@Option("Seasonal Falling Leaves")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".seasons.FallingLeaves")
		@Comment("Leaves drift down from the trees now and then, as in newer Minecraft: many more as they thin in autumn and few from bare ones in winter, and more in a strong wind when Wind Blows Particles is on")
		public static boolean seasonalFallingLeaves = true;

		@Option("Windstorms")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".seasons.Windstorms")
		@Comment("On some autumn days, and often in early spring, a dry windstorm blows through for a few hours, as strong as a storm's wind with no rain. With no seasons, one blows through on a few days of any time of year")
		public static boolean enableWindstorms = true;

		@Category("simulated")
		@LangKey(ModOptions.PREFIX + ".seasons.simulated")
		@Comment("The mod's own seasons, for when no seasons mod is installed: the year, how long each season lasts, and what changes with it only there")
		public static class simulated {

			@Option("Enable Simulated Seasons")
			@DefaultValue("false")
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.Enable")
			@Comment("Enable/disable simulated seasons: a year of four seasons, three parts each, that looks different as it goes. Purely visual, and off while a seasons mod is installed")
			public static boolean enableSimulatedSeasons = false;

			@Option("Spring Days")
			@DefaultValue("8")
			@RangeInt(min = 0, max = 30)
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.SpringDays")
			@Comment("How many days each part of spring lasts (early, mid and late spring): 0 skips spring")
			public static int springDays = 8;

			@Option("Summer Days")
			@DefaultValue("8")
			@RangeInt(min = 0, max = 30)
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.SummerDays")
			@Comment("How many days each part of summer lasts: 0 skips summer")
			public static int summerDays = 8;

			@Option("Autumn Days")
			@DefaultValue("8")
			@RangeInt(min = 0, max = 30)
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.AutumnDays")
			@Comment("How many days each part of autumn lasts: 0 skips autumn")
			public static int autumnDays = 8;

			@Option("Winter Days")
			@DefaultValue("8")
			@RangeInt(min = 0, max = 30)
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.WinterDays")
			@Comment("How many days each part of winter lasts: 0 skips winter. With every season at 0, the year stands still in mid spring")
			public static int winterDays = 8;

			@Option("Seasonal Temperature")
			@DefaultValue("true")
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.Temperature")
			@Comment("The season warms and cools the world: snow instead of rain in winter where it is cool enough, frost and breath when it is cold")
			public static boolean seasonalTemperature = true;

			@Option("Seasonal Leaf Colors")
			@DefaultValue("true")
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.LeafColors")
			@Comment("Leaves turn yellow, orange and red in autumn, tree by tree, brown in winter and fresh green in spring")
			public static boolean seasonalLeafColors = true;

			@Option("Seasonal Grass Colors")
			@DefaultValue("true")
			@LangKey(ModOptions.PREFIX + ".seasons.simulated.GrassColors")
			@Comment("Grass yellows and browns through autumn, dulls to straw in winter and greens again in spring")
			public static boolean seasonalGrassColors = true;
		}
	}

	@Category(CATEGORY_FOG)
	@LangKey(LANG_FOG)
	@Comment("Options for fog effects")
	public static class fogOptions {

		@Option("Enable Fog Processing")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".Enable")
		@Comment("Enable/disable fog processing")
		public static boolean enableFogEffects = true;

		@Option("Morning Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".EnableMorning")
		@Comment("Show morning fog that eventually burns off")
		public static boolean enableMorningFog = true;

		@Option("Morning Fog Chance")
		@DefaultValue("1")
		@RangeInt(min = 1, max = 10)
		@LangKey(LANG_FOG + ".MorningFogChance")
		@Comment("Chance morning fog will occurs expressed as 1 in N (1 means always)")
		@Slider
		public static int morningFogChance = 1;

		@Option("Biomes Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".BiomeFog")
		@Comment("Enable biome specific fog density and color")
		public static boolean enableBiomeFog = true;

		@Option("Weather Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".EnableWeather")
		@Comment("Increase fog based on the strength of rain")
		public static boolean enableWeatherFog = true;

		@Option("Bedrock Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".EnableBedrock")
		@Comment("Increase fog at bedrock layers")
		public static boolean enableBedrockFog = true;

		@Option("Desert Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".DesertFog")
		@Comment("Enable/disable desert fog when raining")
		public static boolean allowDesertFog = true;

		@Option("Elevation Haze")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".ElevationHaze")
		@Comment("Higher the player elevation the more haze that is experienced")
		public static boolean enableElevationHaze = true;

		@Option("Ground Fog")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".GroundFog")
		@Comment("Enable/disable mist lying low over the ground in the biomes given it (swamps, spooky woods), thickest from dusk until the morning; needs shaders")
		public static boolean enableGroundFog = true;

		@Option("Ground Fog Quality")
		@DefaultValue("fast")
		@LangKey(LANG_FOG + ".GroundFogQuality")
		@Comment("How finely the ground fog is drawn: fast (a third of the screen's size each way), fancy (half) or fabulous (full size: the most GPU work)")
		public static GroundFogQuality groundFogQuality = GroundFogQuality.FAST;

		@Option("Heat Haze")
		@DefaultValue("true")
		@LangKey(LANG_FOG + ".HeatHaze")
		@Comment("Enable/disable the air wavering with heat over lava and magma, and where it is hot (the Nether, deserts in the sun); needs shaders")
		public static boolean enableHeatHaze = true;

		@Option("Heat Haze Strength")
		@DefaultValue("40")
		@LangKey(LANG_FOG + ".HeatHazeStrength")
		@RangeInt(min = 10, max = 200)
		@Comment("How strongly the heat haze bends what is seen through it, in percent")
		@Slider
		public static int heatHazeStrength = 40;
	}

	@Category(CATEGORY_AURORA)
	@LangKey(LANG_AURORA)
	@Comment("Options for auroras")
	public static class auroraOptions {

		@Option("Enabled")
		@DefaultValue("true")
		@LangKey(LANG_AURORA + ".EnableAurora")
		@Comment("Enable/disable aurora processing and rendering")
		public static boolean enableAuroras = true;

		@Option("Chance")
		@DefaultValue("33")
		@LangKey(LANG_AURORA + ".Chance")
		@Comment("Percent of nights with an aurora")
		@RangeInt(min = 0, max = 100)
		@Slider
		public static int chance = 33;

		@Option("Style")
		@DefaultValue("classic")
		@LangKey(LANG_AURORA + ".Style")
		@Comment("How auroras look: classic (curtains, next to no cost) or cinematic (sweeping ribbons across the sky, a pass over the screen: real GPU work)")
		public static AuroraStyle style = AuroraStyle.CLASSIC;

		@Category("classic")
		@LangKey(ModOptions.PREFIX + ".aurora.classic")
		@Comment("Options for the classic aurora")
		public static class classic {

			@Option("Maximum Bands")
			@DefaultValue("3")
			@LangKey(LANG_AURORA + ".MaxBands")
			@Comment("Maximum number of bands to render")
			@RangeInt(min = 1, max = 3)
			@MovedFrom(category = "aurora")
			@Slider
			public static int maxBands = 3;
		}

		@Category("cinematic")
		@LangKey(ModOptions.PREFIX + ".aurora.cinematic")
		@Comment("Options for the cinematic aurora")
		public static class cinematic {

			@Option("Cinematic Quality")
			@DefaultValue("fast")
			@LangKey(LANG_AURORA + ".CinematicQuality")
			@Comment("How finely the cinematic aurora is drawn: fast (half the screen's size each way) or fancy (full size, about four times the GPU's work)")
			@MovedFrom(category = "aurora")
			public static AuroraQuality quality = AuroraQuality.FAST;
		}
	}

	@Category(CATEGORY_WORLD_ACTORS)
	@LangKey(ModOptions.PREFIX + ".worldactors")
	@Comment("Configuration options for world actors: dust devils and the like")
	public static class worldActorOptions {

		@Option("World Actors")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.WorldActors")
		@Comment("Enable/disable world actors: things that move through the world on their own, such as dust devils, seen alike by everyone nearby")
		public static boolean enableWorldActors = true;

		@Option("Dust Devils")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.DustDevils")
		@Comment("Enable/disable dust devils: whirls of dust crossing deserts, badlands and savannas on clear days")
		public static boolean enableDustDevils = true;

		@Option("Waterspouts")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.Waterspouts")
		@Comment("Enable/disable waterspouts: funnels of cloud over open sea, rare in fair weather and more often in storms")
		public static boolean enableWaterspouts = true;

		@Option("Snowspouts")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.Snowspouts")
		@Comment("Enable/disable snowspouts: whirls of powder snow crossing snowy plains and frozen lakes on clear days")
		public static boolean enableSnowspouts = true;

		@Option("Firespouts")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.Firespouts")
		@Comment("Enable/disable firespouts: whirls of fire over the Nether's lava lakes, lighting what is around them")
		public static boolean enableFirespouts = true;

		@Option("Wisps")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.Wisps")
		@Comment("Enable/disable wisps: pale lights over marshes at night, and soul-fire lights over the Nether's soul sand, that go out as you come near")
		public static boolean enableWisps = true;

		@Option("Apparitions")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".worldactors.Apparitions")
		@Comment("Enable/disable apparitions: a pale, translucent figure that wanders dark forests and swamps at night, turning to watch you, and fades away as you come near. Off while scary content is off")
		public static boolean enableApparitions = true;
	}

	@Category(CATEGORY_MUSIC_MANAGER)
	@LangKey(ModOptions.PREFIX + ".musicmanager")
	@Comment("Whether the mod's music manager replaces the game's, how long the music waits between songs, whether biome music plays in creative mode and creative music outside it, and whether a toast names the song")
	public static class musicManagerOptions {

		@Option("Replace Music Manager")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".musicmanager.ReplaceMusicManager")
		@Comment("Replace Minecraft's music manager with the mod's, which plays the music the biome configs and resource packs give each biome")
		@RestartRequired
		public static boolean replaceMusicManager = true;

		@Option("Reduce Music Wait Time")
		@DefaultValue("0")
		@LangKey(ModOptions.PREFIX + ".musicmanager.ReduceWaitTime")
		@RangeInt(min = 0, max = 100)
		@Comment("Reduce the wait time between songs by a percentage (with the mod's music manager)")
		@Slider
		public static int reduceWaitTime = 0;

		@Option("Play Biome Music While Creative")
		@DefaultValue("false")
		@LangKey(ModOptions.PREFIX + ".musicmanager.PlayBiomeMusicWhileCreative")
		@Comment("Enables playing biome background music while in creative")
		public static boolean playBiomeMusicWhileCreative = false;

		@Option("Play Creative Music While Not Creative")
		@DefaultValue("false")
		@LangKey(ModOptions.PREFIX + ".musicmanager.PlayCreativeMusicWhileSurvival")
		@Comment("Adds the creative music to the songs that can play while not in creative")
		public static boolean playCreativeMusicWhileSurvival = false;

		@Option("Display Music Toasts")
		@DefaultValue("true")
		@LangKey(ModOptions.PREFIX + ".musicmanager.DisplayToastMessagesForMusic")
		@Comment("Enables display of toast messages for credited music")
		public static boolean displayToastMessagesForMusic = true;
	}

	@Category(CATEGORY_SPEECH_BUBBLES)
	@LangKey(LANG_SPEECH)
	@Comment("Options for speech bubbles and badges over mobs")
	public static class speechBubbles {

		@Option("Enable SpeechBubbles")
		@DefaultValue("false")
		@LangKey(LANG_SPEECH + ".EnableSpeechBubbles")
		@Comment("Enables/disables speech bubbles above player heads (they come from the server, which needs the mod installed; this option on the server doesn't change what it sends)")
		public static boolean enableSpeechBubbles = false;

		@Option("Enable Entity Chat")
		@DefaultValue("false")
		@LangKey(LANG_SPEECH + ".EnableEntityChat")
		@Comment("Enables/disables entity chat bubbles")
		public static boolean enableEntityChat = false;

		@Option("Display Duration")
		@DefaultValue("7")
		@LangKey(LANG_SPEECH + ".Duration")
		@RangeFloat(min = 5.0F, max = 15.0F)
		@Comment("Seconds a typical line of speech stays up; shorter lines stay for less, longer ones for more")
		@Slider(decimals = 1)
		public static float speechBubbleDuration = 7.0F;

		@Option("Visibility Range")
		@DefaultValue("16")
		@LangKey(LANG_SPEECH + ".Range")
		@RangeFloat(min = 16.0F, max = 32.0F)
		@Comment("Range at which a SpeechBubble is visible (filtering occurs server side)")
		@Slider(decimals = 0)
		public static float speechBubbleRange = 16;

		@Option("Animania Badges")
		@DefaultValue("true")
		@LangKey(LANG_SPEECH + ".AnimaniaBadges")
		@Comment("Enable/disable display of food/water badges over Animania mobs")
		@RestartRequired(server = true)
		public static boolean enableAnimaniaBadges = true;
	}

	// Shown on the config screen as a toggle for each conflict whose mod is installed (CompatibilityEntry), not as
	// a list to edit
	@Category(CATEGORY_COMPATIBILITY)
	@LangKey(LANG_COMPATIBILITY)
	@Comment("Options that only apply when certain other mods are present")
	public static class compatibility {

		@Option(CONFIG_USE_OURS_ANYWAY)
		@Hidden
		@DefaultValue("")
		@LangKey(LANG_COMPATIBILITY + ".UseOursAnyway")
		@Comment("Features that don't turn off automatically for a mod doing the same, by the names /dsconflicts gives (beach_waves, rain_ripples...): their own settings decide. weather_renderer, server_rain, music_manager, simulated_seasons and enhanced_sounds always turn off.")
		public static String[] useOursAnyway = {};
	}

	@Category(CATEGORY_DIAGNOSTICS)
	@LangKey(ModOptions.PREFIX + ".diagnostics")
	@Comment("Options for diagnostics: logging and traces")
	public static class diagnostics {

		@Option("Enable Debug Logging")
		@DefaultValue("false")
		@LangKey(LANG_LOGGING + ".EnableDebug")
		@Comment("Enables/disables debug log tracing")
		@RestartRequired
		@MovedFrom(category = "logging")
		public static boolean enableDebugLogging = false;

		@Option("Debug Flag Mask")
		@DefaultValue("0")
		@LangKey(LANG_LOGGING + ".FlagMask")
		@Comment("Bitmask for toggling various debug traces")
		@Hidden
		@MovedFrom(category = "logging")
		public static int traceMask = 0;

		@Option("Report Server Stats")
		@DefaultValue("false")
		@LangKey(LANG_LOGGING + ".ServerStats")
		@Comment("Enables/disables reporting of server TPS and memory stats (has to be enabled server side as well)")
		@MovedFrom(category = "logging")
		public static boolean reportServerStats = false;
	}

	@Category(CATEGORY_COMMANDS)
	@LangKey(commands.PREFIX)
	@Comment("Options for configuring commands")
	@RestartRequired(server = true)
	public static class commands {

		protected static final String PREFIX = ModOptions.PREFIX + ".commands";

		@Category("/ds")
		public static class ds {

			protected static final String PREFIX = commands.PREFIX + ".DS";

			@Option("name")
			@DefaultValue("ds")
			@LangKey(ds.PREFIX + ".Name")
			@Comment("Name of the command")
			public static String commandNameDS = "ds";

			@Option("alias")
			@DefaultValue("dsurround rain")
			@LangKey(ds.PREFIX + ".Alias")
			@Comment("Alias for the command")
			public static String commandAliasDS = "dsurround rain";
		}

		@Category("/calc")
		public static class calc {

			protected static final String PREFIX = commands.PREFIX + ".Calc";

			@Option("name")
			@DefaultValue("calc")
			@LangKey(calc.PREFIX + ".Name")
			@Comment("Name of the command")
			public static String commandNameCalc = "calc";

			@Option("alias")
			@DefaultValue("math")
			@LangKey(calc.PREFIX + ".Alias")
			@Comment("Alias for the command")
			public static String commandAliasCalc = "math";
		}
	}

	@Category(CATEGORY_PROFILES)
	@LangKey(profiles.PREFIX)
	@Comment("Enable/disable application of built in profiles")
	public static class profiles {

		protected static final String PREFIX = ModOptions.PREFIX + ".profiles";
		// Dynamically created during initialization
	}

	public static void load(final Configuration config) {

		ConfigProcessor.process(config, ModOptions.class);
		if (ModBase.config() != null) {
			Profiles.tickle();

			// Iterate through the config list looking for properties without
			// comments. These will be scrubbed.
			for (final String cat : config.getCategoryNames()) {
				scrubCategory(config.getCategory(cat));
			}
		}
	}

	private static void scrubCategory(final ConfigCategory category) {
		final List<String> killList = new ArrayList<>();
		for (final Entry<String, Property> entry : category.entrySet())
			if (StringUtils.isEmpty(entry.getValue().getComment()))
				killList.add(entry.getKey());

		for (final String kill : killList)
			category.remove(kill);
	}
}
