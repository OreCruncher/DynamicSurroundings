// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/EnhancedSoundProcessor.java @ 2c054c484e
// 26.x not taken: 6806441407 updateReverbShape through its Configuration: the options are ModOptions here, passed to the one Efx in upload()

package org.orecruncher.dsurround.runtime.audio;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.client.event.sound.SoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.openal.AL10;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.LogThrottle;
import org.orecruncher.dsurround.lib.threading.Tasks;
import org.orecruncher.dsurround.lib.threading.Worker;
import org.orecruncher.dsurround.profiling.SoundSamples;
import org.orecruncher.dsurround.runtime.audio.effects.Efx;
import org.orecruncher.dsurround.lib.Lifetime;

import paulscode.sound.Channel;
import paulscode.sound.Source;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.libraries.ChannelLWJGLOpenAL;

/**
 * Enhanced sound processing: reverb from the blocks around each sound, occlusion, and sound under water, worked out on
 * worker threads and set on each sound's OpenAL source (the 26.x line's).
 * <p>
 * 26.x hooks its sound engine's channels, each played, ticked and stopped on the sound engine's thread, where uploads
 * are made. 1.12.2 plays through paulscode: the game queues a play by a source's name on the client thread, and
 * paulscode's command thread later puts the source on a channel (an OpenAL source made once, at start) and plays it.
 * So here:
 * <ul>
 *   <li>the game's sound is tied to the source's name as the game queues its play ({@link #playQueued}, client
 *       thread), before the command thread can play it;</li>
 *   <li>the context is made, and first calculated, as paulscode plays the source ({@link #onSourcePlay}, command
 *       thread), just before it starts;</li>
 *   <li>it is let go as paulscode cleans the source up ({@link #onSourceCleanup});</li>
 *   <li>what changed is uploaded after each of the workers' passes, on the processor's thread: there is no tick on
 *       paulscode's threads for every source (26.x's channel tick).</li>
 * </ul>
 * Every upload, and every change to which context belongs to which source, holds paulscode's
 * {@code SoundSystemConfig.THREAD_SYNC}, which paulscode's commands hold: a context is never uploaded to a source
 * after paulscode has given its channel to another sound. paulscode's own unloading doesn't hold it, so the processor
 * stops ({@link #deinitialize}, from the game's {@code unloadSoundSystem}) before paulscode lets OpenAL go.
 */
@Mod.EventBusSubscriber(modid = ModInfo.MOD_ID, value = Side.CLIENT)
public final class EnhancedSoundProcessor {

    private static final int SOUND_PROCESS_ITERATION = 1000 / 20;   // Match MC client tick rate
    private static final LogThrottle TASK_ERRORS = LogThrottle.firstN("enhanced sound task errors", 10);
    private static final LogThrottle UPLOAD_ERRORS = LogThrottle.firstN("enhanced sound upload errors", 10);
    private static final LogThrottle FIXED_FILTER_ERRORS = LogThrottle.firstN("fixed filter errors", 10);

    private static volatile boolean isAvailable;
    // A hook failed: everything stays off until a restart
    private static volatile boolean failed;

    // The context of the sound playing on each OpenAL source, indexed by source ID - 1. Set and cleared holding
    // THREAD_SYNC (paulscode's command thread, and the thread cleaning a source up), read by the workers. Replaced
    // when the sound system starts, null while stopped.
    private static volatile AtomicReferenceArray<SourceContext> sources;

    // The game's sounds, by paulscode source name, from the play being queued until the source is cleaned up
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "a sound's from its play queued to its source cleaned up; emptied as the sounds stop")
    private static final Map<String, ISoundEmitter> PENDING = new ConcurrentHashMap<>();
    // The fixed filters of sounds that carry one (rain on a surface), by paulscode source name, the same way
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "a sound's from its play queued to its source cleaned up; emptied as the sounds stop")
    private static final Map<String, FixedFilter> FIXED = new ConcurrentHashMap<>();
    // The sound the game is in playSound for (client thread)
    @Nullable
    private static ISound playing;

    // The effects in the sound system's context; null while stopped
    private static Efx efx;

    private static Worker soundProcessor;
    // The game's sounds being processed, counted by the last pass (the worker's thread only)
    private static int liveSources;
    private static String diagnosticString = "";

    // Traces and shared results per client tick over the last second, and their sums (client thread only)
    private static final int TRACE_WINDOW_TICKS = 20;
    private static final int[] tracedWindow = new int[TRACE_WINDOW_TICKS];
    private static final int[] sharedWindow = new int[TRACE_WINDOW_TICKS];
    private static int traceWindowIndex;
    private static int tracedPerSecond;
    private static int sharedPerSecond;

    // Use our own thread pool avoiding the common pool.  Thread allocation is better controlled, and we won't run
    // into/cause any problems with other tasks in the common pool.
    private static ExecutorService threadPool;

    private static volatile WorldContext worldContext = WorldContext.NONE;

    static {
        // The game's own sounds; integrations register theirs
        SourceProviders.register(EnhancedSoundProcessor::forEachDueSource);
    }

    private EnhancedSoundProcessor() {
    }

    public static WorldContext getWorldContext() {
        return worldContext;
    }

    /**
     * Indicates if enhanced sound processing is available.
     *
     * @return true if the feature is available, false otherwise.
     */
    public static boolean isAvailable() {
        return isAvailable && !failed;
    }

    private static synchronized ExecutorService pool() {
        if (threadPool == null) {
            int threads = ModOptions.enhancedSounds.backgroundThreadWorkers;
            // One is plenty: the heaviest bench scene (sound.json's burst) handed the workers 1.85 ms a second on
            // 2026-12-17, and a pass's updates done one after another take well under 1 ms of its 50
            if (threads == 0)
                threads = 1;
            ModBase.log().info("Threads allocated to enhanced sound processor: %d", threads);
            // Named daemon threads: identifiable in thread dumps and profilers, and they can't keep the game's
            // process alive after it exits. The pool lives as long as the game.
            threadPool = Executors.newFixedThreadPool(threads, Worker.threadFactory("Enhanced Sound Task"));
        }
        return threadPool;
    }

    /**
     * Sets up processing when the sound system starts: on paulscode's command thread, after its library made its
     * context and channels
     *
     * @param auxSends the auxiliary sends each source has
     * @param legacy   an OpenAL Soft before 1.19, for which the reverbs are tuned
     */
    static void initialize(final int auxSends, final boolean legacy) {
        efx = Efx.create(auxSends, legacy, tailScale(), levelScale());

        sources = new AtomicReferenceArray<>(AudioUtilities.getMaxSounds());
        // Here rather than as the first sound starts and waits for it
        ModBase.log().debug("Enhanced sounds: the first calculation's classes loaded (%d named)", SourceAcoustics.preload());

        if (soundProcessor == null) {
            soundProcessor = new Worker(
                    "Enhanced Sound Processor",
                    EnhancedSoundProcessor::processSounds,
                    SOUND_PROCESS_ITERATION,
                    ModBase.log()
            );
            soundProcessor.start();
        }

        isAvailable = true;
        SoundSamples.setAvailable(true);
    }

    /**
     * The sound system is unloading: on the client thread, before paulscode lets OpenAL go. Waits for a pass in
     * progress, so nothing is uploaded after.
     */
    static void deinitialize() {
        if (isAvailable) {
            isAvailable = false;
            SoundSamples.setAvailable(false);
            if (soundProcessor != null) {
                // Waits for a run in progress to finish, so it isn't using the sources or effects cleared below
                soundProcessor.stop();
                soundProcessor = null;
            }
            // Under THREAD_SYNC, which onSourcePlay holds on paulscode's command thread: cleared between its check
            // and its use of them, a sound starting then threw, and the fail-safe turned the feature off
            synchronized (SoundSystemConfig.THREAD_SYNC) {
                sources = null;
                efx = null;
            }
        }
        // Not refreshed while they are off: the last tick's held the world (and the player) until they came back
        worldContext = WorldContext.NONE;
        PENDING.clear();
        FIXED.clear();
    }

    /**
     * Development tuning (the bench's /dsreverb): runs an action on the effects holding THREAD_SYNC. False if the
     * enhanced sounds aren't running.
     */
    public static boolean withEffects(@Nonnull final Consumer<Efx> action) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            final Efx current = efx;
            if (current == null || !isAvailable())
                return false;
            action.accept(current);
            return true;
        }
    }

    /**
     * Turns enhanced sounds off until a restart: a hook into the game or paulscode threw
     */
    public static void failed(@Nonnull final Throwable t) {
        if (t instanceof VirtualMachineError)
            throw (VirtualMachineError) t;
        if (failed)
            return;
        failed = true;
        final String message = "Enhanced sound processing failed; sounds play without it until a restart";
        ModBase.log().error(message, t);
        FailSafes.turnedOff(message);
    }

    private static boolean shouldIgnoreSound(@Nonnull final ISound sound) {
        final SoundCategory category = sound.getCategory();
        return sound.getAttenuationType() == ISound.AttenuationType.NONE
                || category == SoundCategory.MASTER
                || category == SoundCategory.MUSIC
                || category == SoundCategory.WEATHER;
    }

    /**
     * Whether a sound given this fixed filter will play through it: the processor is on, and its OpenAL has the kind of
     * filter (the game's own OpenAL Soft 1.15.1 has only the low-pass). Where not, the sound should be made to sound
     * like it some other way (the rain on surfaces: by volume and pitch).
     */
    public static boolean canSetFilter(@Nullable final FixedFilter filter) {
        final Efx effects = efx;
        return filter != null && isAvailable() && effects != null && effects.canSet(filter.type());
    }

    /**
     * The game begins or ends playing a sound (SoundManager.playSound): client thread
     */
    public static void playSound(@Nullable final ISound sound) {
        // Only the client thread's: with soundOptions.discardNonClientSoundPlays off, another thread's play (a mod's,
        // the integrated server's) wrote the sound the client thread's play was about to tie to its source
        if (Minecraft.getMinecraft().isCallingFromMinecraftThread())
            playing = sound;
    }

    /**
     * The game queues paulscode's play of a source (SoundSystem.play), normally while in playSound: client thread
     */
    public static void playQueued(@Nullable final String sourceName) {
        // Another thread's play would take the client thread's sound for its own source (see playSound)
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread())
            return;
        final ISound sound = playing;
        if (sound == null || sourceName == null || !isAvailable())
            return;
        // A sound with a fixed filter of its own gets that as it starts, and nothing else (see onSourcePlay). Only one
        // that has one: here every sound of the mod's is a Carrier (SoundInstance), most with none, and returning for
        // them all left the mod's own sounds (footsteps, spot sounds, block ambience) without reverb. 26.x's carriers
        // are the rain's and filtered steps' own classes, always with a filter
        if (sound instanceof FixedFilter.Carrier) {
            final FixedFilter fixed = ((FixedFilter.Carrier) sound).fixedFilter();
            if (fixed != null) {
                FIXED.put(sourceName, fixed);
                return;
            }
        }
        if (shouldIgnoreSound(sound))
            return;
        PENDING.put(sourceName, new InstanceEmitter(sound));
    }

    /**
     * paulscode plays a source, on a channel now its own, just before it starts: on the command thread, holding
     * THREAD_SYNC. A sound of the game's gets its context, and its first calculation.
     */
    public static void onSourcePlay(@Nonnull final Source source) {
        if (!isAvailable())
            return;
        final AtomicReferenceArray<SourceContext> current = sources;
        final Efx effects = efx;
        final int id = sourceOf(source.channel);
        if (current == null || effects == null || id <= 0 || id > current.length())
            return;
        // The channel's source played other sounds before: start this one without what they had set. A context still
        // there is let go (no longer uploaded), its sound having lost the channel
        current.set(id - 1, null);
        // paulscode checks its own calls' errors as it makes them: one left over isn't this source's
        AL10.alGetError();
        try {
            effects.reset(id);
        } catch (final Exception e) {
            // OpenAL has one error flag, and paulscode's stream thread makes its calls without THREAD_SYNC: an error
            // seen here may be the stream's. The sound plays as it is; turning the feature off for it would end it
            // for the session
            UPLOAD_ERRORS.error(e, "Unable to reset the source of %s", source.sourcename);
            return;
        }
        // A sound with a fixed filter of its own (rain on a surface): that, set before it starts, and nothing else.
        // 26.x queues it after the start on its sound engine's thread; here it is set on the same thread, before
        final FixedFilter fixed = source.sourcename == null ? null : FIXED.get(source.sourcename);
        if (fixed != null) {
            try {
                effects.uploadFixed(id, fixed);
            } catch (final Exception e) {
                // The sound plays as it is
                FIXED_FILTER_ERRORS.error(e, "Unable to set a fixed filter on %s", source.sourcename);
            }
            return;
        }
        final ISoundEmitter emitter = source.sourcename == null ? null : PENDING.get(source.sourcename);
        if (emitter == null)
            // Not one of the game's processed sounds
            return;
        final SourceContext ctx = new SourceContext(id, effects, emitter, source);
        try {
            ctx.exec();
            current.set(id - 1, ctx);
        } catch (final Exception e) {
            // The sound plays without its effects
            UPLOAD_ERRORS.error(e, "Unable to set sound effects for %s", ctx);
        }
    }

    /**
     * paulscode cleans a source up: the sound is over. Its context goes, if its channel is still its own.
     */
    public static void onSourceCleanup(@Nonnull final Source source) {
        if (source.sourcename != null) {
            PENDING.remove(source.sourcename);
            FIXED.remove(source.sourcename);
        }
        final AtomicReferenceArray<SourceContext> current = sources;
        final int id = sourceOf(source.channel);
        if (current == null || id <= 0 || id > current.length())
            return;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            final SourceContext ctx = current.get(id - 1);
            if (ctx != null && ctx.owner() == source)
                current.set(id - 1, null);
        }
    }

    private static int sourceOf(@Nullable final Channel channel) {
        if (channel instanceof ChannelLWJGLOpenAL) {
            final IntBuffer al = ((ChannelLWJGLOpenAL) channel).ALSource;
            return al == null ? 0 : al.get(0);
        }
        return 0;
    }

    /**
     * The sound the game is about to hand paulscode, after Forge's PlaySoundEvent: a sound mapping or another mod may
     * have put one of its own in place of the one playSound began with, at another place or with another filter. Posted
     * as the source is made, just before paulscode's play (playQueued)
     */
    @SubscribeEvent
    public static void onSoundSource(@Nonnull final SoundEvent.SoundSourceEvent event) {
        playSound(event.getSound());
    }

    /**
     * Establishes the current world context for further computation, once a client tick
     */
    @SubscribeEvent
    public static void clientTick(@Nonnull final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START)
            return;
        if (isAvailable()) {
            worldContext = new WorldContext();
        } else if (worldContext != WorldContext.NONE) {
            // Off (the fail-safe turned them off, or they aren't loaded): the last context held its world and player
            // until a restart
            worldContext = WorldContext.NONE;
        }
        updateTraceCounts();
    }

    /**
     * Moves the last tick's trace counts into the one second window.
     */
    private static void updateTraceCounts() {
        final int traced = SourceAcoustics.takeTracedCount();
        final int shared = SourceAcoustics.takeSharedCount();
        final int i = traceWindowIndex;
        tracedPerSecond += traced - tracedWindow[i];
        sharedPerSecond += shared - sharedWindow[i];
        tracedWindow[i] = traced;
        sharedWindow[i] = shared;
        traceWindowIndex = (i + 1) % TRACE_WINDOW_TICKS;
    }

    /**
     * Separate thread for evaluating the environment for the sound play.  These routines can get a little heavy
     * so offloading to a separate thread to keep it out of either the client tick or sound engine makes sense.
     * The pass ends uploading what changed (see the class comment).
     */
    private static void processSounds() {
        final boolean timed = SoundSamples.isRecording();
        final long began = timed ? System.nanoTime() : 0;
        try {
            if (!isAvailable())
                return;
            final ExecutorService pool = pool();

            final List<Future<?>> tasks = new ArrayList<>();
            SourceProviders.forEachDue(task -> tasks.add(pool.submit(task)));

            diagnosticString = String.format("(ticked: %d)", tasks.size());

            // SourceContext catches and logs its own exceptions, so a task failing here threw an Error (a game class
            // changed under it, say)
            final boolean done = Tasks.awaitAll(tasks, TASK_ERRORS, "An enhanced sound task");

            // As 26.x's pass, without the uploads, which are timed as uploads (26.x makes them on the sound engine's
            // thread)
            if (timed)
                SoundSamples.pass(System.nanoTime() - began, liveSources);

            if (done)
                upload();

        } catch (final Throwable t) {
            ModBase.log().error("Error in the enhanced sound processor", t);
        }
    }

    // The player's Reverb Tail Length and Reverb Level, as factors
    private static float tailScale() {
        return ModOptions.enhancedSounds.reverbTailLength / 100F;
    }

    private static float levelScale() {
        return ModOptions.enhancedSounds.reverbLevel / 100F;
    }

    /**
     * Uploads what changed for every sound playing, holding THREAD_SYNC; first the reverbs' tail length and level, if
     * the player changed them. Asked each pass rather than on a config event, so every way an option changes (the
     * config screen, a preset, the bench's settings) reaches the reverbs.
     */
    private static void upload() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            final AtomicReferenceArray<SourceContext> current = sources;
            if (current == null || !isAvailable())
                return;
            final Efx effects = efx;
            try {
                if (effects != null)
                    effects.setShape(tailScale(), levelScale());
            } catch (final Exception e) {
                UPLOAD_ERRORS.error(e, "Unable to set the reverbs' tail length and level");
            }
            for (int i = 0; i < current.length(); i++) {
                final SourceContext ctx = current.get(i);
                if (ctx == null)
                    continue;
                try {
                    ctx.tick();
                } catch (final Exception e) {
                    UPLOAD_ERRORS.error(e, "Unable to set sound effects for %s", ctx);
                }
            }
        }
    }

    /**
     * The game's sounds due a recalculation. Each source will be examined once per 7 ticks. See
     * SourceContext.UPDATE_FREQUENCY_TICKS for the current interval.
     */
    private static void forEachDueSource(@Nonnull final Consumer<Callable<?>> action) {
        // Read once: deinitialize() may clear it from the client thread
        final AtomicReferenceArray<SourceContext> current = sources;
        if (current == null)
            return;
        int live = 0;
        for (int i = 0; i < current.length(); i++) {
            final SourceContext ctx = current.get(i);
            if (ctx != null) {
                live++;
                if (ctx.shouldExecute())
                    action.accept(ctx);
            }
        }
        liveSources = live;
    }

    /**
     * Gather diagnostics for the display
     */
    @SubscribeEvent
    public static void onGatherText(@Nonnull final CollectDiagnosticsEvent event) {
        final Worker worker = soundProcessor;
        if (isAvailable() && worker != null) {
            event.add(CollectDiagnosticsEvent.Section.Systems, worker.getDiagnosticString() + " " + diagnosticString);
            event.add(CollectDiagnosticsEvent.Section.Systems,
                    String.format("Sound traces/s: %d (shared: %d)", tracedPerSecond, sharedPerSecond));
        } else {
            event.add(CollectDiagnosticsEvent.Section.Systems, "Enhanced sound processing disabled");
        }
    }
}
