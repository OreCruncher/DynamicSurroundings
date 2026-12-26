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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/bench/ScenarioRunner.java @ 899d84301d

// 26.x not taken: 68bfe18310 26.x's command sources; commands run as the player through 1.12.2's own sender here
// 26.x not taken: 9eb88952bc 1.12.2 has no inactivity frame limit
// 26.x not taken: 792bfb9642 1.12.2's /gamerule and /time set don't fail when nothing changes

package org.orecruncher.dsurround.bench;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.commands.CommandDSSeason;
import org.orecruncher.dsurround.commands.CommandDSWeather;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.dsurround.profiling.ProfileScene;
import org.orecruncher.dsurround.profiling.Profiler;
import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;

import com.google.common.collect.ImmutableSet;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Runs a {@link Scenario} in a development client, then closes the game: opens (or makes) its world, and for each run
 * applies its settings, goes to its scene (found by biome, or remembered in the world), runs the scene's commands,
 * waits for the terrain to be drawn and a warm-up, takes a screenshot and records a profile (/dsprofile). Everything
 * goes in {@code bench-results/<scenario>-<time>/} in the game's folder, with a {@code manifest.json} saying what each
 * run was, and {@code bench-results/latest.txt} names that folder. Stops at the first failure, writing the manifest
 * with it, and closes the game whatever happens. The 26.x line's runner, ported; its {@code scripts/bench-summary.py}
 * reads the results.
 * <p>
 * Driven by the client tick, one step at a time; nothing here blocks the game. Commands are run as the player would
 * type them: the built-in server's (time, weather, gamerule) on the server with full permission, so the world needn't
 * allow cheats; the mod's client commands (/dsprofile) on the client.
 */
public final class ScenarioRunner {

	// The session's master and music volumes where the scenario gives none: low, for whoever wears the headset. The
	// volume changes nothing measured as long as it isn't 0 (a sound that works out to 0 isn't played, nor processed)
	private static final float QUIET_MASTER = 0.10F;
	private static final float QUIET_MUSIC = 0.01F;
	// Mods that build and draw the terrain in the game's place, by mod id (each one's mcmod.info), named in the
	// manifest (renderingMods). 26.x's are Sodium, Iris and Oculus; OptiFine has no mod id here, so is asked of Forge
	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> RENDERING_MODS = Arrays.asList("nothirium", "celeritas");
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	// How long each wait may take before the run is given up
	private static final int OPEN_SECONDS = 600;
	private static final int FIND_SECONDS = 300;
	private static final int ARRIVE_SECONDS = 60;
	// How far above or below the scene's place the player may be and have arrived, in blocks
	private static final double ARRIVE_DRIFT = 6D;
	// At least this long after arriving before the terrain is taken as drawn: it starts out with nothing to draw
	private static final int SETTLE_SECONDS = 3;
	private static final int TICKS_PER_SECOND = 20;
	// How long a screen other than the title screen stays up before the world is opened over it
	private static final int OTHER_SCREEN_SECONDS = 5;
	// Frames drawn with the HUD hidden before the screenshot is taken
	private static final int SHOT_FRAMES = 3;
	// Writes the screenshots, off the client thread
	private static final ExecutorService SHOTS = Executors.newSingleThreadExecutor(task -> {
		final Thread thread = new Thread(task, "dsurround-bench-screenshots");
		thread.setDaemon(true);
		return thread;
	});
	// How long the end of a run waits for screenshots still being written
	private static final int SHOTS_GRACE_SECONDS = 30;
	// Frames the game has drawn, counted on the render thread (the client thread)
	private static long frames;
	// How long the game may take to exit once a run is over, before it is ended
	private static final int SHUTDOWN_GRACE_SECONDS = 60;
	// How far around the player a scene's commands may build or summon
	private static final int SCENE_REACH = 40;
	// The height the player is flown at: over the mountains and trees
	private static final double FLY_HEIGHT = 230D;
	// What a command says when it fails only because there was nothing to change: a scene's building commands, once
	// the scene is built, and a selector that found nothing (clearing dropped items when none fell)
	static final Set<String> NOTHING_TO_CHANGE = ImmutableSet.of("commands.fill.failed", "commands.setblock.noChange",
			"commands.clone.failed", "commands.generic.selector.notFound");

	private final Scenario scenario;
	private final Path results;
	// The screenshot's pixels as read back, kept for the next one (client thread only)
	@Nullable
	private IntBuffer shotPixels;
	private final Deque<Step> steps = new ArrayDeque<>();
	private final JsonObject manifest = new JsonObject();
	private final JsonArray runResults = new JsonArray();
	// Found on the server's thread, read on the client's
	private final Map<String, SceneLocations.Location> sessionScenes = new ConcurrentHashMap<>();
	// Server commands that failed, from the server's thread
	private final Set<String> commandFailures = ConcurrentHashMap.newKeySet();
	private final JsonArray failedCommands = new JsonArray();

	// The scene's sounds while a run warms up and records
	@Nullable
	private BenchSounds sounds;
	@Nullable
	private Step current;
	private int stepTicks;
	@Nullable
	private GuiScreen waitingScreen;
	private int waitingScreenTicks;
	private boolean finished;
	@Nullable
	private SceneLocations locations;
	// Every setting any run sets, as they were when the session started
	@Nullable
	private Map<String, JsonElement> baseline;
	// The session's render distance, put back at the end
	private int sessionRenderDistance;
	// How fast the player is flown east in this scene
	private double flySpeed;
	// The leak check, if the scenario asks for one: following every world from the start
	@Nullable
	private final LeakCheck leaks;

	private ScenarioRunner(@Nonnull final Scenario scenario, @Nonnull final Path results) {
		this.scenario = scenario;
		this.results = results;
		this.leaks = scenario.leakCheck != null ? new LeakCheck() : null;
	}

	/**
	 * One thing to do, ticked until it is done, within {@code timeout} ticks (0 for one go)
	 */
	private static final class Step {
		final String name;
		final BooleanSupplier tick;
		final int timeout;

		Step(@Nonnull final String name, @Nonnull final BooleanSupplier tick, final int timeout) {
			this.name = name;
			this.tick = tick;
			this.timeout = timeout;
		}
	}

	/**
	 * Starts running the scenario on the client's next tick
	 */
	static void start(@Nonnull final Path file) {
		MinecraftForge.EVENT_BUS.register(new Object() {
			private boolean begun;
			@Nullable
			private ScenarioRunner runner;

			@SubscribeEvent
			public void tick(final TickEvent.ClientTickEvent event) {
				if (event.phase != TickEvent.Phase.END)
					return;
				if (!this.begun) {
					this.begun = true;
					this.runner = create(file);
				}
				if (this.runner != null)
					this.runner.tick();
			}

			@SubscribeEvent
			public void frame(final TickEvent.RenderTickEvent event) {
				if (event.phase == TickEvent.Phase.END)
					frames++;
			}
		});
	}

	@Nullable
	private static ScenarioRunner create(@Nonnull final Path file) {
		final Minecraft mc = Minecraft.getMinecraft();
		final Path resultsRoot = mc.mcDataDir.toPath().resolve("bench-results");
		final Scenario scenario;
		try {
			scenario = Scenario.read(file);
		} catch (final Exception e) {
			ModBase.log().error(String.format("Bench: unable to read the scenario %s", file), e);
			writeFailure(resultsRoot, file, e);
			mc.shutdown();
			return null;
		}
		final Path results = resultsRoot.resolve(scenario.name + "-" + LocalDateTime.now().format(STAMP));
		final ScenarioRunner runner = new ScenarioRunner(scenario, results);
		runner.begin(file);
		return runner;
	}

	private void begin(@Nonnull final Path file) {
		try {
			Files.createDirectories(this.results);
			Files.write(this.results.getParent().resolve("latest.txt"),
					this.results.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8));
		} catch (final IOException e) {
			ModBase.log().error(String.format("Bench: unable to make the results folder %s", this.results), e);
		}
		this.manifest.addProperty("scenario", file.toAbsolutePath().toString());
		this.manifest.addProperty("started", LocalDateTime.now().toString());
		this.manifest.addProperty("world", this.scenario.world);
		this.manifest.add("renderingMods", renderingMods());
		this.manifest.add("runs", this.runResults);
		this.manifest.add("failedCommands", this.failedCommands);
		this.manifest.addProperty("finished", false);
		ModBase.log().info("Bench: running %s, results in %s", file, this.results);

		step("open the world", this::openWorld, 0);
		step("wait for the world", () -> {
			final Minecraft mc = Minecraft.getMinecraft();
			// The player left dead by an earlier session (a scenario playing in survival): respawned, as the
			// world was saved with them dead and opens on the game over screen
			if (mc.currentScreen instanceof GuiGameOver && mc.player != null) {
				ModBase.log().info("Bench: the player was dead; respawning");
				mc.player.respawnPlayer();
				mc.displayGuiScreen(null);
				return false;
			}
			// A screen left up holds the run here: say which, every 10 seconds, so a timed out run says why
			if (mc.currentScreen != null && this.stepTicks % (10 * TICKS_PER_SECOND) == 0)
				ModBase.log().info("Bench: waiting for the world, %s showing", mc.currentScreen.getClass().getName());
			return mc.player != null && mc.world != null && mc.getIntegratedServer() != null
					&& mc.currentScreen == null;
		}, OPEN_SECONDS * TICKS_PER_SECOND);
		step("set up the session", this::setUpSession, 0);
	}

	private void step(@Nonnull final String name, @Nonnull final BooleanSupplier tick, final int timeout) {
		this.steps.add(new Step(name, tick, timeout));
	}

	private void tick() {
		if (this.finished)
			return;
		try {
			final EntityPlayerSP flying = Minecraft.getMinecraft().player;
			if (this.flySpeed > 0D && flying != null) {
				flying.capabilities.isFlying = true;
				// At a height held, or it sinks into the mountains
				flying.motionX = flying.motionY = flying.motionZ = 0;
				flying.setPosition(flying.posX + this.flySpeed, FLY_HEIGHT, flying.posZ);
			}
			if (this.sounds != null)
				this.sounds.tick();
			if (this.current == null) {
				this.current = this.steps.poll();
				this.stepTicks = 0;
				if (this.current == null) {
					finish(null);
					return;
				}
				ModBase.log().info("Bench: %s", this.current.name);
			}
			this.stepTicks++;
			if (this.current.tick.getAsBoolean()) {
				this.current = null;
			} else if (this.current.timeout > 0 && this.stepTicks > this.current.timeout) {
				throw new IllegalStateException("timed out: " + this.current.name);
			}
		} catch (final Exception e) {
			ModBase.log().error(String.format("Bench: failed at %s", this.current == null ? "?" : this.current.name), e);
			finish(e);
		}
	}

	/**
	 * Opens the scenario's world from the title screen, making it first if it isn't there; false until the title screen
	 * shows, or another screen has stayed up {@link #OTHER_SCREEN_SECONDS}
	 */
	private boolean openWorld() {
		final Minecraft mc = Minecraft.getMinecraft();
		// Pausing when the window loses focus would hold a run up
		mc.gameSettings.pauseOnLostFocus = false;
		final GuiScreen screen = mc.currentScreen;
		if (mc.world != null || screen == null)
			return false;
		if (!(screen instanceof GuiMainMenu)) {
			if (screen != this.waitingScreen) {
				this.waitingScreen = screen;
				this.waitingScreenTicks = 0;
			}
			if (++this.waitingScreenTicks < OTHER_SCREEN_SECONDS * TICKS_PER_SECOND)
				return false;
			ModBase.log().info("Bench: opening the world over %s", screen.getClass().getName());
			this.manifest.addProperty("openedOver", screen.getClass().getName());
		}
		mc.gameSettings.saveOptions();
		final String name = this.scenario.world;
		if (mc.getSaveLoader().canLoadWorld(name)) {
			mc.launchIntegratedServer(name, name, null);
		} else {
			ModBase.log().info("Bench: making the world %s", name);
			final long seed = this.scenario.seed != null ? this.scenario.seed : new java.util.Random().nextLong();
			final WorldSettings settings = new WorldSettings(seed, GameType.CREATIVE, true, false, WorldType.DEFAULT)
					.enableCommands();
			mc.launchIntegratedServer(name, name, settings);
		}
		return true;
	}

	private boolean setUpSession() {
		final Minecraft mc = Minecraft.getMinecraft();
		final WorldServer overworld = server().getWorld(0);
		this.manifest.addProperty("seed", overworld.getSeed());
		try {
			this.locations = SceneLocations.load(worldFolder());
		} catch (final IOException e) {
			throw new IllegalStateException("unable to read the world's scenes", e);
		}
		try {
			this.locations.noteModsIfUnknown(overworld.getSeed());
		} catch (final IOException e) {
			ModBase.log().warn("Bench: unable to note the mods with the scenes: %s", e);
		}
		// The mods that differ from those the remembered scenes were found with: worldgen mods move biomes
		final JsonArray modChanges = new JsonArray();
		this.locations.modChanges().forEach(modChanges::add);
		this.manifest.add("modChangesSinceScenes", modChanges);

		if (this.scenario.vsync != null) {
			mc.gameSettings.enableVsync = this.scenario.vsync;
			org.lwjgl.opengl.Display.setVSyncEnabled(this.scenario.vsync);
		}
		if (this.scenario.maxFps != null)
			mc.gameSettings.limitFramerate = this.scenario.maxFps;
		mc.gameSettings.clouds = this.scenario.clouds;
		this.sessionRenderDistance = mc.gameSettings.renderDistanceChunks;
		if (this.scenario.width != null && this.scenario.height != null)
			setWindowSize(this.scenario.width, this.scenario.height);
		mc.gameSettings.setSoundLevel(SoundCategory.MASTER,
				this.scenario.volume != null ? this.scenario.volume : QUIET_MASTER);
		mc.gameSettings.setSoundLevel(SoundCategory.MUSIC,
				this.scenario.musicVolume != null ? this.scenario.musicVolume : QUIET_MUSIC);
		// Its hints would sit in every screenshot
		mc.gameSettings.tutorialStep = TutorialSteps.NONE;
		mc.gameSettings.saveOptions();

		// Creative, whatever an earlier session left (a scenario that plays a scene in survival): a survival player
		// drowns standing in a swamp, and is gone for the rest of the session. A scenario's setup can change it
		command("gamemode creative @p");
		for (final String command : this.scenario.setup)
			command(command);

		// Every run's settings, checked before anything is recorded, and as they all are now, to put back before each
		final Map<String, JsonElement> all = new LinkedHashMap<>();
		for (final Scenario.Run run : this.scenario.runs)
			all.putAll(run.settings);
		final String problems = BenchSettings.check(all);
		if (problems != null)
			throw new IllegalArgumentException("settings that can't be applied: " + problems);
		this.baseline = BenchSettings.current(all.keySet());

		final List<Scenario.Run> order = this.scenario.order();
		// The first run after the game starts reads high on frame CPU (0.3-0.5 ms, 2026-12-06): asked for (bench-chain.py
		// does), the first run is played once through, recording and all, and not kept
		if (Boolean.getBoolean(THROWAWAY_PROPERTY) && !order.isEmpty())
			queueRun(-1, order.get(0), order.size(), true);
		for (int i = 0; i < order.size(); i++)
			queueRun(i, order.get(i), order.size(), false);
		if (this.leaks != null && this.scenario.leakCheck != null)
			queueLeakCheck(this.leaks, this.scenario.leakCheck);
		return true;
	}

	// How long the garbage is collected for before a leak check looks, and the longest the server may take to stop
	private static final int COLLECT_SECONDS = 5;
	private static final int SERVER_STOP_SECONDS = 120;

	/**
	 * The leak check, after the runs: to each of its dimensions and back to the overworld, so many times, staying a
	 * while in each; then every client world but the player's should be collectable. Then out to the title screen,
	 * after which every world should be. See {@link LeakCheck}
	 */
	private void queueLeakCheck(@Nonnull final LeakCheck leaks, @Nonnull final Scenario.LeakCheckSpec spec) {
		final double[] home = new double[3];
		step("leak check: start", () -> {
			this.flySpeed = 0D;
			final EntityPlayerSP player = Minecraft.getMinecraft().player;
			home[0] = player.posX;
			home[1] = player.posY;
			home[2] = player.posZ;
			leaks.noteSizes("start");
			return true;
		}, 0);
		for (int cycle = 1; cycle <= spec.cycles; cycle++) {
			for (final int dimension : spec.dimensions) {
				travel(String.format(Locale.ROOT, "leak check %d: to dimension %d", cycle, dimension), dimension,
						() -> new double[] { 0.5D, 100D, 0.5D }, spec.stay);
				travel(String.format(Locale.ROOT, "leak check %d: back to the overworld", cycle), 0, () -> home,
						spec.stay);
			}
		}
		collectGarbage("leak check: collect the garbage");
		step("leak check: after the dimension changes", () -> {
			leaks.checkAfterDimensionChanges();
			leaks.noteSizes("afterDimensionChanges");
			return true;
		}, 0);
		step("leak check: leave the world", () -> {
			final Minecraft mc = Minecraft.getMinecraft();
			stopSounds();
			// As the pause menu's button does
			mc.world.sendQuittingDisconnectingPacket();
			mc.loadWorld(null);
			mc.displayGuiScreen(new GuiMainMenu());
			return true;
		}, 0);
		step("leak check: wait for the server to stop", () -> {
			final Minecraft mc = Minecraft.getMinecraft();
			if (mc.world != null || mc.getIntegratedServer() != null)
				return false;
			for (final Thread thread : Thread.getAllStackTraces().keySet())
				if ("Server thread".equals(thread.getName()) && thread.isAlive())
					return false;
			return true;
		}, SERVER_STOP_SECONDS * TICKS_PER_SECOND);
		collectGarbage("leak check: collect the garbage again");
		step("leak check: after leaving", () -> {
			leaks.checkAfterLeaving();
			leaks.noteSizes("afterLeaving");
			this.manifest.add("leakCheck", leaks.finish(this.results, spec.heapDump));
			return true;
		}, 0);
	}

	/**
	 * To a dimension with Forge's /forge setdim, at a place, then a stay there once the player is in it
	 */
	private void travel(@Nonnull final String name, final int dimension,
			@Nonnull final java.util.function.Supplier<double[]> where, final int staySeconds) {
		final int[] stayed = new int[1];
		step(name, () -> {
			final double[] at = where.get();
			command(String.format(Locale.ROOT, "forge setdim @p %d %.2f %.2f %.2f", dimension, at[0], at[1], at[2]));
			return true;
		}, 0);
		step(name + ": stay", () -> {
			final Minecraft mc = Minecraft.getMinecraft();
			final Integer in = LeakCheck.dimensionOf(mc.world);
			if (in == null || in != dimension || mc.player == null || mc.player.world != mc.world
					|| mc.currentScreen != null)
				return false;
			return ++stayed[0] >= staySeconds * TICKS_PER_SECOND;
		}, (ARRIVE_SECONDS + staySeconds) * TICKS_PER_SECOND);
	}

	/**
	 * Collects the garbage once a second for {@link #COLLECT_SECONDS}
	 */
	private void collectGarbage(@Nonnull final String name) {
		final int[] ticks = new int[1];
		step(name, () -> {
			if (ticks[0]++ % TICKS_PER_SECOND == 0)
				LeakCheck.collect();
			return ticks[0] >= COLLECT_SECONDS * TICKS_PER_SECOND;
		}, 0);
	}

	/**
	 * Set (to true) for a throwaway run before the first: {@code -PbenchThrowaway}
	 */
	static final String THROWAWAY_PROPERTY = "dsurround.benchThrowaway";

	private void queueRun(final int index, @Nonnull final Scenario.Run run, final int total, final boolean throwaway) {
		final Scenario.Scene scene = this.scenario.scenes.get(run.scene);
		final JsonObject result = new JsonObject();
		final String tag = throwaway ? "00-throwaway-" + run.label
				: String.format(Locale.ROOT, "%02d-%s", index + 1, run.label);
		result.addProperty("index", index + 1);
		result.addProperty("label", run.label);
		result.addProperty("scene", run.scene);
		final JsonObject settings = new JsonObject();
		run.settings.forEach(settings::add);
		result.add("settings", settings);
		final Arrival arrival = new Arrival();

		step(tag + ": settings", () -> {
			BenchSettings.apply(this.baseline);
			BenchSettings.apply(run.settings);
			final int distance = run.renderDistance != null ? run.renderDistance
					: this.scenario.renderDistance != null ? this.scenario.renderDistance : this.sessionRenderDistance;
			setRenderDistance(distance);
			// The last scene's /dsweather holds go with it: a ground fog held at 100% carried into the runs after it
			// (the fog's field then asked no biomes), as a wind or frost held would
			CommandDSWeather.releaseHolds();
			result.addProperty("started", LocalDateTime.now().toString());
			// In the manifest from the start, so a run that fails says how far it got; a throwaway run apart from the
			// runs, which the summaries read
			if (throwaway)
				this.manifest.add("throwaway", result);
			else
				this.runResults.add(result);
			return true;
		}, 0);
		step(tag + ": find the scene", () -> {
			if (arrival.found == null)
				arrival.found = sceneLocation(run.scene, scene);
			if (!arrival.found.isDone())
				return false;
			final Found found = getDone(arrival.found);
			result.addProperty("how", found.how);
			arrival.location = found.location;
			result.add("location", locationJson(arrival.location));
			return true;
		}, FIND_SECONDS * TICKS_PER_SECOND);
		step(tag + ": go there", () -> {
			// The last scene is over: flying on would keep the player from arriving at this one
			this.flySpeed = 0D;
			final SceneLocations.Location l = arrival.location;
			final float yaw = scene.yaw != null ? scene.yaw : l.yaw;
			final float pitch = scene.pitch != null ? scene.pitch : l.pitch;
			serverCommand(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f", l.x, l.y, l.z, yaw, pitch),
					false);
			return true;
		}, 0);
		step(tag + ": arrive", () -> {
			final EntityPlayerSP player = Minecraft.getMinecraft().player;
			final SceneLocations.Location l = arrival.location;
			// Across, within two blocks; up and down, within a few, as a player put over open water sinks into it
			if (player == null || sq(player.posX - l.x) + sq(player.posZ - l.z) > 4
					|| Math.abs(player.posY - l.y) > ARRIVE_DRIFT)
				return false;
			// The scene's commands need the ground around loaded on the server: a fill or summon where it isn't fails
			if (arrival.loaded == null || arrival.loaded.isDone() && !getDone(arrival.loaded))
				arrival.loaded = server().callFromMainThread(ScenarioRunner::sceneLoaded);
			if (!arrival.loaded.isDone() || !getDone(arrival.loaded))
				return false;
			// The last scene's season hold goes here, in the same tick as this scene's commands, which may hold one
			// again: let go a tick before, the year's own season showed, and two changes of look each had the whole
			// view built again (minutes at render distance 32, where the builders get a section a frame)
			CommandDSSeason.releaseHold();
			for (final String command : scene.commands)
				command(command);
			return true;
		}, ARRIVE_SECONDS * TICKS_PER_SECOND);
		step(tag + ": wait for the terrain", () -> {
			if (this.stepTicks < SETTLE_SECONDS * TICKS_PER_SECOND)
				return false;
			if (Minecraft.getMinecraft().renderGlobal.hasNoChunkUpdates())
				return true;
			if (this.stepTicks >= this.scenario.terrainWait * TICKS_PER_SECOND) {
				// Recorded anyway, and said so: some scenes keep sections changing (flowing water)
				result.addProperty("terrainNotSettled", true);
				return true;
			}
			return false;
		}, 0);
		step(tag + ": warm up", () -> {
			if (this.stepTicks == 1) {
				for (final String command : scene.settledCommands)
					command(command);
				this.flySpeed = scene.flySpeed;
				// The sounds from here, where the player is once the commands have moved them; and whether they can be
				// heard and processed: a sound whose volume works out to 0 isn't played
				if (!scene.sounds.isEmpty()) {
					final Minecraft mc = Minecraft.getMinecraft();
					this.sounds = new BenchSounds(scene.sounds, mc.player.getPositionEyes(1F));
					result.addProperty("enhancedSounds", EnhancedSoundProcessor.isAvailable());
					if (mc.gameSettings.getSoundLevel(SoundCategory.MASTER) * mc.gameSettings.getSoundLevel(SoundCategory.BLOCKS) <= 0)
						result.addProperty("soundsMuted", true);
				}
				// Which run this is, for anyone watching
				final String what = run.caption.equals(run.label) ? run.label : run.label + " (" + run.caption + ")";
				final ITextComponent said = new TextComponentString(throwaway
						? "Bench: warming up with " + what + " (not kept)"
						: String.format(Locale.ROOT, "Bench %d/%d: %s", index + 1, total, what));
				// Under the recording's line on screen, through the warm-up and the recording
				Profiler.setCaption(throwaway ? run.caption + " (warming up, not kept)" : run.caption);
				Minecraft.getMinecraft().player.sendMessage(said);
				Minecraft.getMinecraft().ingameGUI.setOverlayMessage(said, false);
			}
			final int warmup = scene.warmup != null ? scene.warmup : this.scenario.warmup;
			return this.stepTicks >= warmup * TICKS_PER_SECOND;
		}, 0);
		step(tag + ": record", () -> {
			final Minecraft mc = Minecraft.getMinecraft();
			if (this.stepTicks == 1) {
				final List<ITextComponent> said = Profiler.start(profileScene(scene.profile), this.scenario.record,
						zip -> {
							arrival.recorded = true;
							if (throwaway)
								discardRecording(zip, result);
							else
								keepRecording(zip, tag, result);
						});
				if (!Profiler.isBusy()) {
					final StringBuilder text = new StringBuilder();
					for (final ITextComponent line : said)
						text.append(text.length() > 0 ? "; " : "").append(line.getUnformattedText());
					throw new IllegalStateException("the profile didn't start: " + text);
				}
				return false;
			}
			// The scene's timed commands, counted from when the recording started, each listed in the manifest
			if (arrival.recordingTick == 0 && Profiler.isRecording())
				arrival.recordingTick = this.stepTicks;
			while (arrival.recordingTick > 0 && arrival.timedRun < scene.recordCommands.size()) {
				final Scenario.Timed timed = scene.recordCommands.get(arrival.timedRun);
				if (this.stepTicks - arrival.recordingTick < Math.round(timed.seconds * TICKS_PER_SECOND))
					break;
				for (final String command : timed.commands)
					command(command);
				final JsonObject ran = new JsonObject();
				ran.addProperty("at", timed.seconds);
				ran.addProperty("tick", this.stepTicks - arrival.recordingTick);
				if (!result.has("recordCommands"))
					result.add("recordCommands", new JsonArray());
				result.getAsJsonArray("recordCommands").add(ran);
				arrival.timedRun++;
			}
			// The screenshot as recording starts, without the HUD: hidden for a couple of ticks, so a frame is drawn
			// without it, then taken and the HUD shown again. The scene's shot commands run as the HUD is hidden, and
			// the shot waits their delay
			if (this.scenario.screenshot && !throwaway && !arrival.shot && Profiler.isRecording()) {
				if (arrival.shotTick == 0) {
					arrival.shotTick = this.stepTicks;
					arrival.shotFrame = frames;
					mc.gameSettings.hideGUI = true;
					for (final String command : scene.shotCommands)
						command(command);
				} else if (this.stepTicks >= arrival.shotTick + Math.max(2, scene.shotDelay)
						// And frames drawn since: a game behind runs up to ten ticks before drawing again (as the
						// recording starts, it stalls), and the shot had the frame from before the HUD was hidden
						&& frames - arrival.shotFrame >= SHOT_FRAMES) {
					screenshot(tag, result);
					mc.gameSettings.hideGUI = false;
					arrival.shot = true;
				}
			}
			if (!arrival.recorded)
				return false;
			if (this.sounds != null) {
				result.addProperty("soundsPlayed", this.sounds.played());
				stopSounds();
			}
			result.addProperty("finished", LocalDateTime.now().toString());
			writeManifest();
			return true;
		}, (this.scenario.record + 120) * TICKS_PER_SECOND);
	}

	// How a run's arrival is going
	private static final class Arrival {
		@Nullable
		ListenableFuture<Found> found;
		@Nullable
		SceneLocations.Location location;
		@Nullable
		ListenableFuture<Boolean> loaded;
		int shotTick;
		// Frames drawn when the HUD was hidden for the shot
		long shotFrame;
		boolean shot;
		volatile boolean recorded;
		// The tick recording started on, and how many of the scene's timed commands have run
		int recordingTick;
		int timedRun;
	}

	/**
	 * Sets the render distance as the video settings screen does (the chunks in view loaded again)
	 */
	private static void setRenderDistance(final int distance) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (distance > 0 && mc.gameSettings.renderDistanceChunks != distance)
			mc.gameSettings.setOptionFloatValue(net.minecraft.client.settings.GameSettings.Options.RENDER_DISTANCE, distance);
	}

	private static double sq(final double v) {
		return v * v;
	}

	private static <T> T getDone(@Nonnull final ListenableFuture<T> future) {
		try {
			return future.get();
		} catch (final Exception e) {
			final Throwable cause = e.getCause() != null ? e.getCause() : e;
			throw new IllegalStateException(cause.getMessage(), cause);
		}
	}

	// Where a scene is and how that was known, from the server's thread: the run's result is written on the client's
	// alone, which writes the manifest out
	private static final class Found {
		final SceneLocations.Location location;
		final String how;

		Found(@Nonnull final SceneLocations.Location location, @Nonnull final String how) {
			this.location = location;
			this.how = how;
		}
	}

	/**
	 * Where a scene is: remembered this session, or in the world (checked that it is still in its biome, unless
	 * marked), or found by its biome and remembered; on the server's thread
	 */
	@Nonnull
	private ListenableFuture<Found> sceneLocation(@Nonnull final String name, @Nonnull final Scenario.Scene scene) {
		final MinecraftServer server = server();
		final SceneLocations.Location known = this.sessionScenes.get(name);
		final SceneLocations.Location remembered = this.locations.get(name);
		return server.callFromMainThread(() -> {
			final WorldServer world = server.getWorld(0);
			SceneLocations.Location location = known;
			final String how;
			if (location != null)
				how = "this session";
			else {
				if (remembered != null && (remembered.marked || SceneFinder.stillThere(world, remembered))) {
					how = remembered.marked ? "marked" : "remembered";
					location = remembered;
				} else {
					if (scene.biome == null)
						throw new IllegalStateException(
								"scene '" + name + "' has no biome to find it by: mark it with /dsbench mark " + name);
					how = remembered == null ? "found" : "found again (its biome had moved, or it was no place to stand)";
					location = SceneFinder.find(world, scene.biome, 0, 0);
					try {
						this.locations.put(name, location, world.getSeed());
					} catch (final IOException e) {
						ModBase.log().warn("Bench: unable to remember scene %s: %s", name, e);
					}
				}
				this.sessionScenes.put(name, location);
			}
			// Arriving to one side of the place, if the scene says so: its ground loaded before its commands run
			if (scene.offsetX != 0 || scene.offsetZ != 0)
				location = SceneFinder.offset(world, location, scene.offsetX, scene.offsetZ);
			return new Found(location, how);
		});
	}

	private static void discardRecording(@Nullable final Path zip, @Nonnull final JsonObject result) {
		result.addProperty("discarded", true);
		if (zip == null)
			return;
		try {
			Files.deleteIfExists(zip);
		} catch (final IOException e) {
			result.addProperty("recording", zip.toAbsolutePath().toString());
		}
	}

	private void keepRecording(@Nullable final Path zip, @Nonnull final String tag, @Nonnull final JsonObject result) {
		if (zip == null) {
			result.addProperty("error", "the profile couldn't be made (see the log)");
			return;
		}
		try {
			final Path kept = this.results.resolve(tag + "-" + zip.getFileName());
			Files.move(zip, kept, StandardCopyOption.REPLACE_EXISTING);
			result.addProperty("recording", kept.getFileName().toString());
		} catch (final IOException e) {
			result.addProperty("recording", zip.toAbsolutePath().toString());
		}
	}

	private void screenshot(@Nonnull final String tag, @Nonnull final JsonObject result) {
		final Minecraft mc = Minecraft.getMinecraft();
		final String name = tag + ".png";
		// The game draws its HUD under any screen, hidden or not: one up now is in the shot
		if (mc.currentScreen != null) {
			ModBase.log().info("Bench: %s is showing as the screenshot is taken", mc.currentScreen.getClass().getName());
			result.addProperty("screenOverShot", mc.currentScreen.getClass().getName());
		}
		// Only the pixels are read here, as vanilla's ScreenShotHelper.createScreenshot reads them. Turning them into an
		// image and writing the PNG is left to a thread of its own, as 26.x's Screenshot.grab does: done here, it was
		// the recording's longest frame, 140 to 320 ms (sound.json, 2026-12-23)
		final Framebuffer framebuffer = mc.getFramebuffer();
		final boolean fbo = OpenGlHelper.isFramebufferEnabled();
		final int width = fbo ? framebuffer.framebufferTextureWidth : mc.displayWidth;
		final int height = fbo ? framebuffer.framebufferTextureHeight : mc.displayHeight;
		final int size = width * height;
		if (this.shotPixels == null || this.shotPixels.capacity() < size)
			this.shotPixels = BufferUtils.createIntBuffer(size);
		final IntBuffer pixels = this.shotPixels;
		pixels.clear();
		GlStateManager.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
		GlStateManager.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		if (fbo) {
			GlStateManager.bindTexture(framebuffer.framebufferTexture);
			GlStateManager.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
		} else {
			GlStateManager.glReadPixels(0, 0, width, height, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
		}
		final int[] values = new int[size];
		pixels.get(values);
		// Written to <results>/screenshots
		final Path file = this.results.resolve("screenshots").resolve(name);
		SHOTS.execute(() -> {
			try {
				TextureUtil.processPixelValues(values, width, height);
				final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
				image.setRGB(0, 0, width, height, values, 0, width);
				Files.createDirectories(file.getParent());
				ImageIO.write(image, "png", file.toFile());
			} catch (final Exception e) {
				ModBase.log().warn("Bench: unable to write the screenshot %s: %s", file, e);
			}
		});
		result.addProperty("screenshot", "screenshots/" + name);
	}

	/**
	 * The mods loaded that draw in the game's place, id@version (Nothirium and Celeritas build and draw the terrain,
	 * OptiFine draws with its own renderer and shader packs): their frame times don't compare with the game's own.
	 * Empty: the game's own
	 */
	@Nonnull
	private static JsonArray renderingMods() {
		final JsonArray mods = new JsonArray();
		for (final String id : RENDERING_MODS) {
			final ModContainer mod = Loader.instance().getIndexedModList().get(id);
			if (mod != null)
				mods.add(id + "@" + mod.getVersion());
		}
		if (FMLClientHandler.instance().hasOptifine())
			mods.add("optifine");
		return mods;
	}

	// Waits for the screenshots still being written: the game exits with System.exit, which doesn't wait for them
	private static void awaitShots() {
		SHOTS.shutdown();
		try {
			if (!SHOTS.awaitTermination(SHOTS_GRACE_SECONDS, TimeUnit.SECONDS))
				ModBase.log().warn("Bench: screenshots still being written after %d seconds", SHOTS_GRACE_SECONDS);
		} catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	@Nonnull
	private static ProfileScene profileScene(@Nonnull final String name) {
		for (final ProfileScene scene : ProfileScene.values())
			if (scene.commandName().equals(name))
				return scene;
		throw new IllegalArgumentException("no /dsprofile scene " + name);
	}

	/**
	 * Runs a command as the player would type it: the server's on the server, with full permission, as the player and
	 * where they are; anything else (the mod's client commands) on the client
	 */
	private void command(@Nonnull final String command) {
		final String text = command.startsWith("/") ? command.substring(1) : command;
		final String root = text.split(" ", 2)[0];
		if (server().getCommandManager().getCommands().containsKey(root))
			serverCommand(text, true);
		else if (ClientCommandHandler.instance.executeCommand(Minecraft.getMinecraft().player, "/" + text) == 0)
			throw new IllegalArgumentException("no such command: " + text);
	}

	/**
	 * Whether the ground within {@link #SCENE_REACH} of the player is loaded on the server, so a scene's commands can
	 * build and summon there; on the server's thread
	 */
	private static boolean sceneLoaded() {
		final List<EntityPlayerMP> players = server().getPlayerList().getPlayers();
		if (players.isEmpty())
			return false;
		final EntityPlayerMP player = players.get(0);
		final World world = player.world;
		final BlockPos center = player.getPosition();
		for (int dx = -SCENE_REACH; dx <= SCENE_REACH; dx += SCENE_REACH)
			for (int dz = -SCENE_REACH; dz <= SCENE_REACH; dz += SCENE_REACH)
				if (!world.isBlockLoaded(center.add(dx, 0, dz)))
					return false;
		return true;
	}

	/**
	 * Runs a command on the server with full permission, as the player and where they are if {@code asPlayer}. One
	 * that fails is logged and listed in the manifest, unless all it said was that it had nothing to change (a fill
	 * that builds a scene, on the scene's next run)
	 */
	private void serverCommand(@Nonnull final String command, final boolean asPlayer) {
		final MinecraftServer server = server();
		server.addScheduledTask(() -> {
			final List<EntityPlayerMP> players = server.getPlayerList().getPlayers();
			if (asPlayer && !players.isEmpty() && isPlayerOnly(command)) {
				// As the player itself, as typing it would: /ds insists on a player. The bench world is made with cheats
				// on, so the player may use them; what a command says goes to its chat
				final int succeeded = server.getCommandManager().executeCommand(players.get(0), command);
				if (succeeded == 0 && this.commandFailures.add(command))
					ModBase.log().warn("Bench: command failed: %s", command);
				return;
			}
			// Others as the player (where they stand, @s), through a sender that keeps what they say: a fill that only
			// had nothing to change (a scene already built) isn't a failure, which the player's chat couldn't tell
			final BenchCommandSender sender = new BenchCommandSender(server,
					asPlayer && !players.isEmpty() ? players.get(0) : null);
			final int succeeded = server.getCommandManager().executeCommand(sender, command);
			if (succeeded == 0 && !sender.nothingToChange() && this.commandFailures.add(command))
				ModBase.log().warn("Bench: command failed: %s (%s)", command, sender.said());
		});
	}

	/**
	 * Whether a command needs the player itself as its sender: /ds (getCommandSenderAsPlayer)
	 */
	static boolean isPlayerOnly(@Nonnull final String command) {
		final String name = command.trim().split("\\s+", 2)[0];
		return "ds".equalsIgnoreCase(name);
	}

	/**
	 * Runs commands with full permission, as an entity and where it is (or the server), keeping what they say: they
	 * would otherwise fill the chat, and a failure's message says whether there was only nothing to change
	 */
	private static final class BenchCommandSender implements ICommandSender {
		private final MinecraftServer server;
		@Nullable
		private final Entity entity;
		private final List<ITextComponent> said = new ArrayList<>();

		BenchCommandSender(@Nonnull final MinecraftServer server, @Nullable final Entity entity) {
			this.server = server;
			this.entity = entity;
		}

		@Override
		@Nonnull
		public String getName() {
			return this.entity != null ? this.entity.getName() : "Bench";
		}

		@Override
		public void sendMessage(@Nonnull final ITextComponent component) {
			this.said.add(component);
		}

		@Override
		public boolean canUseCommand(final int permLevel, @Nonnull final String commandName) {
			return true;
		}

		@Override
		@Nonnull
		public BlockPos getPosition() {
			return this.entity != null ? this.entity.getPosition() : BlockPos.ORIGIN;
		}

		@Override
		@Nonnull
		public Vec3d getPositionVector() {
			return this.entity != null ? this.entity.getPositionVector() : Vec3d.ZERO;
		}

		@Override
		@Nonnull
		public World getEntityWorld() {
			return this.entity != null ? this.entity.world : this.server.getWorld(0);
		}

		@Override
		@Nullable
		public Entity getCommandSenderEntity() {
			return this.entity;
		}

		@Override
		public boolean sendCommandFeedback() {
			return false;
		}

		@Override
		@Nullable
		public MinecraftServer getServer() {
			return this.server;
		}

		// Whether every message it got was only that there was nothing to change
		boolean nothingToChange() {
			if (this.said.isEmpty())
				return false;
			for (final ITextComponent message : this.said)
				if (!(message instanceof TextComponentTranslation)
						|| !NOTHING_TO_CHANGE.contains(((TextComponentTranslation) message).getKey()))
					return false;
			return true;
		}

		@Nonnull
		String said() {
			final StringBuilder text = new StringBuilder();
			for (final ITextComponent message : this.said)
				text.append(text.length() > 0 ? "; " : "").append(message.getUnformattedText());
			return text.toString();
		}
	}

	/**
	 * Sets the window's size, out of fullscreen, and the game's framebuffers with it; the manifest says what it is
	 */
	private void setWindowSize(final int width, final int height) {
		final Minecraft mc = Minecraft.getMinecraft();
		try {
			if (mc.isFullScreen())
				mc.toggleFullscreen();
			org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(width, height));
			mc.resize(width, height);
		} catch (final org.lwjgl.LWJGLException e) {
			throw new IllegalStateException("unable to set the window to " + width + "x" + height, e);
		}
		this.manifest.addProperty("window", mc.displayWidth + "x" + mc.displayHeight);
	}

	@Nonnull
	private static MinecraftServer server() {
		final MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
		if (server == null)
			throw new IllegalStateException("no single player world open");
		return server;
	}

	@Nonnull
	private static Path worldFolder() {
		return server().getWorld(0).getSaveHandler().getWorldDirectory().toPath();
	}

	@Nonnull
	private static JsonObject locationJson(@Nonnull final SceneLocations.Location l) {
		final JsonObject json = new JsonObject();
		json.addProperty("biome", l.biome);
		final JsonArray pos = new JsonArray();
		pos.add(l.x);
		pos.add(l.y);
		pos.add(l.z);
		json.add("pos", pos);
		json.addProperty("yaw", l.yaw);
		json.addProperty("pitch", l.pitch);
		json.addProperty("biomeShare", l.biomeShare);
		return json;
	}

	private void stopSounds() {
		if (this.sounds != null) {
			this.sounds.stop();
			this.sounds = null;
		}
	}

	/**
	 * Puts the settings back, writes the manifest and closes the game
	 */
	private void finish(@Nullable final Exception failure) {
		if (this.finished)
			return;
		this.finished = true;
		stopSounds();
		Profiler.setCaption(null);
		this.flySpeed = 0D;
		Minecraft.getMinecraft().gameSettings.hideGUI = false;
		if (this.sessionRenderDistance > 0)
			setRenderDistance(this.sessionRenderDistance);
		if (this.baseline != null) {
			try {
				BenchSettings.apply(this.baseline);
			} catch (final Exception e) {
				ModBase.log().warn("Bench: unable to put the settings back: %s", e);
			}
		}
		if (failure != null)
			this.manifest.addProperty("error", (this.current == null ? "" : this.current.name + ": ") + failure);
		this.manifest.addProperty("finished", failure == null);
		this.manifest.addProperty("ended", LocalDateTime.now().toString());
		writeManifest();
		awaitShots();
		ModBase.log().info("Bench: %s; results in %s", failure == null ? "done" : "failed", this.results);
		Minecraft.getMinecraft().shutdown();
		// The game closes its window, but other mods' threads can hold the JVM open after, and an unattended run would
		// never end: everything is written by now
		final Thread watchdog = new Thread(() -> {
			try {
				Thread.sleep(SHUTDOWN_GRACE_SECONDS * 1000L);
			} catch (final InterruptedException e) {
				return;
			}
			ModBase.log().warn("Bench: the game hasn't exited %d seconds after closing; ending it",
					SHUTDOWN_GRACE_SECONDS);
			// FML's way out (it reroutes Runtime.halt to this anyway)
			net.minecraftforge.fml.common.FMLCommonHandler.instance().exitJava(failure == null ? 0 : 1, true);
		}, "dsurround-bench-exit");
		watchdog.setDaemon(true);
		watchdog.start();
	}

	private void writeManifest() {
		while (this.failedCommands.size() > 0)
			this.failedCommands.remove(0);
		this.commandFailures.stream().sorted().forEach(this.failedCommands::add);
		try {
			Files.write(this.results.resolve("manifest.json"), new GsonBuilder().setPrettyPrinting().create()
					.toJson(this.manifest).getBytes(StandardCharsets.UTF_8));
		} catch (final IOException e) {
			ModBase.log().error("Bench: unable to write the manifest", e);
		}
	}

	/**
	 * A manifest saying the scenario couldn't even be read, so whoever waits for one isn't left waiting
	 */
	private static void writeFailure(@Nonnull final Path resultsRoot, @Nonnull final Path file,
			@Nonnull final Exception e) {
		try {
			final Path folder = resultsRoot.resolve("failed-" + LocalDateTime.now().format(STAMP));
			Files.createDirectories(folder);
			final JsonObject json = new JsonObject();
			json.addProperty("scenario", file.toAbsolutePath().toString());
			json.addProperty("finished", false);
			json.addProperty("error", "unable to read the scenario: " + e);
			Files.write(folder.resolve("manifest.json"),
					new GsonBuilder().setPrettyPrinting().create().toJson(json).getBytes(StandardCharsets.UTF_8));
			Files.write(resultsRoot.resolve("latest.txt"),
					folder.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8));
		} catch (final IOException ignored) {
			// Nothing more can be done; the log has it
		}
	}
}
