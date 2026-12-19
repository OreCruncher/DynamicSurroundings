// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/SeasonCommandHandler.java @ 0656894b4f
// 26.x not taken: 85f211a3b9 26.x's command API (Brigadier): a 1.12.2 client command

package org.orecruncher.dsurround.commands;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.capabilities.season.SeasonInfoSereneSeasons;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.seasons.SimulatedSeasons;
import org.orecruncher.dsurround.lib.seasons.SubSeason;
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
 * /dsseason: shows where simulated seasons are in the year, and holds a sub-season for seeing it; /dsseason clear
 * lets it follow the calendar again, as leaving the world does
 */
@SideOnly(Side.CLIENT)
public final class CommandDSSeason extends ClientCommandBase {

    private static final String COMMAND = "dsseason";
    private static final String CLEAR = "clear";
    private static final String KEY = "dsurround.msg.dsseason.";

    @Override
    @Nonnull
    public String getName() {
        return COMMAND;
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull final ICommandSender sender) {
        return "/" + COMMAND + " [" + String.join("|", ids()) + "|" + CLEAR + "]";
    }

    private static List<String> ids() {
        return Arrays.stream(SubSeason.values()).map(SubSeason::id).collect(Collectors.toList());
    }

    @Override
    public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
            @Nonnull final String[] args) throws CommandException {
        if (args.length > 1)
            throw new WrongUsageException(getUsage(sender));
        final String message;
        if (FeatureConflict.SIMULATED_SEASONS.isBlocked()) {
            message = Localization.format(KEY + "seasons_mod", SeasonInfoSereneSeasons.PROVIDER_NAME);
        } else if (!SimulatedSeasons.isActive()) {
            message = Localization.format(KEY + "off");
        } else if (args.length == 0) {
            message = status();
        } else if (CLEAR.equalsIgnoreCase(args[0])) {
            message = Localization.format(KEY + (SimulatedSeasons.hold(null) ? "clear.success" : "clear.notset"));
        } else {
            final String id = args[0].toLowerCase(Locale.ROOT);
            final SubSeason subSeason = Arrays.stream(SubSeason.values()).filter(s -> s.id().equals(id)).findFirst()
                    .orElseThrow(() -> new WrongUsageException(getUsage(sender)));
            SimulatedSeasons.hold(subSeason);
            message = Localization.format(KEY + "hold.success", Localization.format(subSeason.translationKey()));
        }
        sender.sendMessage(new TextComponentString(message));
    }

    @Nonnull
    private static String status() {
        final World world = Minecraft.getMinecraft().world;
        final SimulatedSeasons.Today today = SimulatedSeasons.today(world == null ? 0L : world.getWorldTime());
        final String temperature = String.format(Locale.ROOT, "%+.2f", today.temperatureOffset());
        final String subSeason = Localization.format(today.subSeason().translationKey());
        if (today.held() != null)
            return Localization.format(KEY + "status.held", subSeason, temperature);
        if (today.isStill())
            return Localization.format(KEY + "status.still", subSeason, temperature);
        return Localization.format(KEY + "status", subSeason, today.dayOfSubSeason(), today.subSeasonDays(), temperature);
    }

    /**
     * Lets the season follow the calendar again, for the bench between runs and on leaving a world
     */
    public static void releaseHold() {
        SimulatedSeasons.hold(null);
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
            @Nonnull final String[] args, @Nullable final BlockPos targetPos) {
        if (args.length == 1) {
            final List<String> choices = new ArrayList<>(ids());
            choices.add(CLEAR);
            return getListOfStringsMatchingLastWord(args, choices);
        }
        return Collections.emptyList();
    }
}
