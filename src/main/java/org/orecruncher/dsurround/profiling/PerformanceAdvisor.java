// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/PerformanceAdvisor.java @ efe046dabc

package org.orecruncher.dsurround.profiling;

import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.world.World;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.Display;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectManager;
import org.orecruncher.dsurround.commands.handlers.PerformanceCommandHandler;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Watches how the game runs on this machine and says which of the mod's effects cost the most of each frame, and
 * what would lower it: /dsperf asks it at any time, and when the game has run slowly for a minute with an effect
 * taking a large share of each frame, it says so in chat, once a launch for each effect (see
 * {@link PerformanceWindow} for the thresholds, {@link PerformanceAdvice} for what lowers each effect).
 * <p>
 * Once a second while in a world it takes the second's frames ({@link FrameTimes}) and each render timer's averages.
 * Seconds that would mislead are left out: paused, a screen open, the game's window not active, the first minute
 * after joining a world or changing dimension (a pack settling in), a recording or a bench run (both change
 * settings). Changing the settings starts it afresh. It never changes a setting by itself, and nothing it measures
 * leaves the machine.
 * <p>
 * 1.12.2 has no connect and disconnect events on the client thread, nor newer Minecraft's frame rate throttling
 * (idle, minimized, in a menu): a new world is noticed by the world changing, and the window by LWJGL's.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public final class PerformanceAdvisor {

    // Seconds after joining a world before anything is measured
    static final int SETTLE_SECONDS = 60;
    /**
     * Seconds measured after taking advice before saying how it went
     */
    public static final int FOLLOW_UP_SECONDS = 30;
    private static final int TICKS_PER_SECOND = 20;

    /**
     * The documentation's page on performance: the hint, /dsperf, the overlay, and tuning by hand. The 26.x line's:
     * the feature, and /dsprofile, work the same here
     */
    public static final String HELP_URL = "https://dynamic-surroundings.readthedocs.io/en/latest/troubleshooting/performance.html";

    private static final PerformanceWindow WINDOW = new PerformanceWindow();
    private static int ticks;
    // Seconds in this world so far
    private static int secondsInWorld;
    // The world measured in: a new one (joining, changing dimension) starts afresh
    private static WeakReference<World> world = new WeakReference<>(null);
    // The effects hinted of this launch: each once, whenever it comes up (an aurora at night, heat haze in a desert
    // half an hour later)
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one an effect, each hinted once a launch")
    private static final Set<String> hinted = new HashSet<>();
    private static boolean failed;
    // The advice last taken, until the settings change again or the player leaves the world
    @Nullable
    private static Change lastChange;
    // Whether how it went is still to be said
    private static boolean followUpDue;

    /**
     * Advice taken: the effect it was for, whether it turned the effect off, and what was measured just before. A
     * class, not the 26.x line's record.
     */
    public static final class Change {
        private final String effect;
        private final boolean off;
        private final PerformanceWindow.Assessment before;

        public Change(@Nonnull String effect, boolean off, @Nonnull PerformanceWindow.Assessment before) {
            this.effect = effect;
            this.off = off;
            this.before = before;
        }

        public String effect() {
            return this.effect;
        }

        public boolean off() {
            return this.off;
        }

        public PerformanceWindow.Assessment before() {
            return this.before;
        }
    }

    private PerformanceAdvisor() {
    }

    // What was measured was with the old settings, and any change since advice was taken makes the comparison unfair.
    // Posted as the settings are saved, so advice being applied (see changed) is noted after it
    @SubscribeEvent
    public static void onConfigChanged(@Nonnull ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!ModInfo.MOD_ID.equals(event.getModID()))
            return;
        WINDOW.clear();
        lastChange = null;
        followUpDue = false;
    }

    private static void reset() {
        WINDOW.clear();
        lastChange = null;
        followUpDue = false;
        ticks = 0;
        secondsInWorld = 0;
    }

    /**
     * What the last minute says
     */
    @Nonnull
    public static PerformanceWindow.Assessment assess() {
        return WINDOW.assess();
    }

    /**
     * Advice was taken and applied: what follows is measured afresh, and said against what came before once
     * {@link #FOLLOW_UP_SECONDS} are in
     */
    public static void changed(@Nonnull Change change) {
        WINDOW.clear();
        lastChange = change;
        followUpDue = true;
    }

    /**
     * The advice last taken, while what came after is still being compared with it; null if none
     */
    @Nullable
    public static Change lastChange() {
        return lastChange;
    }

    /**
     * Seconds before measuring starts in this world; 0 once it has
     */
    public static int settlingSeconds() {
        return Math.max(0, SETTLE_SECONDS - secondsInWorld);
    }

    @SubscribeEvent
    public static void tick(@Nonnull TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || failed)
            return;
        var mc = Minecraft.getMinecraft();
        try {
            if (mc.player == null || mc.world == null) {
                if (world.get() != null) {
                    FrameTimes.watch(false);
                    reset();
                    world = new WeakReference<>(null);
                }
                return;
            }
            if (world.get() != mc.world) {
                reset();
                world = new WeakReference<>(mc.world);
            }
            FrameTimes.watch(true);
            if (++ticks % TICKS_PER_SECOND != 0)
                return;
            secondsInWorld++;
            // Taken every second, so a second left out doesn't run into the next
            var second = FrameTimes.takeWatched();
            if (second == null || !measuring(mc))
                return;

            var effects = new HashMap<String, double[]>();
            for (RenderTimer timer : RenderTimers.all()) {
                // A part timed once a tick isn't a frame's
                if (timer.isStale() || timer.isPerTick())
                    continue;
                double gpu = timer.getMSecs();
                effects.put(timer.name(), new double[]{Double.isFinite(gpu) ? gpu : 0D, timer.getCpuMSecs()});
            }
            var ticks = new HashMap<String, Double>();
            EffectManager.instance().forEachTickTime(ticks::put);
            double budget = PerformanceWindow.budget(mc.gameSettings.limitFramerate);
            WINDOW.add(new PerformanceWindow.Sample(second.p50, budget, second.cpu, FrameTimes.isGpuTimed(), effects, ticks));

            if (followUpDue && lastChange != null && WINDOW.assess().seconds() >= FOLLOW_UP_SECONDS) {
                followUpDue = false;
                mc.player.sendMessage(PerformanceCommandHandler.followUp(lastChange, WINDOW.assess()));
            }

            if (ModOptions.generalOptions.performanceHints) {
                var assessment = WINDOW.assess();
                for (var effect : assessment.hinted())
                    if (hinted.add(effect.name()))
                        mc.player.sendMessage(hint(assessment, effect));
            }
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable t) {
            failed = true;
            FrameTimes.watch(false);
            ModBase.log().error("The performance advisor failed; it is off until a restart", t);
            FailSafes.turnedOff("Performance advisor: " + t);
        }
    }

    /**
     * Whether this second says something about how the game runs
     */
    private static boolean measuring(@Nonnull Minecraft mc) {
        return secondsInWorld >= SETTLE_SECONDS
                && !mc.isGamePaused()
                && mc.currentScreen == null
                && Display.isActive()
                && Profiler.state() == Profiler.State.IDLE
                && System.getProperty(BenchHook.SCENARIO_PROPERTY, "").isEmpty();
    }

    /**
     * "Heat Haze is taking 18 ms of each 65 ms frame. [Show advice] [Don't tell me again] [Performance tuning]"
     */
    @Nonnull
    static ITextComponent hint(@Nonnull PerformanceWindow.Assessment assessment, @Nonnull PerformanceWindow.EffectCost effect) {
        var message = new TextComponentTranslation("dsurround.command.dsperf.hint", effect.name(),
                String.format(Locale.ROOT, "%.1f", effect.cost()), String.format(Locale.ROOT, "%.1f", assessment.frameMs()));
        return message.appendText(" ").appendSibling(button("dsurround.command.dsperf.show", "/dsperf"))
                .appendText(" ").appendSibling(button("dsurround.command.dsperf.stop_hints", "/dsperf hints false"))
                .appendText(" ").appendSibling(helpLink());
    }

    /**
     * "[Performance tuning]", opening {@link #HELP_URL}
     */
    @Nonnull
    public static ITextComponent helpLink() {
        var link = new TextComponentTranslation("dsurround.command.dsperf.help.button");
        link.getStyle().setColor(TextFormatting.AQUA)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(HELP_URL)))
                .setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, HELP_URL));
        return link;
    }

    /**
     * "To get help with tuning, look at this page: [Performance tuning]"
     */
    @Nonnull
    public static ITextComponent help() {
        return new TextComponentTranslation("dsurround.command.dsperf.help", helpLink());
    }

    /**
     * A button putting a command in the chat box
     */
    @Nonnull
    public static ITextComponent button(@Nonnull String key, @Nonnull String command) {
        var button = new TextComponentTranslation(key);
        button.getStyle().setColor(TextFormatting.AQUA)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(command)))
                .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command));
        return button;
    }
}
