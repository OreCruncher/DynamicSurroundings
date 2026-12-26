// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.bench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * The dedicated server smoke test (Gradle's serverSmokeTest, before publishing): the server started with the mod, its
 * worlds loaded, runs {@link #TICKS} ticks (the weather generators, environment and atmosphere services tick), then
 * writes "passed" to the result file and stops. A server that crashes, or never gets here, writes nothing, which the
 * task fails on. A client-only class reached from code a server loads crashed every server at startup from
 * 2026-12-08 to 2026-12-21, unseen by the dev client and the tests. Development only, as the rest of this package:
 * started by reflection from {@code profiling.ServerSmokeHook}.
 */
public final class ServerSmokeTest {

	// Five seconds of the server running
	static final int TICKS = 100;

	private final MinecraftServer server;
	private final Path result;
	private int ticks;

	private ServerSmokeTest(@Nonnull final MinecraftServer server, @Nonnull final Path result) {
		this.server = server;
		this.result = result;
	}

	/**
	 * Called by reflection from ServerSmokeHook as the server starts
	 */
	public static void start(@Nonnull final MinecraftServer server, @Nonnull final String resultFile) {
		ModBase.log().info("[Smoke test] Running the server %d ticks, then stopping", TICKS);
		MinecraftForge.EVENT_BUS.register(new ServerSmokeTest(server, Paths.get(resultFile)));
	}

	@SubscribeEvent
	public void onTick(@Nonnull final TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END || ++this.ticks < TICKS)
			return;
		MinecraftForge.EVENT_BUS.unregister(this);
		final StringBuilder worlds = new StringBuilder();
		for (final WorldServer world : this.server.worlds)
			worlds.append(worlds.length() == 0 ? "" : ", ").append(world.provider.getDimensionType().getName());
		final String line = String.format("passed: %d ticks, worlds %s", this.ticks, worlds);
		try {
			Files.write(this.result, line.getBytes(StandardCharsets.UTF_8));
		} catch (final IOException e) {
			ModBase.log().error("[Smoke test] Unable to write " + this.result, e);
		}
		ModBase.log().info("[Smoke test] %s; stopping the server", line);
		this.server.initiateShutdown();
	}
}
