// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/commands/handlers/PerformanceCommandHandler.java @ efe046dabc

package org.orecruncher.dsurround.commands.handlers;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.gui.ConfigSaver;
import org.orecruncher.dsurround.client.gui.PresetConfirmScreen;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.config.OptionPaths;
import org.orecruncher.dsurround.config.PresetLoader;
import org.orecruncher.dsurround.gui.overlay.PerformanceOverlay;
import org.orecruncher.dsurround.profiling.PerformanceAdvice;
import org.orecruncher.dsurround.profiling.PerformanceAdvisor;
import org.orecruncher.dsurround.profiling.PerformanceGauge;
import org.orecruncher.dsurround.profiling.PerformanceWindow;
import org.orecruncher.dsurround.profiling.Profiler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * /dsperf: how the game has run over the last minute, which of the mod's effects cost the most of each frame, and a
 * button for each putting the command that turns it down in the chat box; /dsperf apply effect asks (listing the
 * changes) and applies it; /dsperf hints true|false turns the advisor's chat hint on or off. See
 * {@link PerformanceAdvisor}.
 * <p>
 * 1.12.2 times frames from Forge's render tick, not an optional hook, so the 26.x line's "frames can't be measured"
 * never applies here.
 */
@SideOnly(Side.CLIENT)
public final class PerformanceCommandHandler {

    private static final String KEY = "dsurround.command.dsperf.";
    // The most effects listed, and the least an effect costs to be listed, ms a frame
    static final int LISTED = 6;
    static final double LISTED_MS = 0.05D;
    // The least a tick handler takes to be listed, ms a tick
    static final double TICK_LISTED_MS = 0.02D;
    private static final String LOW = "low";

    private PerformanceCommandHandler() {
    }

    @Nonnull
    public static List<ITextComponent> report(@Nonnull Configuration config) {
        return report(config, PerformanceAdvisor.assess(), PerformanceAdvisor.settlingSeconds(), Profiler.isAvailable(),
                find(PresetLoader.current(), LOW));
    }

    /**
     * The report for an assessment
     *
     * @param settling   seconds before measuring starts in this world
     * @param canProfile whether a profile can be recorded here (see {@link Profiler#isAvailable})
     * @param low        the Low preset, if there is one
     */
    @Nonnull
    static List<ITextComponent> report(@Nonnull Configuration config, @Nonnull PerformanceWindow.Assessment assessment,
                                       int settling, boolean canProfile, @Nullable ConfigPreset low) {
        var messages = new ArrayList<ITextComponent>();
        var change = PerformanceAdvisor.lastChange();
        if (change != null && assessment.seconds() >= PerformanceAdvisor.FOLLOW_UP_SECONDS)
            messages.add(followUp(change, assessment, canProfile));
        if (!assessment.measured()) {
            int left = settling + PerformanceWindow.LEAST_SECONDS - assessment.seconds();
            messages.add(new TextComponentTranslation(KEY + "measuring", left));
            return messages;
        }

        int budgetFps = (int) Math.round(1000D / assessment.budgetMs());
        messages.add(new TextComponentTranslation(KEY + (assessment.over() ? "over" : "within"), assessment.seconds(),
                ms(assessment.frameMs()), assessment.fps(), ms(assessment.budgetMs()), budgetFps));
        if (!assessment.gpuTimed())
            messages.add(new TextComponentTranslation(KEY + "cpu_only"));

        var listed = assessment.effects().stream().filter(e -> e.cost() >= LISTED_MS).limit(LISTED)
                .collect(Collectors.toList());
        if (listed.isEmpty())
            messages.add(new TextComponentTranslation(KEY + "nothing_drawn"));
        for (var effect : listed)
            messages.add(line(config, assessment, effect));

        // The work each effect does once a tick, on the CPU. No buttons: the advice is for what slows frames
        var ticks = assessment.ticks().stream().filter(t -> t.ms() >= TICK_LISTED_MS).limit(LISTED)
                .collect(Collectors.toList());
        if (!ticks.isEmpty()) {
            messages.add(new TextComponentTranslation(KEY + "ticks"));
            for (var tick : ticks)
                messages.add(new TextComponentTranslation(KEY + "tick", name(PerformanceGauge.displayName(tick.name())),
                        String.format(Locale.ROOT, "%.2f", tick.ms())));
        }

        if (assessment.gameBound())
            messages.add(new TextComponentTranslation(KEY + "game_bound"));
        else if (assessment.over() && low != null)
            lowPreset(config, assessment, low).ifPresent(messages::add);
        if (assessment.over() && canProfile)
            messages.add(profile());
        if (assessment.over())
            messages.add(PerformanceAdvisor.help());
        return messages;
    }

    @Nullable
    private static ConfigPreset find(@Nonnull List<ConfigPreset> presets, @Nonnull String id) {
        for (var preset : presets)
            if (preset.id().equalsIgnoreCase(id))
                return preset;
        return null;
    }

    @Nonnull
    private static ITextComponent name(@Nonnull String text) {
        var name = new TextComponentString(text);
        name.getStyle().setColor(TextFormatting.GOLD);
        return name;
    }

    @Nonnull
    private static ITextComponent profileButton() {
        var button = new TextComponentTranslation(KEY + "profile.button");
        button.getStyle().setColor(TextFormatting.AQUA)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation(KEY + "profile.hover")))
                .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/dsprofile"));
        return button;
    }

    /**
     * Offers a profile recording: it shows where the time goes beyond the mod's own effects (other mods, the game,
     * pauses), for the mod's authors
     */
    @Nonnull
    static ITextComponent profile() {
        return new TextComponentTranslation(KEY + "profile").appendText(" ").appendSibling(profileButton());
    }

    /**
     * "Heat Haze: 18.0 ms GPU, 0.3 ms CPU, 28% of a frame [Turn off]"
     */
    @Nonnull
    private static ITextComponent line(@Nonnull Configuration config, @Nonnull PerformanceWindow.Assessment assessment,
                                       @Nonnull PerformanceWindow.EffectCost effect) {
        var line = assessment.gpuTimed()
                ? new TextComponentTranslation(KEY + "effect", name(effect.name()), ms(effect.gpu()), ms(effect.cpu()), percent(effect.share()))
                : new TextComponentTranslation(KEY + "effect_cpu", name(effect.name()), ms(effect.cpu()), percent(effect.share()));
        var suggestion = PerformanceAdvice.suggest(effect.name(), config);
        if (!suggestion.isPresent())
            return line;
        var changes = PresetConfirmScreen.changeList(suggestion.get().preset().changes(config));
        var command = "/dsperf apply " + PerformanceAdvice.id(effect.name());
        var button = new TextComponentTranslation(KEY + (suggestion.get().step().off() ? "turn_off" : "turn_down"));
        button.getStyle().setColor(TextFormatting.AQUA)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(changes)))
                .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command));
        return line.appendText(" ").appendSibling(button);
    }

    /**
     * What the Low preset would do about the effects listed, while over budget: those it turns off, with what they
     * cost, and those it lowers; nothing if it would change nothing, or touch none of them
     */
    @Nonnull
    private static Optional<ITextComponent> lowPreset(@Nonnull Configuration config,
                                                      @Nonnull PerformanceWindow.Assessment assessment,
                                                      @Nonnull ConfigPreset low) {
        if (low.changes(config).isEmpty())
            return Optional.empty();
        var off = new ArrayList<String>();
        var lowered = new ArrayList<String>();
        double saved = 0D;
        for (var effect : assessment.effects()) {
            if (effect.cost() < LISTED_MS)
                continue;
            // Drawing, so on: the preset turning it off saves what it cost
            if (PerformanceAdvice.turnsOff(low, effect.name())) {
                off.add(effect.name());
                saved += effect.cost();
            } else if (PerformanceAdvice.lowers(low, effect.name())) {
                lowered.add(effect.name());
            }
        }
        if (off.isEmpty() && lowered.isEmpty())
            return Optional.empty();
        var name = new TextComponentString(low.displayName(PerformanceCommandHandler::translation));
        ITextComponent message;
        if (off.isEmpty())
            message = new TextComponentTranslation(KEY + "low.lowers", name, String.join(", ", lowered));
        else if (lowered.isEmpty())
            message = new TextComponentTranslation(KEY + "low.off", name, String.join(", ", off), ms(saved));
        else
            message = new TextComponentTranslation(KEY + "low.both", name, String.join(", ", off), ms(saved), String.join(", ", lowered));
        var command = "/dsconfig preset " + LOW;
        var button = new TextComponentTranslation(KEY + "low.button", name.createCopy());
        button.getStyle().setColor(TextFormatting.AQUA)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(command)))
                .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command));
        return Optional.of(message.appendText(" ").appendSibling(button));
    }

    @Nullable
    private static String translation(@Nonnull String key) {
        return I18n.hasKey(key) ? I18n.format(key) : null;
    }

    /**
     * How things went since taking the advice for an effect, set against what was measured just before: "After
     * turning down Aurora (cinematic): frames 14.2 -> 4.1 ms (70 -> 244 FPS), now within budget. Aurora (cinematic):
     * 13.9 -> 4.0 ms." The effect's own line only if it drew since (an aurora fades, the player moves on); a button
     * for the advice while still over budget.
     */
    @Nonnull
    public static ITextComponent followUp(@Nonnull PerformanceAdvisor.Change change, @Nonnull PerformanceWindow.Assessment now) {
        return followUp(change, now, Profiler.isAvailable());
    }

    @Nonnull
    static ITextComponent followUp(@Nonnull PerformanceAdvisor.Change change, @Nonnull PerformanceWindow.Assessment now,
                                   boolean canProfile) {
        var before = change.before();
        var message = new TextComponentTranslation(KEY + (change.off() ? "after.off" : "after.down"), name(change.effect()),
                ms(before.frameMs()), ms(now.frameMs()), before.fps(), now.fps());
        message.appendSibling(new TextComponentTranslation(KEY + (now.over() ? "after.over" : "after.within")));
        var was = before.parts().get(change.effect());
        var is = now.parts().get(change.effect());
        if (change.off() || is != null && is.cost() > 0D) {
            double after = is == null ? 0D : is.cost();
            message.appendText(" ").appendSibling(new TextComponentTranslation(KEY + "after.effect", name(change.effect()),
                    ms(was == null ? 0D : was.cost()), ms(after)));
        } else {
            message.appendText(" ").appendSibling(new TextComponentTranslation(KEY + "after.not_drawn", name(change.effect())));
        }
        if (now.over()) {
            message.appendText(" ").appendSibling(PerformanceAdvisor.button(KEY + "show", "/dsperf"));
            if (canProfile)
                message.appendText(" ").appendSibling(profileButton());
            message.appendText(" ").appendSibling(PerformanceAdvisor.helpLink());
        }
        return message;
    }

    /**
     * Asks whether to take the advice for an effect, listing the changes; the confirmation applies and saves
     *
     * @param id the effect's id, as {@link PerformanceAdvice#id} gives it
     */
    @Nonnull
    public static List<ITextComponent> apply(@Nonnull Configuration config, @Nonnull String id) {
        var effect = PerformanceAdvice.byId(id);
        if (!effect.isPresent())
            return Collections.singletonList(new TextComponentTranslation(KEY + "apply.unknown", id));
        var before = PerformanceAdvisor.assess();
        var suggestion = PerformanceAdvice.suggest(effect.get(), config);
        if (!suggestion.isPresent())
            return Collections.singletonList(new TextComponentTranslation(KEY + "apply.nothing", effect.get()));
        // Measured afresh once applied, and set against what was measured now
        PresetConfirmScreen.ask(suggestion.get().preset(),
                () -> PerformanceAdvisor.changed(new PerformanceAdvisor.Change(effect.get(), suggestion.get().step().off(), before)));
        return Collections.emptyList();
    }

    /**
     * Shows or hides the performance overlay, for this session
     */
    @Nonnull
    public static ITextComponent overlay(boolean on) {
        PerformanceOverlay.show(on);
        return new TextComponentTranslation(KEY + (on ? "overlay.on" : "overlay.off"));
    }

    /**
     * Turns the chat hint on or off, and saves
     */
    @Nonnull
    public static ITextComponent hints(@Nonnull Configuration config, boolean on) {
        var option = OptionPaths.find(config, "generalOptions.performanceHints");
        if (option != null) {
            option.property.set(on);
            ConfigSaver.saveAndNotify(config);
        }
        return new TextComponentTranslation(KEY + (on ? "hints.on" : "hints.off"));
    }

    /**
     * The ids of the effects that can be turned down, for the command's suggestions
     */
    @Nonnull
    public static List<String> ids() {
        return PerformanceAdvice.adjustable().stream().map(PerformanceAdvice::id).collect(Collectors.toList());
    }

    @Nonnull
    private static String ms(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @Nonnull
    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.0f%%", share * 100D);
    }
}
