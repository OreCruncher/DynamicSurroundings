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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/bench/Scenario.java @ 968443f821

package org.orecruncher.dsurround.bench;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

/**
 * A bench scenario: the world to run in, the scenes, and the runs, each a scene recorded with some settings. Read from
 * a JSON file (comments allowed); see {@code scripts/bench/README.md} for the format. The 26.x line's format, less
 * what 1.12.2 hasn't (boats, Improved Transparency).
 */
final class Scenario {

	/**
	 * Where a run is recorded: the biome to find it in if the world doesn't remember it, where to look, the commands
	 * run once the player is there, as the warm-up starts and before the screenshot (and the ticks the shot waits after
	 * those), the /dsprofile scene, how fast to fly east, how far east and south of its place to arrive, and the sounds
	 * played around the player from the end of the commands to the end of the recording
	 */
	static final class Scene {
		@Nullable
		final String biome;
		@Nullable
		final Float yaw;
		@Nullable
		final Float pitch;
		final List<String> commands;
		final List<String> settledCommands;
		final String profile;
		final List<String> shotCommands;
		final int shotDelay;
		// The scene's own warm-up in seconds, in place of the scenario's (this line's own, not 26.x's)
		@Nullable
		final Integer warmup;
		final double flySpeed;
		final int offsetX;
		final int offsetZ;
		// Commands run part way through the recording, for what a change costs as it happens (a new season's look
		// rebuilding the chunks in view), in the order of their times
		final List<Timed> recordCommands;
		final List<Sounds> sounds;

		Scene(@Nonnull final JsonObject s) {
			this.biome = s.has("biome") ? s.get("biome").getAsString() : null;
			this.yaw = s.has("yaw") ? s.get("yaw").getAsFloat() : null;
			this.pitch = s.has("pitch") ? s.get("pitch").getAsFloat() : null;
			this.commands = strings(s, "commands");
			this.settledCommands = strings(s, "settledCommands");
			this.profile = s.has("profile") ? s.get("profile").getAsString() : "general";
			this.shotCommands = strings(s, "shotCommands");
			this.shotDelay = s.has("shotDelay") ? Math.max(0, s.get("shotDelay").getAsInt()) : 0;
			this.warmup = s.has("warmup") ? Math.max(0, s.get("warmup").getAsInt()) : null;
			this.flySpeed = s.has("flySpeed") ? s.get("flySpeed").getAsDouble() : 0D;
			this.offsetX = s.has("offset") ? s.getAsJsonArray("offset").get(0).getAsInt() : 0;
			this.offsetZ = s.has("offset") ? s.getAsJsonArray("offset").get(1).getAsInt() : 0;
			final List<Timed> timed = new ArrayList<>();
			if (s.has("recordCommands"))
				for (final JsonElement element : s.getAsJsonArray("recordCommands")) {
					final JsonObject t = element.getAsJsonObject();
					timed.add(new Timed(Math.max(0D, t.get("at").getAsDouble()), strings(t, "commands")));
				}
			timed.sort(java.util.Comparator.comparingDouble(t -> t.seconds));
			this.recordCommands = timed;
			this.sounds = sounds(s);
		}
	}

	/**
	 * A sound a scene plays around the player, at random places in a shell around where they stood when it began: the
	 * sound event, one-shots played a second (if more than 0), loops kept playing (if more than 0: a sound made to
	 * loop, a portal's hum), the shell's inside and outside in blocks from the player's eyes, each sound's volume and
	 * pitch, and where the places come from, the same each run
	 */
	static final class Sounds {
		final String id;
		final double perSecond;
		final int count;
		final double minRadius;
		final double radius;
		final float volume;
		final float pitch;
		final long seed;

		Sounds(@Nonnull final String id, final double perSecond, final int count, final double minRadius,
				final double radius, final float volume, final float pitch, final long seed) {
			this.id = id;
			this.perSecond = perSecond;
			this.count = count;
			this.minRadius = minRadius;
			this.radius = radius;
			this.volume = volume;
			this.pitch = pitch;
			this.seed = seed;
		}
	}

	@Nonnull
	private static List<Sounds> sounds(@Nonnull final JsonObject scene) {
		final List<Sounds> list = new ArrayList<>();
		if (!scene.has("sounds"))
			return list;
		for (final JsonElement element : scene.getAsJsonArray("sounds")) {
			final JsonObject o = element.getAsJsonObject();
			if (!o.has("id"))
				throw new IllegalArgumentException("a scene's sound needs an id");
			final Sounds sound = new Sounds(
					o.get("id").getAsString(),
					o.has("perSecond") ? o.get("perSecond").getAsDouble() : 0,
					o.has("count") ? o.get("count").getAsInt() : 0,
					o.has("minRadius") ? o.get("minRadius").getAsDouble() : 0,
					o.has("radius") ? o.get("radius").getAsDouble() : 8,
					o.has("volume") ? o.get("volume").getAsFloat() : 1,
					o.has("pitch") ? o.get("pitch").getAsFloat() : 1,
					o.has("seed") ? o.get("seed").getAsLong() : 1);
			if (sound.perSecond <= 0 && sound.count <= 0)
				throw new IllegalArgumentException("sound " + sound.id + " needs a perSecond or a count");
			if (sound.minRadius < 0 || sound.radius < sound.minRadius)
				throw new IllegalArgumentException("sound " + sound.id + " needs 0 <= minRadius <= radius");
			list.add(sound);
		}
		return list;
	}

	/**
	 * Commands run a time into the recording: seconds from its start, and the commands as the player would type them
	 */
	static final class Timed {
		final double seconds;
		final List<String> commands;

		Timed(final double seconds, @Nonnull final List<String> commands) {
			this.seconds = seconds;
			this.commands = commands;
		}
	}

	/**
	 * One recording: its name in the results, its scene, its settings (the setting sets it uses, in order, then its
	 * own), and what it records in a few words
	 */
	static final class Run {
		final String label;
		final String scene;
		final Map<String, JsonElement> settings;
		final String caption;
		// The render distance for it, in chunks, if given, otherwise the scenario's
		@Nullable
		final Integer renderDistance;
		// Made a single time, before every repeat of the others, whatever its place in the list: a throwaway that
		// prepares the world (terrain generated) or takes the session's first run, which reads high
		final boolean once;

		Run(@Nonnull final String label, @Nonnull final String scene, @Nonnull final Map<String, JsonElement> settings,
				@Nonnull final String caption, @Nullable final Integer renderDistance, final boolean once) {
			this.label = label;
			this.scene = scene;
			this.settings = settings;
			this.caption = caption;
			this.renderDistance = renderDistance;
			this.once = once;
		}
	}

	final String name;
	final String world;
	@Nullable
	final Long seed;
	final List<String> setup;
	final int warmup;
	// The longest wait for the terrain to be drawn before a run goes on anyway (marked terrainNotSettled), in seconds
	final int terrainWait;
	final int record;
	final int repeats;
	@Nullable
	final Boolean vsync;
	@Nullable
	final Integer maxFps;
	// The render distance for the runs, in chunks, if given; the session's own is put back at the end
	@Nullable
	final Integer renderDistance;
	// Vanilla's clouds, as GameSettings.clouds has them (0 off, 1 fast, 2 fancy): fancy unless the scenario says, so a
	// run doesn't take what an earlier session left (the dynamic clouds draw only where vanilla's would)
	final int clouds;
	// The window's size for the session, if both are given: what a GPU draws scales with the pixels, so runs to
	// compare need the same size
	@Nullable
	final Integer width;
	@Nullable
	final Integer height;
	final boolean screenshot;
	@Nullable
	final Float volume;
	@Nullable
	final Float musicVolume;
	final Map<String, Scene> scenes = new LinkedHashMap<>();
	final List<Run> runs = new ArrayList<>();
	// The leak check after the runs, if asked for (LeakCheck)
	@Nullable
	final LeakCheckSpec leakCheck;

	/**
	 * The leak check (scripts/bench/leak-check.json): the dimensions gone to and back from the overworld, how many
	 * times, how long the player stays in each, and whether a heap dump is written when a world is left behind
	 */
	static final class LeakCheckSpec {
		final List<Integer> dimensions = new ArrayList<>();
		final int cycles;
		final int stay;
		final boolean heapDump;

		LeakCheckSpec(@Nonnull final JsonObject json) {
			if (json.has("dimensions"))
				for (final JsonElement e : json.getAsJsonArray("dimensions"))
					this.dimensions.add(e.getAsInt());
			else {
				this.dimensions.add(-1);
				this.dimensions.add(1);
			}
			if (this.dimensions.contains(0))
				throw new IllegalArgumentException("leakCheck.dimensions: the overworld is where each trip starts and ends");
			this.cycles = json.has("cycles") ? Math.max(1, json.get("cycles").getAsInt()) : 2;
			this.stay = json.has("stay") ? Math.max(1, json.get("stay").getAsInt()) : 10;
			this.heapDump = !json.has("heapDump") || json.get("heapDump").getAsBoolean();
		}
	}

	private Scenario(@Nonnull final String name, @Nonnull final JsonObject json) {
		this.name = name;
		final JsonObject sceneJson = json.has("scenes") ? json.getAsJsonObject("scenes") : new JsonObject();
		for (final Map.Entry<String, JsonElement> entry : sceneJson.entrySet())
			this.scenes.put(entry.getKey(), new Scene(entry.getValue().getAsJsonObject()));

		// Named groups of settings, for runs to share ("use"): such as every effect turned off
		final Map<String, JsonObject> sets = new LinkedHashMap<>();
		if (json.has("settingSets"))
			for (final Map.Entry<String, JsonElement> entry : json.getAsJsonObject("settingSets").entrySet())
				sets.put(entry.getKey(), entry.getValue().getAsJsonObject());

		if (json.has("runs")) {
			for (final JsonElement element : json.getAsJsonArray("runs")) {
				final JsonObject r = element.getAsJsonObject();
				final String scene = r.get("scene").getAsString();
				if (!this.scenes.containsKey(scene))
					throw new IllegalArgumentException("run names scene '" + scene + "', which isn't in scenes");
				final Map<String, JsonElement> settings = new LinkedHashMap<>();
				if (r.has("use")) {
					final JsonElement use = r.get("use");
					final List<String> names = new ArrayList<>();
					if (use.isJsonArray())
						use.getAsJsonArray().forEach(n -> names.add(n.getAsString()));
					else
						names.add(use.getAsString());
					for (final String setName : names) {
						final JsonObject set = sets.get(setName);
						if (set == null)
							throw new IllegalArgumentException(
									"run uses setting set '" + setName + "', which isn't in settingSets");
						for (final Map.Entry<String, JsonElement> setting : set.entrySet())
							settings.put(setting.getKey(), setting.getValue());
					}
				}
				if (r.has("settings"))
					for (final Map.Entry<String, JsonElement> setting : r.getAsJsonObject("settings").entrySet())
						settings.put(setting.getKey(), setting.getValue());
				final String label = r.has("label") ? r.get("label").getAsString() : scene + "-" + this.runs.size();
				final JsonObject runVideo = r.has("video") ? r.getAsJsonObject("video") : new JsonObject();
				this.runs.add(new Run(label, scene, settings,
						r.has("caption") ? r.get("caption").getAsString() : label,
						runVideo.has("renderDistance") ? runVideo.get("renderDistance").getAsInt() : null,
						r.has("once") && r.get("once").getAsBoolean()));
			}
		}
		this.leakCheck = json.has("leakCheck") ? new LeakCheckSpec(json.getAsJsonObject("leakCheck")) : null;
		if (this.runs.isEmpty() && this.leakCheck == null)
			throw new IllegalArgumentException("a scenario needs runs");

		final JsonObject video = json.has("video") ? json.getAsJsonObject("video") : new JsonObject();
		this.world = json.has("world") ? json.get("world").getAsString() : "bench";
		this.seed = json.has("seed") ? json.get("seed").getAsLong() : null;
		this.setup = strings(json, "setup");
		this.warmup = json.has("warmup") ? json.get("warmup").getAsInt() : 15;
		this.terrainWait = json.has("terrainWait") ? Math.max(1, json.get("terrainWait").getAsInt()) : 90;
		this.record = json.has("record") ? json.get("record").getAsInt() : 60;
		this.repeats = json.has("repeats") ? Math.max(1, json.get("repeats").getAsInt()) : 1;
		this.vsync = video.has("vsync") ? video.get("vsync").getAsBoolean() : null;
		this.maxFps = video.has("maxFps") ? video.get("maxFps").getAsInt() : null;
		this.renderDistance = video.has("renderDistance") ? video.get("renderDistance").getAsInt() : null;
		this.clouds = clouds(video.has("clouds") ? video.get("clouds").getAsString() : "fancy");
		this.width = video.has("width") ? video.get("width").getAsInt() : null;
		this.height = video.has("height") ? video.get("height").getAsInt() : null;
		this.screenshot = !json.has("screenshots") || json.get("screenshots").getAsBoolean();
		this.volume = json.has("volume") ? json.get("volume").getAsFloat() : null;
		this.musicVolume = json.has("musicVolume") ? json.get("musicVolume").getAsFloat() : null;
	}

	@Nonnull
	static Scenario read(@Nonnull final Path file) throws IOException {
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			final JsonReader json = new JsonReader(reader);
			// Comments allowed
			json.setLenient(true);
			final String name = file.getFileName().toString().replaceFirst("\\.json$", "");
			return parse(name, new JsonParser().parse(json).getAsJsonObject());
		}
	}

	@Nonnull
	static Scenario parse(@Nonnull final String name, @Nonnull final JsonObject json) {
		return new Scenario(name, json);
	}

	/**
	 * Every run in the order they are made: those made once, in their order, then the others, repeated, every other
	 * time reversed (A B, B A), so a drift over the session doesn't look like a setting's cost
	 */
	@Nonnull
	List<Run> order() {
		final List<Run> order = new ArrayList<>();
		final List<Run> repeated = new ArrayList<>();
		for (final Run run : this.runs)
			(run.once ? order : repeated).add(run);
		for (int i = 0; i < this.repeats; i++) {
			final List<Run> pass = new ArrayList<>(repeated);
			if (i % 2 == 1)
				Collections.reverse(pass);
			order.addAll(pass);
		}
		return order;
	}

	@Nonnull
	private static List<String> strings(@Nonnull final JsonObject json, @Nonnull final String member) {
		final List<String> list = new ArrayList<>();
		if (json.has(member)) {
			final JsonArray array = json.getAsJsonArray(member);
			for (final JsonElement element : array)
				list.add(element.getAsString());
		}
		return list;
	}

	private static int clouds(@Nonnull final String setting) {
		switch (setting) {
			case "off":
				return 0;
			case "fast":
				return 1;
			case "fancy":
				return 2;
			default:
				throw new IllegalArgumentException("video.clouds is off, fast or fancy, not " + setting);
		}
	}
}
