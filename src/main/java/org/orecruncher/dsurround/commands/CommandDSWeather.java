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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/WeatherCommandHandler.java @ 48e34397ec
// 26.x not taken: 48e34397ec rainbows aren't in this line
// 26.x not taken: 1345f070d1 26.x's dynamic clouds aren't in this line
// 26.x not taken: 6a57d07729 26.x's command API; /dsweather frost is here on 1.12.2's

package org.orecruncher.dsurround.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.effects.lightning.Strike;
import org.orecruncher.dsurround.processing.CloudHandler;
import org.orecruncher.dsurround.processing.GroundFogHandler;
import org.orecruncher.dsurround.processing.HeatHazeHandler;
import org.orecruncher.dsurround.processing.LightningHandler;
import org.orecruncher.dsurround.processing.RainbowHandler;
import org.orecruncher.dsurround.processing.WindowFrost;
import org.orecruncher.dsurround.runtime.weather.CloudCover;
import org.orecruncher.dsurround.runtime.weather.Wind;
import org.orecruncher.dsurround.runtime.weather.WindService;
import org.orecruncher.lib.Localization;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * /dsweather holds the weather's look for testing, as the 26.x line's command does. /dsweather wind shows the wind;
 * wind speed 0-300 holds its speed, as a percent of a full storm's wind (a thunderstorm or a dust storm blows harder);
 * wind direction holds the way it blows toward, as degrees clockwise from north or a compass point; wind clear lets it
 * go its own way. /dsweather frost 0-100 gives every window that much frost, as a percent of the most, whatever the
 * weather; frost clear goes back to the weather's. /dsweather clear lets both go. Disconnecting clears them too. A
 * client command: the wind and the frost are the client's own.
 */
@SideOnly(Side.CLIENT)
public final class CommandDSWeather extends CommandBase {

	private static final String COMMAND = "dsweather";
	private static final String CLEAR = "clear";
	private static final String WIND = "wind";
	private static final String SPEED = "speed";
	private static final String DIRECTION = "direction";
	private static final String FROST = "frost";
	private static final String LIGHTNING = "lightning";
	private static final String GROUND_FOG = "groundfog";
	private static final String HAZE = "haze";
	private static final String CLOUDS = "clouds";
	private static final String RAINBOW = "rainbow";
	private static final String PRIMARY = "primary";
	// The thickest clouds can be set, in blocks, as the 26.x line's
	private static final int MAX_CLOUD_THICKNESS = 120;
	// A full storm's wind is 100: thunderstorms and dust storms blow harder
	private static final int MAX_WIND_PERCENT = 300;

	@Override
	@Nonnull
	public String getName() {
		return COMMAND;
	}

	@Override
	@Nonnull
	public String getUsage(@Nonnull final ICommandSender sender) {
		return "/" + COMMAND + " wind [speed 0-" + MAX_WIND_PERCENT + " | direction <0-360|"
				+ String.join("|", Wind.compassPoints()) + "> | clear] | /" + COMMAND + " frost [0-100 | clear] | /"
				+ COMMAND + " lightning <ground|spider|sheet> | /" + COMMAND + " groundfog [0-100 | clear] | /"
				+ COMMAND + " haze [0-100 | clear] | /"
				+ COMMAND + " clouds [0-100 [thickness 1-" + MAX_CLOUD_THICKNESS + "] | clear] | /" + COMMAND
				+ " rainbow [0-100 [primary] | clear] | /" + COMMAND + " clear";
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 0;
	}

	@Override
	public boolean checkPermission(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender) {
		return true;
	}

	@Override
	public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args) throws CommandException {
		final Wind wind = WindService.wind();
		final String message;
		if (args.length == 1 && CLEAR.equalsIgnoreCase(args[0])) {
			releaseHolds();
			message = Localization.format("dsurround.msg.dsweather.clear");
		} else if (args.length == 1 && FROST.equalsIgnoreCase(args[0])) {
			final float frost = WindowFrost.forced();
			message = Float.isNaN(frost) ? Localization.format("dsurround.msg.dsweather.frost.status")
					: Localization.format("dsurround.msg.dsweather.frost.status.set", Math.round(frost * 100F));
		} else if (args.length == 2 && FROST.equalsIgnoreCase(args[0]) && CLEAR.equalsIgnoreCase(args[1])) {
			final boolean wasSet = !Float.isNaN(WindowFrost.forced());
			WindowFrost.clearForced();
			message = Localization.format(
					wasSet ? "dsurround.msg.dsweather.frost.clear" : "dsurround.msg.dsweather.frost.clear.notset");
		} else if (args.length == 2 && FROST.equalsIgnoreCase(args[0])) {
			final int percent = parseInt(args[1], 0, 100);
			WindowFrost.setForced(percent / 100F);
			message = Localization.format("dsurround.msg.dsweather.frost", percent);
		} else if (args.length >= 1 && args.length <= 2 && GROUND_FOG.equalsIgnoreCase(args[0])) {
			message = groundFog(args.length == 2 ? args[1] : null);
		} else if (args.length >= 1 && args.length <= 2 && HAZE.equalsIgnoreCase(args[0])) {
			message = haze(args.length == 2 ? args[1] : null);
		} else if (args.length >= 1 && args.length <= 3 && RAINBOW.equalsIgnoreCase(args[0])) {
			message = rainbow(args.length >= 2 ? args[1] : null, args.length == 3 ? args[2] : null, sender);
		} else if (args.length >= 1 && args.length <= 3 && CLOUDS.equalsIgnoreCase(args[0])) {
			message = clouds(args.length >= 2 ? args[1] : null, args.length == 3 ? args[2] : null);
		} else if (args.length == 2 && LIGHTNING.equalsIgnoreCase(args[0])) {
			final Strike.Kind kind = strikeKind(args[1]);
			if (kind == null)
				throw new WrongUsageException(getUsage(sender));
			message = LightningHandler.strikeNow(kind)
					? Localization.format("dsurround.msg.dsweather.lightning", kind.name().toLowerCase(Locale.ROOT))
					: Localization.format("dsurround.msg.dsweather.lightning.off");
		} else if (args.length == 1 && WIND.equalsIgnoreCase(args[0])) {
			message = status(wind);
		} else if (args.length == 2 && WIND.equalsIgnoreCase(args[0]) && CLEAR.equalsIgnoreCase(args[1])) {
			message = clear(wind);
		} else if (args.length == 3 && WIND.equalsIgnoreCase(args[0]) && SPEED.equalsIgnoreCase(args[1])) {
			final int percent = parseInt(args[2], 0, MAX_WIND_PERCENT);
			wind.setSpeed(Wind.speedOfPercent(percent));
			message = Localization.format("dsurround.msg.dsweather.wind.speed", percent);
		} else if (args.length == 3 && WIND.equalsIgnoreCase(args[0]) && DIRECTION.equalsIgnoreCase(args[1])) {
			final float bearing = bearingOf(args[2]);
			wind.setBearing(bearing);
			message = Localization.format("dsurround.msg.dsweather.wind.direction", Wind.compassPoint(bearing),
					Math.round(bearing));
		} else {
			throw new WrongUsageException(getUsage(sender));
		}
		sender.sendMessage(new TextComponentString(message));
	}

	@Nonnull
	private static String status(@Nonnull final Wind wind) {
		if (WindService.isStill())
			return Localization.format("dsurround.msg.dsweather.wind.still");
		final String key = wind.isSet() ? "dsurround.msg.dsweather.wind.status.set"
				: "dsurround.msg.dsweather.wind.status";
		return Localization.format(key, Wind.percentOfFullStorm(wind.speed()), Wind.compassPoint(wind.bearing()),
				Math.round(wind.bearing()));
	}

	@Nonnull
	/**
	 * Lets every hold go (the wind, the frost, the ground fog, the clouds), as /dsweather clear does: the bench does it as each
	 * run starts, so one scene's holds don't carry into the next
	 */
	public static void releaseHolds() {
		WindService.wind().clearSet();
		WindowFrost.clearForced();
		final GroundFogHandler fog = GroundFogHandler.instance();
		if (fog != null)
			fog.clearForced();
		final HeatHazeHandler haze = HeatHazeHandler.instance();
		if (haze != null)
			haze.clearForced();
		final CloudHandler clouds = CloudHandler.instance();
		if (clouds != null && clouds.forced() != null)
			clouds.clearForced();
		final RainbowHandler rainbows = RainbowHandler.instance();
		if (rainbows != null)
			rainbows.clearHeld();
	}

	private static String clear(@Nonnull final Wind wind) {
		if (!wind.isSet())
			return Localization.format("dsurround.msg.dsweather.wind.clear.notset");
		wind.clearSet();
		return Localization.format("dsurround.msg.dsweather.wind.clear");
	}

	// Degrees clockwise from north, or a compass point
	private static float bearingOf(@Nonnull final String text) throws CommandException {
		final String point = text.toUpperCase(Locale.ROOT);
		if (Wind.compassPoints().contains(point))
			return Wind.bearingOf(point);
		return parseInt(text, 0, 360) % 360;
	}

	@Override
	@Nonnull
	public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args, @Nullable final BlockPos targetPos) {
		if (args.length == 1)
			return getListOfStringsMatchingLastWord(args, WIND, FROST, LIGHTNING, GROUND_FOG, HAZE, CLOUDS, RAINBOW, CLEAR);
		if (args.length == 2 && FROST.equalsIgnoreCase(args[0]))
			return getListOfStringsMatchingLastWord(args, CLEAR);
		if (args.length == 2 && WIND.equalsIgnoreCase(args[0]))
			return getListOfStringsMatchingLastWord(args, SPEED, DIRECTION, CLEAR);
		if (args.length == 3 && RAINBOW.equalsIgnoreCase(args[0]))
			return getListOfStringsMatchingLastWord(args, PRIMARY);
		if (args.length == 2 && (GROUND_FOG.equalsIgnoreCase(args[0]) || HAZE.equalsIgnoreCase(args[0])
				|| CLOUDS.equalsIgnoreCase(args[0]) || RAINBOW.equalsIgnoreCase(args[0])))
			return getListOfStringsMatchingLastWord(args, CLEAR);
		if (args.length == 2 && LIGHTNING.equalsIgnoreCase(args[0]))
			return getListOfStringsMatchingLastWord(args, "ground", "spider", "sheet");
		if (args.length == 3 && WIND.equalsIgnoreCase(args[0]) && DIRECTION.equalsIgnoreCase(args[1]))
			return getListOfStringsMatchingLastWord(args, new ArrayList<>(Wind.compassPoints()));
		return Collections.emptyList();
	}

	@Nullable
	private static Strike.Kind strikeKind(@Nonnull final String name) {
		for (final Strike.Kind kind : Strike.Kind.values())
			if (kind.name().equalsIgnoreCase(name))
				return kind;
		return null;
	}

	/**
	 * /dsweather groundfog: its status, a thickness everywhere (0 to 100), or clear for the biomes' again
	 */
	@Nonnull
	private static String groundFog(@Nullable final String arg) throws CommandException {
		final GroundFogHandler fog = GroundFogHandler.instance();
		if (fog == null)
			return Localization.format("dsurround.msg.dsweather.groundfog.status");
		if (arg == null) {
			final float forced = fog.forced();
			return Float.isNaN(forced) ? Localization.format("dsurround.msg.dsweather.groundfog.status")
					: Localization.format("dsurround.msg.dsweather.groundfog.status.set", Math.round(forced * 100F));
		}
		if (CLEAR.equalsIgnoreCase(arg)) {
			fog.clearForced();
			return Localization.format("dsurround.msg.dsweather.groundfog.clear");
		}
		final int percent = parseInt(arg, 0, 100);
		fog.setForced(percent / 100F);
		return Localization.format("dsurround.msg.dsweather.groundfog", percent);
	}

	/**
	 * /dsweather haze: its status, a strength everywhere (0 to 100), or clear for the dimension's again
	 */
	@Nonnull
	private static String haze(@Nullable final String arg) throws CommandException {
		final HeatHazeHandler haze = HeatHazeHandler.instance();
		if (haze == null)
			return Localization.format("dsurround.msg.dsweather.haze.status");
		if (arg == null) {
			final float forced = haze.forced();
			return Float.isNaN(forced) ? Localization.format("dsurround.msg.dsweather.haze.status")
					: Localization.format("dsurround.msg.dsweather.haze.status.set", Math.round(forced * 100F));
		}
		if (CLEAR.equalsIgnoreCase(arg)) {
			haze.clearForced();
			return Localization.format("dsurround.msg.dsweather.haze.clear");
		}
		final int percent = parseInt(arg, 0, 100);
		haze.setForced(percent / 100F);
		return Localization.format("dsurround.msg.dsweather.haze", percent);
	}

	/**
	 * /dsweather clouds: what the clouds are like, a coverage (0 to 100) and optionally the thickness of the thickest
	 * (1 to 120 blocks) held until clear, or clear for the weather's again, as the 26.x line's
	 */
	@Nonnull
	private static String clouds(@Nullable final String coverage, @Nullable final String thickness) throws CommandException {
		final CloudHandler clouds = CloudHandler.instance();
		if (clouds == null)
			return Localization.format("dsurround.msg.dsweather.clouds.off");
		if (coverage == null) {
			if (!clouds.isLit())
				return Localization.format("dsurround.msg.dsweather.clouds.off");
			final CloudCover cover = clouds.cover();
			return Localization.format(clouds.forced() == null ? "dsurround.msg.dsweather.clouds.status"
					: "dsurround.msg.dsweather.clouds.status.set", Math.round(cover.coverage() * 100F),
					Math.round(cover.minThickness()), Math.round(cover.maxThickness()), Math.round(cover.baseDrop()));
		}
		if (CLEAR.equalsIgnoreCase(coverage) && thickness == null) {
			if (clouds.forced() == null)
				return Localization.format("dsurround.msg.dsweather.clouds.clear.notset");
			clouds.clearForced();
			return Localization.format("dsurround.msg.dsweather.clouds.clear");
		}
		final int percent = parseInt(coverage, 0, 100);
		final int thick = thickness == null ? -1 : parseInt(thickness, 1, MAX_CLOUD_THICKNESS);
		clouds.setForced(percent / 100F, thick < 0 ? Float.NaN : thick);
		final String off = clouds.isActive() ? "" : ".later";
		return thick < 0 ? Localization.format("dsurround.msg.dsweather.clouds" + off, percent)
				: Localization.format("dsurround.msg.dsweather.clouds.thickness" + off, percent, thick);
	}

	/**
	 * /dsweather rainbow: why there is or isn't one; a rainbow held at a strength (0 to 100), with the secondary bow
	 * unless "primary", whatever the weather; or clear to let the weather decide again, as the 26.x line's
	 */
	@Nonnull
	private static String rainbow(@Nullable final String strength, @Nullable final String primary,
			@Nonnull final ICommandSender sender) throws CommandException {
		final RainbowHandler rainbows = RainbowHandler.instance();
		if (rainbows == null)
			return Localization.format("dsurround.msg.dsweather.rainbow.status", "none");
		if (strength == null) {
			final Float held = rainbows.held();
			return held == null ? Localization.format("dsurround.msg.dsweather.rainbow.status", rainbows.status())
					: Localization.format("dsurround.msg.dsweather.rainbow.status.held", Math.round(held * 100F));
		}
		if (CLEAR.equalsIgnoreCase(strength) && primary == null)
			return Localization.format(rainbows.clearHeld() ? "dsurround.msg.dsweather.rainbow.clear"
					: "dsurround.msg.dsweather.rainbow.clear.notset");
		if (primary != null && !PRIMARY.equalsIgnoreCase(primary))
			throw new WrongUsageException("/" + COMMAND + " rainbow [0-100 [primary] | clear]");
		final int percent = parseInt(strength, 0, 100);
		rainbows.hold(percent / 100F, primary == null);
		return Localization.format(primary == null ? "dsurround.msg.dsweather.rainbow" : "dsurround.msg.dsweather.rainbow.primary",
				percent);
	}
}
