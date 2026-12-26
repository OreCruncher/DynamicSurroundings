// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.profiling;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.server.MinecraftServer;

/**
 * Starts the dedicated server smoke test (the development bench's {@code ServerSmokeTest}) when Gradle's
 * serverSmokeTest asks for it, as {@link BenchHook} starts the bench: that package is left out of the published jar,
 * so it is only named here; in a published jar, or outside development, this does nothing.
 */
public final class ServerSmokeHook {

	/**
	 * Where the test writes its result, set by serverSmokeTest
	 */
	public static final String RESULT_PROPERTY = "dsurround.serverSmokeTest";

	private static final String TEST = "org.orecruncher.dsurround.bench.ServerSmokeTest";

	private ServerSmokeHook() {
	}

	public static void start(@Nonnull final MinecraftServer server) {
		final String result = System.getProperty(RESULT_PROPERTY);
		if (result == null || !server.isDedicatedServer()
				|| !Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment")))
			return;
		try {
			Class.forName(TEST).getMethod("start", MinecraftServer.class, String.class).invoke(null, server, result);
		} catch (final ClassNotFoundException e) {
			ModBase.log().warn("[Smoke test] Not in this build (the bench package is left out of a jar built without a run task)");
		} catch (final ReflectiveOperationException e) {
			ModBase.log().error("[Smoke test] Unable to start", e);
		}
	}
}
