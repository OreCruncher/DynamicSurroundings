// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.bench;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.Lifetimes;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.management.HotSpotDiagnosticMXBean;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * The bench's leak check (a scenario's {@code "leakCheck"}, Gradle's clientLeakCheck): every world loaded in the
 * session, the client's and the built-in server's, is followed by a weak reference. After the dimension changes, every
 * client world but the player's should be gone once the garbage is collected; after leaving to the title screen, every
 * world. One left is held by something (the mod's, or another's): the check fails, naming it, and a heap dump shows
 * what holds it. The counts {@link Lifetimes#watch} names are noted at each point too, to see what grows.
 */
final class LeakCheck {

	private static final class Seen {
		final WeakReference<World> world;
		final String name;
		final boolean client;

		Seen(@Nonnull final World world, @Nonnull final String name) {
			this.world = new WeakReference<>(world);
			this.name = name;
			this.client = world.isRemote;
		}
	}

	private final List<Seen> seen = new ArrayList<>();
	private final JsonObject result = new JsonObject();
	private final JsonObject sizes = new JsonObject();
	private boolean failed;

	LeakCheck() {
		this.result.add("sizes", this.sizes);
		MinecraftForge.EVENT_BUS.register(this);
	}

	@SubscribeEvent
	public void worldLoaded(@Nonnull final WorldEvent.Load event) {
		final World world = event.getWorld();
		synchronized (this.seen) {
			final String name = String.format("%s %s #%d", world.isRemote ? "client" : "server",
					world.provider.getDimensionType().getName(), this.seen.size() + 1);
			this.seen.add(new Seen(world, name));
		}
	}

	/**
	 * Collects the garbage: once a step's second for a few seconds, so what is let go late is gone too
	 */
	static void collect() {
		System.gc();
		System.runFinalization();
		System.gc();
	}

	/**
	 * Notes the watched counts as they are now
	 */
	void noteSizes(@Nonnull final String when) {
		for (final Map.Entry<String, Integer> e : Lifetimes.sizes().entrySet()) {
			JsonObject row = this.sizes.getAsJsonObject(e.getKey());
			if (row == null)
				this.sizes.add(e.getKey(), row = new JsonObject());
			row.addProperty(when, e.getValue());
		}
	}

	/**
	 * The client worlds left but the player's, after the dimension changes
	 */
	void checkAfterDimensionChanges() {
		final World current = Minecraft.getMinecraft().world;
		this.check("leftAfterDimensionChanges", s -> s.client && s.world.get() != current);
	}

	/**
	 * Every world left, after leaving to the title screen
	 */
	void checkAfterLeaving() {
		this.check("leftAfterLeaving", s -> true);
	}

	private void check(@Nonnull final String key, @Nonnull final java.util.function.Predicate<Seen> counted) {
		final JsonArray left = new JsonArray();
		synchronized (this.seen) {
			for (final Seen s : this.seen)
				if (s.world.get() != null && counted.test(s))
					left.add(s.name);
			this.result.addProperty("worldsSeen", this.seen.size());
		}
		this.result.add(key, left);
		if (left.size() > 0) {
			this.failed = true;
			ModBase.log().warn("[Leak check] %s: %s", key, left);
		} else {
			ModBase.log().info("[Leak check] %s: none", key);
		}
	}

	/**
	 * The result for the manifest, a heap dump written first if a world was left and the scenario wants one
	 */
	@Nonnull
	JsonObject finish(@Nonnull final Path results, final boolean heapDump) {
		MinecraftForge.EVENT_BUS.unregister(this);
		this.result.addProperty("passed", !this.failed);
		if (this.failed && heapDump) {
			final Path dump = results.resolve("leak-check.hprof");
			try {
				Files.deleteIfExists(dump);
				ManagementFactory.newPlatformMXBeanProxy(ManagementFactory.getPlatformMBeanServer(),
						"com.sun.management:type=HotSpotDiagnostic", HotSpotDiagnosticMXBean.class)
						.dumpHeap(dump.toAbsolutePath().toString(), true);
				this.result.addProperty("heapDump", dump.toAbsolutePath().toString());
			} catch (final Exception e) {
				ModBase.log().warn("[Leak check] unable to write a heap dump: %s", e);
			}
		}
		return this.result;
	}

	@Nullable
	static Integer dimensionOf(@Nullable final World world) {
		return world == null ? null : world.provider.getDimension();
	}
}
