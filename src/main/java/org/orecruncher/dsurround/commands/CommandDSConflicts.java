// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/ConflictsCommandHandler.java @ 592a40e649
// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/ConflictsCommand.java @ 592a40e649

package org.orecruncher.dsurround.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.lib.compat.ShaderPackFeature;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.mixinutils.OptionalHook;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * /dsconflicts lists in chat what of the mod's is off, and why: the features that stand aside for another mod
 * installed (naming it), and while a shader pack is in use the effects it keeps off among those switched on, as the
 * 26.x line's. This line adds what its fail-safes did this session: the features an error turned off until a restart,
 * and the errors logged where a feature carries on (the log has the errors). The hooks another mod's change to the
 * game's code left unapplied are listed with the other mods' conflicts, as 26.x's (OptionalHook).
 */
@SideOnly(Side.CLIENT)
public final class CommandDSConflicts extends ClientCommandBase {

	private static final String COMMAND = "dsconflicts";

	@Override
	@Nonnull
	public String getName() {
		return COMMAND;
	}

	@Override
	@Nonnull
	public String getUsage(@Nonnull final ICommandSender sender) {
		return "/" + COMMAND;
	}

	@Override
	public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args) throws CommandException {
		if (args.length != 0)
			throw new WrongUsageException(getUsage(sender));
		final List<Conflict> conflicts = new ArrayList<>();
		for (final FeatureConflict conflict : FeatureConflict.values())
			if (conflict.isBlocked())
				conflicts.add(new Conflict(conflict.translationKey(), conflict.blockingMods().stream()
						.map(ModEnvironment::getModId).collect(Collectors.joining(", "))));
		final List<String> shaderPackKeeps = ShaderPacks.inUse() ? ShaderPackFeature.switchedOn().stream()
				.map(ShaderPackFeature::translationKey).collect(Collectors.toList()) : null;
		final List<String> hooks = OptionalHook.missing().stream().map(OptionalHook::translationKey)
				.collect(Collectors.toList());
		for (final ITextComponent message : messages(conflicts, hooks, shaderPackKeeps, FailSafes.turnedOff(),
				FailSafes.logged()))
			sender.sendMessage(message);
	}

	/**
	 * A feature standing aside, by its text key, and the mods it stands aside for
	 */
	static final class Conflict {
		final String key;
		final String mods;

		Conflict(@Nonnull final String key, @Nonnull final String mods) {
			this.key = key;
			this.mods = mods;
		}
	}

	/**
	 * The messages, each part after a heading of its own, or one saying nothing is off
	 *
	 * @param missingHooks    the text keys of the optional hooks that didn't apply
	 * @param shaderPackKeeps the text keys of the effects switched on that a shader pack keeps off, or null when no
	 *                        pack is in use
	 */
	@Nonnull
	static List<ITextComponent> messages(@Nonnull final List<Conflict> conflicts,
			@Nonnull final List<String> missingHooks, @Nullable final List<String> shaderPackKeeps,
			@Nonnull final List<String> turnedOff, @Nonnull final List<String> logged) {
		final List<ITextComponent> messages = new ArrayList<>();
		if (!conflicts.isEmpty() || !missingHooks.isEmpty()) {
			messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.header"));
			for (final Conflict conflict : conflicts)
				messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.entry",
						new TextComponentTranslation(conflict.key), conflict.mods));
			for (final String key : missingHooks)
				messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.hook",
						new TextComponentTranslation(key)));
		}
		if (shaderPackKeeps != null) {
			messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.shader_pack"));
			for (final String key : shaderPackKeeps)
				messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.shader_pack_entry",
						new TextComponentTranslation(key)));
		}
		section(messages, "dsurround.command.dsconflicts.failed", turnedOff);
		section(messages, "dsurround.command.dsconflicts.errors", logged);
		if (messages.isEmpty())
			return Collections.singletonList(new TextComponentTranslation("dsurround.command.dsconflicts.none"));
		return messages;
	}

	// A heading and each message as the log says it (English: the log's own words)
	private static void section(@Nonnull final List<ITextComponent> messages, @Nonnull final String heading,
			@Nonnull final List<String> lines) {
		if (lines.isEmpty())
			return;
		messages.add(new TextComponentTranslation(heading));
		for (final String line : lines)
			messages.add(new TextComponentTranslation("dsurround.command.dsconflicts.line",
					new TextComponentString(line)));
	}
}
