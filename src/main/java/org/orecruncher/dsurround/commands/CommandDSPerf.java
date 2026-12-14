// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/PerformanceCommand.java @ efe046dabc
// 26.x not taken: 1bc45d956e Brigadier's command tree and newer Minecraft's client command registration: 1.12.2's ClientCommandBase

package org.orecruncher.dsurround.commands;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.commands.handlers.PerformanceCommandHandler;
import org.orecruncher.dsurround.profiling.PerformanceAdvisor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * /dsperf: what the mod's effects cost on this machine over the last minute, and what would lower them (see
 * {@link PerformanceCommandHandler}); /dsperf apply effect, /dsperf overlay on|off, /dsperf hints true|false, and
 * /dsperf help, a link to the documentation's page on it. This line's command class, named as its others are.
 */
@SideOnly(Side.CLIENT)
public final class CommandDSPerf extends ClientCommandBase {

    private static final String COMMAND = "dsperf";
    private static final String APPLY = "apply";
    private static final String HINTS = "hints";
    private static final String OVERLAY = "overlay";
    private static final String HELP = "help";

    @Override
    @Nonnull
    public String getName() {
        return COMMAND;
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull final ICommandSender sender) {
        return "/" + COMMAND + " [" + HELP + " | " + APPLY + " <effect> | " + OVERLAY + " <on|off> | " + HINTS + " <true|false>]";
    }

    @Override
    public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
                        @Nonnull final String[] args) throws CommandException {
        if (args.length == 0) {
            send(sender, PerformanceCommandHandler.report(ModBase.config()));
            return;
        }
        final String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1 && HELP.equals(sub)) {
            sender.sendMessage(PerformanceAdvisor.help());
        } else if (args.length == 2 && APPLY.equals(sub)) {
            send(sender, PerformanceCommandHandler.apply(ModBase.config(), args[1].toLowerCase(Locale.ROOT)));
        } else if (args.length == 2 && OVERLAY.equals(sub) && ("on".equalsIgnoreCase(args[1]) || "off".equalsIgnoreCase(args[1]))) {
            sender.sendMessage(PerformanceCommandHandler.overlay("on".equalsIgnoreCase(args[1])));
        } else if (args.length == 2 && HINTS.equals(sub)) {
            sender.sendMessage(PerformanceCommandHandler.hints(ModBase.config(), parseBoolean(args[1])));
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    private static void send(@Nonnull final ICommandSender sender, @Nonnull final List<ITextComponent> messages) {
        for (final ITextComponent message : messages)
            sender.sendMessage(message);
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
                                          @Nonnull final String[] args, @Nullable final BlockPos targetPos) {
        if (args.length == 1)
            return getListOfStringsMatchingLastWord(args, HELP, APPLY, OVERLAY, HINTS);
        if (args.length == 2) {
            final String sub = args[0].toLowerCase(Locale.ROOT);
            if (APPLY.equals(sub))
                return getListOfStringsMatchingLastWord(args, PerformanceCommandHandler.ids());
            if (OVERLAY.equals(sub))
                return getListOfStringsMatchingLastWord(args, "on", "off");
            if (HINTS.equals(sub))
                return getListOfStringsMatchingLastWord(args, "true", "false");
        }
        return Collections.emptyList();
    }
}
