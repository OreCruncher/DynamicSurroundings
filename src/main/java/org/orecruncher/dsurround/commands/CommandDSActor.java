// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/ActorCommandHandler.java @ 29be495193
// 26.x package: not followed (1.12.2's client commands are CommandBase classes in commands, one class a command)

package org.orecruncher.dsurround.commands;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.config.ActorKind;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.processing.WorldActorHandler;
import org.orecruncher.lib.Localization;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * /dsactor tells how many world actors of each kind are about; /dsactor &lt;kind&gt; [seed [bearing]] starts one ahead
 * of the player, whatever the biome and weather, for testing, as the 26.x line's command does. The reply names the
 * seed, so the same one can be summoned again. A bearing (compass degrees clockwise from north: 90 is east) has it drift
 * that way rather than with the day's wind, which a bench scene needs to see the same ones go the same way every
 * launch: the wind's day is the world's total time's, which goes on while the time of day is held. A client command:
 * world actors are the client's own.
 */
@SideOnly(Side.CLIENT)
public final class CommandDSActor extends ClientCommandBase {

    private static final String COMMAND = "dsactor";
    private static final String KEY = "dsurround.command.dsactor.";

    @Override
    @Nonnull
    public String getName() {
        return COMMAND;
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull final ICommandSender sender) {
        return "/" + COMMAND + " [" + String.join("|", kindNames()) + " [seed [bearing]]]";
    }

    // The kinds this line has
    private static List<String> kindNames() {
        final WorldActorHandler handler = WorldActorHandler.instance();
        return Arrays.stream(ActorKind.values()).filter(k -> handler == null || handler.hasKind(k))
                .map(ActorKind::getName).collect(Collectors.toList());
    }

    @Override
    public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
            @Nonnull final String[] args) throws CommandException {
        final WorldActorHandler handler = WorldActorHandler.instance();
        final EntityPlayer player = Minecraft.getMinecraft().player;
        if (handler == null || player == null)
            return;

        final String message;
        if (args.length == 0) {
            final String counts = Arrays.stream(ActorKind.values()).filter(handler::hasKind)
                    .map(kind -> kind.getName() + " " + handler.count(kind)).collect(Collectors.joining(", "));
            message = Localization.format(KEY + "status", counts);
        } else if (args.length <= 3) {
            final ActorKind kind = Arrays.stream(ActorKind.values())
                    .filter(k -> handler.hasKind(k) && k.getName().equals(args[0].toLowerCase(Locale.ROOT)))
                    .findFirst().orElse(null);
            if (kind == null)
                throw new WrongUsageException(getUsage(sender));
            final long seed;
            final Float bearing;
            try {
                seed = args.length >= 2 ? Long.parseLong(args[1]) : Randomizer.current().nextLong();
                bearing = args.length == 3 ? Float.parseFloat(args[2]) : null;
            } catch (final NumberFormatException e) {
                throw new WrongUsageException(getUsage(sender));
            }
            if (bearing != null && !(bearing >= 0F && bearing <= 360F))
                throw new WrongUsageException(getUsage(sender));
            final WorldActorHandler.Summoned summoned = handler.summon(player, kind, seed, bearing);
            final String result;
            switch (summoned) {
                case STARTED:
                    result = "summon.success";
                    break;
                case NO_PLACE:
                    result = "summon.noplace";
                    break;
                default:
                    result = "summon.off";
                    break;
            }
            message = Localization.format(KEY + result, kind.getName(), Long.toString(seed));
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
        sender.sendMessage(new TextComponentString(message));
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
            @Nonnull final String[] args, @Nullable final BlockPos targetPos) {
        if (args.length == 1)
            return getListOfStringsMatchingLastWord(args, new ArrayList<>(kindNames()));
        return Collections.emptyList();
    }
}
