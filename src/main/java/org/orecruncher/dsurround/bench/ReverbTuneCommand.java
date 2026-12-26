// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.bench;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.openal.EFX10;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;
import org.orecruncher.dsurround.runtime.audio.effects.Efx;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

/**
 * /dsreverb: changes the enhanced sounds' reverbs while the game plays, to tune them by ear (development only, as
 * the rest of this package). Nothing is saved: a restart has the reverbs as made.
 * <ul>
 *   <li>/dsreverb type eax|standard [send]: the effect type, with each reverb's own decay, gain and HF gain</li>
 *   <li>/dsreverb set &lt;param&gt; &lt;value&gt; [send]: a parameter, on every send or one (0-3, shortest first)</li>
 *   <li>/dsreverb show [send]: the parameters as OpenAL has them</li>
 * </ul>
 */
final class ReverbTuneCommand extends CommandBase {

	// Parameter names: the EAX reverb's constant, and the standard reverb's (0 where it has none)
	private static final Map<String, int[]> PARAMS = new LinkedHashMap<>();

	static {
		param("density", EFX10.AL_EAXREVERB_DENSITY, EFX10.AL_REVERB_DENSITY);
		param("diffusion", EFX10.AL_EAXREVERB_DIFFUSION, EFX10.AL_REVERB_DIFFUSION);
		param("gain", EFX10.AL_EAXREVERB_GAIN, EFX10.AL_REVERB_GAIN);
		param("gainhf", EFX10.AL_EAXREVERB_GAINHF, EFX10.AL_REVERB_GAINHF);
		param("gainlf", EFX10.AL_EAXREVERB_GAINLF, 0);
		param("decay", EFX10.AL_EAXREVERB_DECAY_TIME, EFX10.AL_REVERB_DECAY_TIME);
		param("decayhf", EFX10.AL_EAXREVERB_DECAY_HFRATIO, EFX10.AL_REVERB_DECAY_HFRATIO);
		param("decaylf", EFX10.AL_EAXREVERB_DECAY_LFRATIO, 0);
		param("reflections", EFX10.AL_EAXREVERB_REFLECTIONS_GAIN, EFX10.AL_REVERB_REFLECTIONS_GAIN);
		param("reflectionsdelay", EFX10.AL_EAXREVERB_REFLECTIONS_DELAY, EFX10.AL_REVERB_REFLECTIONS_DELAY);
		param("late", EFX10.AL_EAXREVERB_LATE_REVERB_GAIN, EFX10.AL_REVERB_LATE_REVERB_GAIN);
		param("latedelay", EFX10.AL_EAXREVERB_LATE_REVERB_DELAY, EFX10.AL_REVERB_LATE_REVERB_DELAY);
		param("echotime", EFX10.AL_EAXREVERB_ECHO_TIME, 0);
		param("echodepth", EFX10.AL_EAXREVERB_ECHO_DEPTH, 0);
		param("modtime", EFX10.AL_EAXREVERB_MODULATION_TIME, 0);
		param("moddepth", EFX10.AL_EAXREVERB_MODULATION_DEPTH, 0);
		param("airhf", EFX10.AL_EAXREVERB_AIR_ABSORPTION_GAINHF, EFX10.AL_REVERB_AIR_ABSORPTION_GAINHF);
		param("hfref", EFX10.AL_EAXREVERB_HFREFERENCE, 0);
		param("lfref", EFX10.AL_EAXREVERB_LFREFERENCE, 0);
		param("rolloff", EFX10.AL_EAXREVERB_ROOM_ROLLOFF_FACTOR, EFX10.AL_REVERB_ROOM_ROLLOFF_FACTOR);
	}

	// What the reverbs are now (all sends one type)
	private boolean eax = true;

	private static void param(final String name, final int eax, final int standard) {
		PARAMS.put(name, new int[] { eax, standard });
	}

	@Override
	@Nonnull
	public String getName() {
		return "dsreverb";
	}

	@Override
	@Nonnull
	public String getUsage(@Nonnull final ICommandSender sender) {
		return "/dsreverb type eax|standard | set <param> <value> [send] | show [send]";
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
			@Nonnull final String[] args) throws WrongUsageException {
		final List<String> lines = new ArrayList<>();
		try {
			if (args.length >= 2 && "type".equals(args[0])) {
				final boolean toEax = "eax".equals(args[1]);
				if (!toEax && !"standard".equals(args[1]))
					throw new WrongUsageException(getUsage(sender));
				final int send = args.length > 2 ? Integer.parseInt(args[2]) : -1;
				if (run(efx -> efx.resetReverb(send, toEax), lines)) {
					this.eax = toEax;
					lines.add("Reverb type " + args[1] + (send < 0 ? " on every send" : " on send " + send));
				}
			} else if (args.length >= 3 && "set".equals(args[0])) {
				final int param = paramOf(args[1], sender);
				final float value = Float.parseFloat(args[2]);
				final int send = args.length > 3 ? Integer.parseInt(args[3]) : -1;
				if (run(efx -> efx.setReverbParameter(send, param, value), lines))
					lines.add(args[1] + " = " + value + (send < 0 ? " on every send" : " on send " + send));
			} else if (args.length >= 1 && "show".equals(args[0])) {
				final int first = args.length > 1 ? Integer.parseInt(args[1]) : 0;
				final int last = args.length > 1 ? first : Efx.SENDS - 1;
				run(efx -> {
					for (int send = first; send <= Math.min(last, efx.sends() - 1); send++) {
						final StringBuilder line = new StringBuilder("Send " + send + (this.eax ? " (eax):" : " (standard):"));
						for (final Map.Entry<String, int[]> e : PARAMS.entrySet()) {
							final int p = e.getValue()[this.eax ? 0 : 1];
							if (p != 0)
								line.append(' ').append(e.getKey()).append('=')
										.append(String.format("%.3f", efx.getReverbParameter(send, p)));
						}
						lines.add(line.toString());
					}
				}, lines);
			} else {
				throw new WrongUsageException(getUsage(sender));
			}
		} catch (final WrongUsageException e) {
			throw e;
		} catch (final Exception e) {
			ModBase.log().error("/dsreverb failed", e);
			lines.add("Failed: " + e);
		}
		for (final String line : lines) {
			sender.sendMessage(new TextComponentString(line));
			ModBase.log().info("[dsreverb] %s", line);
		}
	}

	private int paramOf(@Nonnull final String name, @Nonnull final ICommandSender sender) throws WrongUsageException {
		final int[] p = PARAMS.get(name);
		if (p == null)
			throw new WrongUsageException("Parameters: " + String.join(", ", PARAMS.keySet()));
		final int param = p[this.eax ? 0 : 1];
		if (param == 0)
			throw new WrongUsageException(name + " is the EAX reverb's only");
		return param;
	}

	private static boolean run(@Nonnull final java.util.function.Consumer<Efx> action, @Nonnull final List<String> lines) {
		if (!EnhancedSoundProcessor.withEffects(action)) {
			lines.add("Enhanced sounds aren't running");
			return false;
		}
		return true;
	}

	@Override
	@Nonnull
	public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args, @Nullable final BlockPos targetPos) {
		if (args.length == 1)
			return getListOfStringsMatchingLastWord(args, Arrays.asList("type", "set", "show"));
		if (args.length == 2 && "type".equals(args[0]))
			return getListOfStringsMatchingLastWord(args, Arrays.asList("eax", "standard"));
		if (args.length == 2 && "set".equals(args[0]))
			return getListOfStringsMatchingLastWord(args, PARAMS.keySet());
		return Collections.emptyList();
	}
}
