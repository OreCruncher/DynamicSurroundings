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

package org.orecruncher.dsurround.proxy;

import java.util.Arrays;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.orecruncher.dsurround.client.gui.MissingMixinException;
import org.orecruncher.dsurround.effects.particles.PointLights;
import org.orecruncher.dsurround.effects.precipitation.WindowRain;
import org.orecruncher.dsurround.effects.seasons.SeasonalTints;
import org.orecruncher.dsurround.launch.MixinSetup;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.client.fx.particle.SteamClouds;
import org.orecruncher.dsurround.processing.ParticleWeather;
import org.orecruncher.dsurround.processing.WindowFrost;
import org.orecruncher.dsurround.runtime.weather.WindService;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.lib.music.DSurroundMusicTicker;
import org.orecruncher.dsurround.lib.profiling.ProfileFiles;
import org.orecruncher.dsurround.profiling.Profiler;
import org.orecruncher.dsurround.profiling.BenchHook;
import org.orecruncher.dsurround.profiling.FrameTimes;
import org.orecruncher.dsurround.commands.CommandDSPerf;
import org.orecruncher.dsurround.commands.CommandDSProfile;
import org.orecruncher.dsurround.commands.CommandDSConfig;
import org.orecruncher.dsurround.commands.CommandDSConflicts;
import org.orecruncher.dsurround.commands.CommandDSDump;
import org.orecruncher.dsurround.commands.CommandDSMusic;
import org.orecruncher.dsurround.commands.CommandDSActor;
import org.orecruncher.dsurround.commands.CommandDSSeason;
import org.orecruncher.dsurround.commands.CommandDSWeather;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityEntityFXData;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.CapabilitySpeechData;
import org.orecruncher.dsurround.client.fx.ParticleCollections;
import org.orecruncher.dsurround.client.fx.particle.ParticleDripOverride;
import org.orecruncher.dsurround.client.gui.HumDinger;
import org.orecruncher.dsurround.client.handlers.EffectManager;
import org.orecruncher.dsurround.client.keyboard.KeyHandler;
import org.orecruncher.dsurround.gui.overlay.OverlayManager;
import org.orecruncher.dsurround.gui.overlay.plugins.ServerStatsPlugin;
import org.orecruncher.dsurround.client.renderer.AnimaniaBadge;
import org.orecruncher.dsurround.client.renderer.weather.RenderWeather;
import org.orecruncher.dsurround.client.sound.BackgroundMute;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.commands.CommandCalc;
import org.orecruncher.dsurround.client.handlers.effects.EntitySwingEffect;
import org.orecruncher.dsurround.client.handlers.scanners.BiomeSurvey;
import org.orecruncher.dsurround.event.WorldEventDetector;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.ForgeUtils;
import org.orecruncher.lib.Localization;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.task.Scheduler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.IThreadListener;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.resource.IResourceType;
import net.minecraftforge.client.resource.ISelectiveResourceReloadListener;
import net.minecraftforge.client.resource.VanillaResourceType;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ProxyClient extends Proxy implements IProxy, ISelectiveResourceReloadListener {

	@Override
	protected void registerLanguage() {
		Localization.initialize(Side.CLIENT, ModInfo.MOD_ID);
	}

	@Override
	protected void eventBusRegistrations() {
		super.eventBusRegistrations();

		register(HumDinger.class);
		register(KeyHandler.class);
		register(BackgroundMute.class);
		register(org.orecruncher.dsurround.client.sound.AudioDeviceWatch.class);
		register(RenderWeather.class);
		register(ParticleWeather.class);
		register(WindService.class);
		register(WindowFrost.class);
		register(WindowRain.class);
		register(org.orecruncher.dsurround.effects.seasons.ThinnedLeaves.class);
		register(org.orecruncher.dsurround.effects.particles.DebrisLook.class);
		register(SteamClouds.class);
		register(FoamPatches.class);
		register(MistPuffs.class);
		register(WaterRings.class);
		register(Weather.class);
		register(WorldEventDetector.class);
		register(ParticleCollections.class);
		register(PointLights.class);
		register(EntitySwingEffect.class);
	}

	@Override
	public boolean isRunningAsServer() {
		return false;
	}

	@Override
	public Side effectiveSide() {
		return FMLCommonHandler.instance().getEffectiveSide();
	}

	@Override
	public void preInit(@Nonnull final FMLPreInitializationEvent event) {
		// No mod brought Mixin (or the coremod didn't run): stop at Forge's error screen, naming the mods that do
		if (!MixinSetup.isConfigAdded())
			throw new MissingMixinException();
		super.preInit(event);
		CapabilitySpeechData.register();
		CapabilitySeasonInfo.register();
		CapabilityEntityFXData.register();
	}

	@Override
	public void init(@Nonnull final FMLInitializationEvent event) {
		super.init(event);

		KeyHandler.init();
		ParticleDripOverride.register();

		ClientCommandHandler.instance.registerCommand(new CommandCalc());
		ClientCommandHandler.instance.registerCommand(new CommandDSProfile());
		ClientCommandHandler.instance.registerCommand(new CommandDSPerf());
		ClientCommandHandler.instance.registerCommand(new CommandDSWeather());
		ClientCommandHandler.instance.registerCommand(new CommandDSConfig());
		ClientCommandHandler.instance.registerCommand(new CommandDSActor());
		ClientCommandHandler.instance.registerCommand(new CommandDSDump());
		ClientCommandHandler.instance.registerCommand(new CommandDSConflicts());
		ClientCommandHandler.instance.registerCommand(new CommandDSMusic());
		ClientCommandHandler.instance.registerCommand(new CommandDSSeason());
		FrameTimes.register();
		OverlayManager.register();
		ProfileFiles.prune(Profiler.folder(), Profiler.FILE_PREFIX, ProfileFiles.KEPT, ModBase.log());
		// The development bench (scenario runs, /dsbench), in development runs only
		BenchHook.start();

		if (ModOptions.particleTweaks.disableWaterSuspendParticle)
			Minecraft.getMinecraft().effectRenderer.registerParticle(EnumParticleTypes.SUSPENDED.getParticleID(), null);

		if (ModEnvironment.AmbientSounds.isLoaded())
			SoundEngine.configureSound(null);
	}

	// The resource packs the configs were last read with, by name
	private String configPacks;

	private static String resourcePacks() {
		return Minecraft.getMinecraft().getResourcePackRepository().getRepositoryEntries().stream()
				.map(ResourcePackRepository.Entry::getResourcePackName).collect(Collectors.joining("|"));
	}

	@Override
	public void postInit(@Nonnull final FMLPostInitializationEvent event) {
		super.postInit(event);
		// The registries have read the configs, with these packs
		this.configPacks = resourcePacks();

		// Patch up metadata
		final ModMetadata data = ForgeUtils.getModMetadata(ModInfo.MOD_ID);
		if (data != null) {
			data.name = Localization.loadString("dsurround.metadata.Name");
			data.credits = Localization.loadString("dsurround.metadata.Credits");
			data.description = Localization.loadString("dsurround.metadata.Description");
			data.authorList = Arrays
					.asList(StringUtils.split(Localization.loadString("dsurround.metadata.Authors"), ','));
		}

		// Register for resource load events
		final IResourceManager resourceManager = Minecraft.getMinecraft().getResourceManager();
		((IReloadableResourceManager) resourceManager).registerReloadListener(this);

		if (ModEnvironment.Animania.isLoaded())
			AnimaniaBadge.initialize();

		// The mod's music manager in place of the game's music ticker, made by now
		DSurroundMusicTicker.install(Minecraft.getMinecraft());

		sizeChunkCache();
	}

	/**
	 * How far the client chunk cache reaches: past the block and entity effect ranges (block effects read their
	 * neighbors through it, footsteps the blocks under the feet), and 32 at least
	 */
	public static int chunkCacheRange() {
		return Math.max(32, Math.max(ModOptions.blockEffects.blockEffectRange, ModOptions.entityEffects.entityEffectRange)) + 2;
	}

	/**
	 * Sets up the client chunk cache to reach {@link #chunkCacheRange()}: it answers air outside the region it covers.
	 * Called again when that changes.
	 */
	public static void sizeChunkCache() {
		ClientChunkCache.initialize(chunkCacheRange(), !ModOptions.generalOptions.enableClientChunkCaching);
	}

	@Override
	public void clientConnect(@Nonnull final ClientConnectedToServerEvent event) {
		Scheduler.schedule(Side.CLIENT, () -> {
			EffectManager.connect();
			Weather.register(ModBase.isInstalledOnServer());
		});
	}

	@Override
	public void clientDisconnect(@Nonnull final ClientDisconnectionFromServerEvent event) {
		Scheduler.schedule(Side.CLIENT, () -> {
			EffectManager.disconnect();
			ServerStatsPlugin.clear();
			Weather.unregister();
			// A wind held by /dsweather is for the world it was set in
			WindService.wind().clearSet();
			WindowFrost.disconnect();
			// So is a season held by /dsseason
			CommandDSSeason.releaseHold();
			BiomeSurvey.forgetWorld();
			// Biomes a mod made for the world just left (OTG's)
			BiomeUtil.forgetLateBiomes();
			SeasonalTints.forgetBiomes();
		});
	}

	@Override
	public void onResourceManagerReload(@Nonnull final IResourceManager resourceManager,
			@Nonnull final Predicate<IResourceType> resourcePredicate) {
		if (resourcePredicate.test(VanillaResourceType.SOUNDS)) {
			// A resource pack's config files and sounds.json (titles, credits) are part of what the configs read:
			// enabling or disabling one reads them again, as a change to the mod's own config does
			final String packs = resourcePacks();
			if (this.configPacks != null && !packs.equals(this.configPacks)) {
				ModBase.log().info("Resource packs changed: reading the configs again");
				RegistryManager.doReload();
			}
			this.configPacks = packs;
		}
		if (resourcePredicate.test(VanillaResourceType.TEXTURES))
			ParticleWeather.reload();
	}

	@Override
	public IThreadListener getThreadListener(@Nonnull final MessageContext context) {
		if (context.side.isClient()) {
			return Minecraft.getMinecraft();
		} else {
			return context.getServerHandler().player.getServer();
		}
	}

}
