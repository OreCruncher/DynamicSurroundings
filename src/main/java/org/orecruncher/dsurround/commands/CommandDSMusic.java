// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/MusicManagerCommandHandler.java @ 903e76848c
// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/MusicManagerCommand.java @ 903e76848c

package org.orecruncher.dsurround.commands;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.music.DSurroundMusicTicker;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * {@code /dsmm reset | pause | unpause | whatsplaying}, a client command, as the 26.x line's: works the mod's music
 * manager, where it is the game's (see {@link DSurroundMusicTicker})
 */
@SideOnly(Side.CLIENT)
public final class CommandDSMusic extends CommandBase {

    private static final String COMMAND = "dsmm";
    private static final String WHATS_PLAYING = "whatsplaying";

    @Override
    @Nonnull
    public String getName() {
        return COMMAND;
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull final ICommandSender sender) {
        return "/" + COMMAND + " <reset|pause|unpause|" + WHATS_PLAYING + ">";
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
        if (args.length != 1)
            throw new WrongUsageException(getUsage(sender));
        final String what = args[0];
        if (WHATS_PLAYING.equalsIgnoreCase(what)) {
            sender.sendMessage(whatsPlaying());
            return;
        }
        for (final DSurroundMusicTicker.Commands command : DSurroundMusicTicker.Commands.values())
            if (command.commandName().equalsIgnoreCase(what)) {
                sender.sendMessage(execute(command));
                return;
            }
        throw new WrongUsageException(getUsage(sender));
    }

    @Nonnull
    private static ITextComponent whatsPlaying() {
        try {
            final Optional<DSurroundMusicTicker> manager = DSurroundMusicTicker.current();
            if (!manager.isPresent())
                return new TextComponentTranslation("dsurround.command.dsmm.notpresent");
            return new TextComponentTranslation("dsurround.command.dsmm.whatsplaying.success",
                    manager.get().whatsPlaying());
        } catch (final VirtualMachineError e) {
            throw e;
        } catch (final Throwable t) {
            return new TextComponentTranslation("dsurround.command.dsmm.whatsplaying.failure", t.getMessage());
        }
    }

    @Nonnull
    private static ITextComponent execute(@Nonnull final DSurroundMusicTicker.Commands command) {
        try {
            final Optional<DSurroundMusicTicker> manager = DSurroundMusicTicker.current();
            if (!manager.isPresent())
                return new TextComponentTranslation("dsurround.command.dsmm.notpresent");
            manager.get().doCommand(command);
            return new TextComponentTranslation("dsurround.command.dsmm." + command.commandName() + ".success");
        } catch (final VirtualMachineError e) {
            throw e;
        } catch (final Throwable t) {
            return new TextComponentTranslation("dsurround.command.dsmm." + command.commandName() + ".failure",
                    t.getMessage());
        }
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
                                          @Nonnull final String[] args, @Nullable final BlockPos targetPos) {
        if (args.length == 1)
            return getListOfStringsMatchingLastWord(args, "reset", "pause", "unpause", WHATS_PLAYING);
        return Collections.emptyList();
    }
}
