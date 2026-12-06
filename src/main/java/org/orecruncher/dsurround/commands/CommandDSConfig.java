// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/ConfigCommandHandler.java @ 3c9b48ca1b
// 26.x not taken: 3c9b48ca1b newer Minecraft's command dispatcher: a client command of 1.12.2's here, the handler's work in it
// 26.x not taken: 545a80e35f its components and the configuration's data: 1.12.2's chat components (the same gold names, hovers and clicks) and Forge's config

package org.orecruncher.dsurround.commands;

import net.minecraft.client.resources.I18n;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.gui.PresetConfirmScreen;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.config.PresetLoader;
import org.orecruncher.lib.Localization;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * /dsconfig preset lists the config presets (dsconfigs/presets.json); /dsconfig preset &lt;name&gt; applies one and saves
 * the configuration, as its button on the config screen does, from the 26.x line. A client command.
 */
@SideOnly(Side.CLIENT)
public final class CommandDSConfig extends CommandBase {

    private static final String COMMAND = "dsconfig";
    private static final String PRESET = "preset";

    @Override
    @Nonnull
    public String getName() {
        return COMMAND;
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull final ICommandSender sender) {
        return "/" + COMMAND + " " + PRESET + " [name]";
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
        if (args.length < 1 || args.length > 2 || !PRESET.equalsIgnoreCase(args[0]))
            throw new WrongUsageException(getUsage(sender));
        final List<ConfigPreset> presets = PresetLoader.current();
        final String message;
        if (args.length == 1) {
            sender.sendMessage(list(presets));
            return;
        } else {
            final ConfigPreset preset = find(presets, args[1]);
            if (preset == null) {
                message = Localization.format("dsurround.msg.dsconfig.preset.unknown", args[1], names(presets));
            } else {
                final int problems = PresetConfirmScreen.applyAndSave(preset);
                message = problems == 0 ? Localization.format("dsurround.msg.dsconfig.preset", preset.id())
                        : Localization.format("dsurround.msg.dsconfig.preset.problems", preset.id(), problems);
            }
        }
        sender.sendMessage(new TextComponentString(message));
    }

    @Nullable
    private static ConfigPreset find(@Nonnull final List<ConfigPreset> presets, @Nonnull final String id) {
        for (final ConfigPreset preset : presets)
            if (preset.id().equalsIgnoreCase(id))
                return preset;
        return null;
    }

    /**
     * The presets, as the 26.x line lists them: each name in gold, its description on hover, a click putting
     * /dsconfig preset (name) in the chat box
     */
    @Nonnull
    private static ITextComponent list(@Nonnull final List<ConfigPreset> presets) {
        final ITextComponent names = new TextComponentString("");
        for (int i = 0; i < presets.size(); i++) {
            final ConfigPreset preset = presets.get(i);
            if (i > 0)
                names.appendText(", ");
            final ITextComponent name = new TextComponentString(preset.displayName(CommandDSConfig::translation));
            name.getStyle().setColor(TextFormatting.GOLD)
                    .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/" + COMMAND + " " + PRESET + " " + preset.id()))
                    .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            new TextComponentString(preset.displayDescription(CommandDSConfig::translation))));
            names.appendSibling(name);
        }
        return new TextComponentTranslation("dsurround.msg.dsconfig.preset.list", names);
    }

    @Nullable
    private static String translation(@Nonnull final String key) {
        return I18n.hasKey(key) ? I18n.format(key) : null;
    }

    @Nonnull
    private static String names(@Nonnull final List<ConfigPreset> presets) {
        final List<String> ids = new ArrayList<>();
        for (final ConfigPreset preset : presets)
            ids.add(preset.id());
        return String.join(", ", ids);
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
                                          @Nonnull final String[] args, @Nullable final BlockPos targetPos) {
        if (args.length == 1)
            return getListOfStringsMatchingLastWord(args, PRESET);
        if (args.length == 2 && PRESET.equalsIgnoreCase(args[0])) {
            final List<String> ids = new ArrayList<>();
            for (final ConfigPreset preset : PresetLoader.current())
                ids.add(preset.id());
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return Collections.emptyList();
    }
}
