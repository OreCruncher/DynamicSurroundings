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

import java.io.File;
import java.util.Map;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.orecruncher.dsurround.config.LegacySoundLevels;
import org.orecruncher.dsurround.launch.ModLoaded;
import org.orecruncher.dsurround.network.Network;
import org.orecruncher.dsurround.proxy.IProxy;
import org.orecruncher.lib.VersionChecker;
import org.orecruncher.lib.VersionHelper;
import org.orecruncher.lib.logging.ModLog;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.Mod.Instance;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent;
import net.minecraftforge.fml.common.network.NetworkCheckHandler;
import net.minecraftforge.fml.relauncher.Side;

//@formatter:off
@Mod(
	modid = ModInfo.MOD_ID,
	useMetadata = true,
	dependencies = ModInfo.DEPENDENCIES,
	version = ModInfo.VERSION,
	acceptedMinecraftVersions = ModInfo.MINECRAFT_VERSIONS,
	acceptableRemoteVersions = ModInfo.REMOTE_VERSIONS,
	guiFactory = ModInfo.GUI_FACTORY
)
//@formatter:on
public class ModBase {

	public static final String SERVER_VERSION = "3.5.0.0";

	@Instance(ModInfo.MOD_ID)
	protected static ModBase instance;

	@Nonnull
	public static ModBase instance() {
		return instance;
	}

	@SidedProxy(clientSide = "org.orecruncher.dsurround.proxy.ProxyClient", serverSide = "org.orecruncher.dsurround.proxy.Proxy")
	protected static IProxy proxy;
	protected static ModLog logger = ModLog.NULL_LOGGER;
	protected static Configuration config;
	protected static File dataDirectory;
	// Set on the network thread during the handshake, read on the client thread
	protected static volatile boolean installedOnServer;
	protected static boolean devMode;
	protected static boolean isInitialized = false;

	@Nonnull
	public static IProxy proxy() {
		return proxy;
	}

	@Nonnull
	public static Configuration config() {
		return config;
	}

	@Nonnull
	public static ModLog log() {
		return logger;
	}

	@Nonnull
	public static File dataDirectory() {
		return dataDirectory;
	}

	public static boolean isInstalledOnServer() {
		return installedOnServer;
	}

	public static boolean isDeveloperMode() {
		return devMode;
	}
	
	public static boolean isInitialized() {
		return isInitialized;
	}

	public ModBase() {
		ModLoaded.set();
		logger = ModLog.setLogger(ModInfo.MOD_ID, LogManager.getLogger(ModInfo.MOD_ID));

		final String cmdText = System.getProperty("dsurround.devMode");
		if (!StringUtils.isEmpty(cmdText) && "true".equals(cmdText)) {
			devMode = true;
			logger.info("RUNNING IN DEVELOPMENT MODE");
		}
	}

	@EventHandler
	public void preInit(@Nonnull final FMLPreInitializationEvent event) {

		MinecraftForge.EVENT_BUS.register(this);

		// Load up our configuration
		dataDirectory = new File(event.getModConfigurationDirectory(), ModInfo.MOD_ID);
		dataDirectory.mkdirs();
		config = new Configuration(new File(dataDirectory, ModInfo.MOD_ID + ".cfg"), ModInfo.VERSION);

		config.load();
		// Before 4.1.0 the Footsteps and Biomes volumes were the game's sliders, in its options.txt
		final boolean volumesSaved = config.hasCategory(ModOptions.CATEGORY_SOUND_VOLUMES);
		ModOptions.load(config);
		if (!volumesSaved && LegacySoundLevels.migrate(config,
				new File(event.getModConfigurationDirectory().getParentFile(), "options.txt")))
			ModOptions.load(config);
		config.save();

		logger.setDebug(ModOptions.diagnostics.enableDebugLogging);
		logger.setTraceMask(ModOptions.diagnostics.traceMask);

		proxy.preInit(event);
	}

	@EventHandler
	public void init(@Nonnull final FMLInitializationEvent event) {
		proxy.init(event);
	}

	@EventHandler
	public void postInit(@Nonnull final FMLPostInitializationEvent event) {
		proxy.postInit(event);
		config.save();
	}

	@EventHandler
	public void loadCompleted(@Nonnull final FMLLoadCompleteEvent event) {
		proxy.loadCompleted(event);
		isInitialized = true;
	}

	////////////////////////
	//
	// Client state events
	//
	////////////////////////

	@NetworkCheckHandler
	public boolean checkModLists(@Nonnull final Map<String, String> modList, @Nonnull final Side side) {
		final String modVersion = modList.get(ModInfo.MOD_ID);

		// The multiplayer screen's pings ask too, for each server listed, from Netty threads of their own: one answered
		// after the joined server's handshake set what that server has. Only the handshake's answer is kept
		if (side == Side.SERVER && !fromServerList()) {
			installedOnServer = !StringUtils.isEmpty(modVersion);
			Network.dropServerPackets(false);
			if (installedOnServer) {
				log().info("%s version %s is installed on the server", ModInfo.MOD_NAME, modVersion);
				if (VersionHelper.compareVersions(modVersion, SERVER_VERSION) < 0) {
					// Its messages are numbered differently: taken as a server without the mod, its packets dropped
					installedOnServer = false;
					Network.dropServerPackets(true);
					log().warn("The server's %s is older than %s, whose messages this version can't read; it is "
							+ "played as a server without the mod", ModInfo.MOD_NAME, SERVER_VERSION);
				}
			}
		}

		// Fall through. The mod is not installed on the server
		// meaning it is a vanilla box or a forge server without
		// the mod.
		return true;
	}

	/**
	 * Whether the mod list check comes from a server list ping (FMLClientHandler.bindServerListData), not a connection's
	 * handshake (FMLHandshakeClientState). Forge passes nothing that tells them apart; this runs once a ping or a
	 * connection.
	 */
	private static boolean fromServerList() {
		for (final StackTraceElement frame : Thread.currentThread().getStackTrace())
			if ("bindServerListData".equals(frame.getMethodName())
					&& "net.minecraftforge.fml.client.FMLClientHandler".equals(frame.getClassName()))
				return true;
		return false;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void clientConnect(@Nonnull final ClientConnectedToServerEvent event) {
		// A vanilla server sends no mod list, so no handshake check ran for it. A
		// modded server's handshake runs the check before this event.
		if ("VANILLA".equals(event.getConnectionType()))
			installedOnServer = false;
		proxy.clientConnect(event);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void clientDisconnect(@Nonnull final ClientDisconnectionFromServerEvent event) {
		proxy.clientDisconnect(event);
		installedOnServer = false;
		Network.dropServerPackets(false);
	}

	@SubscribeEvent
	public void playerLogin(final PlayerLoggedInEvent event) {
		// OreLib tells only whoever can act on it: the host in single player or LAN, operators on a server
		if (ModOptions.generalOptions.enableModUpdateChatMessage)
			VersionChecker.doCheck(event, ModInfo.MOD_ID);
	}

	////////////////////////
	//
	// Server state events
	//
	////////////////////////
	@EventHandler
	public void serverAboutToStart(@Nonnull final FMLServerAboutToStartEvent event) {
		proxy.serverAboutToStart(event);
	}

	@EventHandler
	public void serverStarting(@Nonnull final FMLServerStartingEvent event) {
		proxy.serverStarting(event);
		// Gradle's serverSmokeTest only (development; nothing in a published jar)
		org.orecruncher.dsurround.profiling.ServerSmokeHook.start(event.getServer());
	}

	@EventHandler
	public void serverStopping(@Nonnull final FMLServerStoppingEvent event) {
		proxy.serverStopping(event);
	}

	@EventHandler
	public void serverStopped(@Nonnull final FMLServerStoppedEvent event) {
		proxy.serverStopped(event);
	}

}
