// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/Profiler.java @ 592a40e649

package org.orecruncher.dsurround.profiling;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.profiling.JfrSupport;
import org.orecruncher.dsurround.lib.profiling.ProfileFiles;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.File;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * /dsprofile: sets up a scene ({@link ProfileScene}), records the game with Java Flight Recorder while it shows, and
 * zips the recording into the mod's profiles folder with a short summary (see {@link ProfileFiles}), nothing private in
 * it (see {@code FlightRecording}). When it is done, the player is told where it is, the summary is copied to the
 * clipboard (1.12.2's chat can't copy on a click), and the log gets the render timers and the summary.
 * <p>
 * Java Flight Recorder needs Java 8u262 or newer: without it, the player is told, and nothing that uses it is loaded.
 * Ported from the 26.x line.
 */
@SideOnly(Side.CLIENT)
public final class Profiler {

    /**
     * The start of the recordings' file names
     */
    public static final String FILE_PREFIX = "dsurround-";

    private static final String KEY = "dsurround.command.dsprofile.";

    // Added to the scene's settling the first time since the game started, for JFR to warm up in: the first
    // recording's slowdown lasted seconds
    static final int WARM_UP_SECONDS = 10;

    /**
     * Where a profile is
     */
    public enum State {
        /**
         * None is being made
         */
        IDLE,
        /**
         * Set up, waiting for the scene to settle before recording
         */
        WAITING,
        /**
         * Recording
         */
        RECORDING
    }

    private static final AtomicBoolean BUSY = new AtomicBoolean();
    // Set on the profile's thread, read on the render thread (ProfileOverlay, the bench's screenshot)
    private static volatile State state = State.IDLE;
    // When what it is doing now ends, by System.nanoTime
    private static volatile long until;
    // What is being recorded, in a few words, shown under the recording's line (ProfileOverlay): set by a bench run
    @Nullable
    private static volatile String caption;
    // The scene being set up and recorded, null when none: the aurora's shows whatever the night's chance
    @Nullable
    private static volatile ProfileScene scene;

    private Profiler() {
    }

    public static State state() {
        return state;
    }

    /**
     * What is being recorded, shown under the recording's line, or null for none
     */
    @Nullable
    public static String caption() {
        return caption;
    }

    public static void setCaption(@Nullable final String text) {
        caption = text;
    }

    /**
     * The scene a profile is being made of, waiting or recording; null when none
     */
    @Nullable
    public static ProfileScene scene() {
        return scene;
    }

    /**
     * Seconds until it starts recording, while waiting, or until it is done, while recording
     */
    public static long secondsLeft() {
        return Math.max(0L, (until - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
    }

    /**
     * Whether a profile is being made: set up, waiting or recording
     */
    public static boolean isBusy() {
        return BUSY.get();
    }

    /**
     * Whether a profile is recording now, past its warm-up
     */
    public static boolean isRecording() {
        return state == State.RECORDING;
    }

    /**
     * Where recordings go
     */
    @Nonnull
    public static Path folder() {
        return new File(ModBase.dataDirectory(), "profiles").toPath();
    }

    /**
     * Whether Java Flight Recorder can record here
     */
    public static boolean isAvailable() {
        return JfrSupport.isAvailable();
    }

    /**
     * Sets the scene up and starts recording, on the render thread. The recording runs on a thread of its own.
     *
     * @return what to tell the player
     */
    @Nonnull
    public static List<ITextComponent> start(@Nonnull final ProfileScene scene, final int seconds) {
        return start(scene, seconds, path -> {
        });
    }

    /**
     * As {@link #start(ProfileScene, int)}, telling {@code done} on the render thread where the zipped recording is
     * once it is finished, or null if it couldn't be made. Not told if it didn't start (the result says why).
     */
    @Nonnull
    public static List<ITextComponent> start(@Nonnull final ProfileScene scene, final int seconds,
            @Nonnull final Consumer<Path> done) {
        final List<ITextComponent> lines = new ArrayList<>();
        if (!isAvailable()) {
            lines.add(new TextComponentTranslation(KEY + "unavailable", System.getProperty("java.version")));
            return lines;
        }
        if (!BUSY.compareAndSet(false, true)) {
            lines.add(new TextComponentTranslation(KEY + "busy"));
            return lines;
        }

        final Minecraft mc = Minecraft.getMinecraft();
        final ProfileEnvironment environment;
        final List<ProfileFeature> features;
        try {
            environment = ProfileEnvironment.capture();
            // The settings and what stands aside, as they are now: a bench run's settings are in by now
            features = ProfileFeature.capture();
        } catch (final RuntimeException e) {
            BUSY.set(false);
            ModBase.log().error("Unable to capture the profile's environment", e);
            lines.add(new TextComponentTranslation(KEY + "failed", e.toString()));
            return lines;
        }

        final int settle = scene.settle() + (ProfileSources.isWarm() ? 0 : WARM_UP_SECONDS);
        lines.add(new TextComponentTranslation(KEY + "started", scene.commandName(),
                new TextComponentTranslation(scene.translationKey() + ".what"), settle, seconds,
                new TextComponentTranslation(scene.translationKey() + ".tip")));
        if (!scene.commands().isEmpty()) {
            var list = "/" + String.join(", /", scene.commands());
            final EntityPlayerSP player = mc.player;
            if (mc.isIntegratedServerRunning() && player != null) {
                for (final String command : scene.commands())
                    player.sendChatMessage("/" + command);
                lines.add(new TextComponentTranslation(KEY + "sent", list));
            } else {
                lines.add(new TextComponentTranslation(KEY + "notsent", list));
            }
        }

        final Path file = folder().resolve(ProfileFiles.name(FILE_PREFIX, scene.commandName(), LocalDateTime.now()));
        Profiler.scene = scene;
        state = State.WAITING;
        until = System.nanoTime() + settle * 1_000_000_000L;
        final Thread thread = new Thread(() -> {
            Path zip = null;
            try {
                zip = record(scene, settle, file, seconds, environment, features);
            } finally {
                state = State.IDLE;
                Profiler.scene = null;
                final Path result = zip;
                mc.addScheduledTask(() -> {
                    BUSY.set(false);
                    done.accept(result);
                });
            }
        }, "Dynamic Surroundings profile");
        thread.setDaemon(true);
        thread.start();
        return lines;
    }

    /**
     * @return the zipped recording, or null if it couldn't be made
     */
    @Nullable
    private static Path record(@Nonnull final ProfileScene scene, final int settle, @Nonnull final Path file,
            final int seconds, @Nonnull final ProfileEnvironment environment, @Nonnull final List<ProfileFeature> features) {
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            ProfileSources.warmUp(Duration.ofSeconds(settle));
            tell(new TextComponentTranslation(KEY + "recording", seconds));
            state = State.RECORDING;
            until = System.nanoTime() + seconds * 1_000_000_000L;
            try {
                ProfileSources.record(file, Duration.ofSeconds(seconds), environment, features);
            } finally {
                state = State.IDLE;
            }
            // A summary to paste where a player asks for help; the recording is still made without one
            String text = null;
            ProfileHeadline headline = null;
            try {
                var summary = ProfileSummary.of(file,
                        RenderTimers.all().stream().map(RenderTimer::name).collect(Collectors.toList()));
                text = summary.text(scene.commandName());
                headline = summary.headline();
            } catch (final Exception e) {
                ModBase.log().warn("Unable to summarize the profile %s: %s", file.getFileName(), e);
            }
            var zip = ProfileFiles.zip(file, text);
            var summaryText = text;
            var summaryHeadline = headline;
            Minecraft.getMinecraft().addScheduledTask(() -> report(zip, summaryText, summaryHeadline));
            return zip;
        } catch (Throwable t) {
            ModBase.log().error("Unable to record a profile", t);
            tell(new TextComponentTranslation(KEY + "failed", t.toString()));
            return null;
        }
    }

    /**
     * Says where the recording is, the name opening it when clicked, with the frame rate and the costliest effect, and
     * copies the summary to the clipboard; and logs it, with the summary and the render timers that measured lately. On
     * the render thread.
     */
    private static void report(@Nonnull final Path file, @Nullable final String summary,
            @Nullable final ProfileHeadline headline) {
        final ITextComponent name = new TextComponentString(file.getFileName().toString());
        name.setStyle(new Style().setColor(TextFormatting.AQUA).setUnderlined(true)
                .setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file.toAbsolutePath().toString()))
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(file.toString()))));
        final int fps = Minecraft.getDebugFPS();
        tell(new TextComponentTranslation(KEY + "done", name, fps));
        ModBase.log().info("Profile recorded to %s (%d FPS)", file, fps);
        for (final RenderTimer timer : RenderTimers.all()) {
            if (timer.isStale())
                continue;
            ModBase.log().info("  %s: GPU %.3f ms (peak %.3f), CPU %.3f ms", timer.name(), timer.getMSecs(),
                    timer.getPeakMSecs(), timer.getCpuMSecs());
        }
        if (headline != null)
            tell(new TextComponentTranslation(KEY + "headline", headline.fps, headline.effect,
                    percent(headline.gpuShare), percent(headline.cpuShare)));
        if (summary != null) {
            ModBase.log().info("Profile summary:%n%s", summary);
            GuiScreen.setClipboardString(summary);
            tell(new TextComponentTranslation(KEY + "copied"));
        }
    }

    @Nonnull
    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.0f%%", share * 100D);
    }

    private static void tell(@Nonnull final ITextComponent message) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            final EntityPlayerSP player = Minecraft.getMinecraft().player;
            if (player != null)
                player.sendMessage(message);
        });
    }
}
