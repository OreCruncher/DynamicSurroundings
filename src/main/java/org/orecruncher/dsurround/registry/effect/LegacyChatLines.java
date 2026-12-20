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
package org.orecruncher.dsurround.registry.effect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Chat lines and timers in the format before entity_chat.json (4.0.x's data/chat/*.lang), turned into an
 * entity_chat.json source. RLMixins (RLCraft's) still hands them over through its "Chat Bubble Config
 * (DSurroundings)" hook ({@code EntityChatEffect}'s class comment): lines as {@code chat.<mob>.<n>=<weight>,<text>},
 * the mob by its entity id's path ({@code villager.flee} for a villager running away), {@code $MINECRAFT$} for one of
 * the game's splash texts, and timers as {@code mob -> [base, random]}.
 * <p>
 * The old lines replaced the mod's own, so each mob given lines here starts over ({@code clearLines}); mobs it doesn't
 * name keep theirs. A timer sets the mob's timing, as the old {@code setTimers} did ({@code villager.flee}'s the flee
 * lines'); flee lines with none take 4.0.x's 250 + up to 200 ticks.
 */
public final class LegacyChatLines {

	public static final String SPLASH_TOKEN = "$MINECRAFT$";

	private static final String FLEE = ".flee";
	// 4.0.x's timing for what a villager says fleeing, which its villager effect set (setTimers("villager.flee", 250,
	// 200)), not the old files: RLMixins' lines stand alone now (the mod's own are under #dsurround:villagers), so a
	// flee given no timer of its own takes it here
	static final int FLEE_INTERVAL = 250;
	static final int FLEE_RANDOM = 200;
	private static final Pattern KEY = Pattern.compile("chat\\.([a-zA-Z0-9_.]*)\\.[0-9]+$");
	private static final Pattern VALUE = Pattern.compile("^\\s*([0-9]+)\\s*,(.*)$", Pattern.DOTALL);

	private LegacyChatLines() {
	}

	/**
	 * The lines and timers as one entity_chat.json's contents, or null when there are neither
	 */
	@Nullable
	public static JsonObject toSource(@Nonnull final Map<String, String> lines,
			@Nonnull final Map<String, int[]> timers, @Nonnull final Consumer<String> problems) {
		final Map<String, JsonObject> mobs = new LinkedHashMap<>();

		for (final Map.Entry<String, String> line : lines.entrySet()) {
			final Matcher key = KEY.matcher(line.getKey());
			if (!key.matches()) {
				problems.accept(String.format("'%s' is not chat.<mob>.<number>", line.getKey()));
				continue;
			}
			final Matcher value = VALUE.matcher(line.getValue());
			if (!value.matches()) {
				problems.accept(String.format("%s: '%s' is not <weight>,<text>", line.getKey(), line.getValue()));
				continue;
			}
			final String text = value.group(2).trim();
			if (text.isEmpty()) {
				problems.accept(line.getKey() + " has no text");
				continue;
			}
			final int weight = (int) Math.min(Long.parseLong(value.group(1)), EntityChat.MAX_WEIGHT);

			String mob = key.group(1).toLowerCase(Locale.ROOT);
			final boolean flee = mob.endsWith(FLEE);
			if (flee)
				mob = mob.substring(0, mob.length() - FLEE.length());
			final JsonObject entry = section(mobs, mob, flee, problems);
			if (entry == null)
				continue;

			if (SPLASH_TOKEN.equals(text)) {
				entry.addProperty("splash", entry.has("splash") ? entry.get("splash").getAsInt() + weight : weight);
			} else {
				final JsonArray pair = new JsonArray();
				pair.add(new JsonPrimitive(text));
				pair.add(new JsonPrimitive(weight));
				entry.getAsJsonArray("lines").add(pair);
			}
		}

		for (final Map.Entry<String, int[]> timer : timers.entrySet()) {
			final int[] ticks = timer.getValue();
			if (ticks == null || ticks.length < 2 || ticks[0] < 1 || ticks[1] < 1 || ticks[0] > EntityChat.MAX_TICKS
					|| ticks[1] > EntityChat.MAX_TICKS) {
				problems.accept(String.format("timer for '%s' is not two whole numbers of ticks from 1 to %d",
						timer.getKey(), EntityChat.MAX_TICKS));
				continue;
			}
			String mob = timer.getKey().trim().toLowerCase(Locale.ROOT);
			final boolean flee = mob.endsWith(FLEE);
			if (flee)
				mob = mob.substring(0, mob.length() - FLEE.length());
			JsonObject entry = mobs.computeIfAbsent(mob, k -> new JsonObject());
			if (flee) {
				if (!entry.has("flee"))
					entry.add("flee", new JsonObject());
				entry = entry.getAsJsonObject("flee");
			}
			entry.addProperty("interval", ticks[0]);
			entry.addProperty("random", ticks[1]);
		}

		for (final JsonObject mob : mobs.values()) {
			final JsonObject flee = mob.getAsJsonObject("flee");
			if (flee != null && !flee.has("interval")) {
				flee.addProperty("interval", FLEE_INTERVAL);
				flee.addProperty("random", FLEE_RANDOM);
			}
		}

		if (mobs.isEmpty())
			return null;

		final JsonObject result = new JsonObject();
		for (final Map.Entry<String, JsonObject> mob : mobs.entrySet()) {
			final String id = EntityChat.entityId(mob.getKey());
			if (id == null)
				problems.accept(String.format("'%s' is not an entity id", mob.getKey()));
			else
				result.add(id, mob.getValue());
		}
		return result.size() == 0 ? null : result;
	}

	/**
	 * The object a mob's lines go in (its flee's for a flee line), started over the first time
	 */
	@Nullable
	private static JsonObject section(final Map<String, JsonObject> mobs, final String mob, final boolean flee,
			final Consumer<String> problems) {
		if (mob.isEmpty()) {
			problems.accept("a line names no mob");
			return null;
		}
		JsonObject entry = mobs.computeIfAbsent(mob, k -> new JsonObject());
		if (flee) {
			if (!entry.has("flee"))
				entry.add("flee", new JsonObject());
			entry = entry.getAsJsonObject("flee");
		}
		if (!entry.has("lines")) {
			entry.addProperty("clearLines", true);
			entry.add("lines", new JsonArray());
		}
		return entry;
	}
}
