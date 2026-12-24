// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/SourceContext.java @ 0a37c4076c
// 26.x not taken: 0a37c407 the description is built only on a calculation's failure, and samples nothing (InstanceEmitter.describe)

package org.orecruncher.dsurround.runtime.audio;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.common.base.MoreObjects;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.openal.EFX10;
import org.orecruncher.dsurround.lib.LogThrottle;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.profiling.SoundSamples;
import org.orecruncher.dsurround.runtime.audio.effects.Efx;
import org.orecruncher.dsurround.runtime.audio.effects.LowPassData;
import org.orecruncher.dsurround.runtime.audio.effects.SourcePropertyFloat;

/**
 * The enhanced sound processing of one sound playing on an OpenAL source: its filters, calculated by the worker
 * threads ({@link #call()}) from where its {@link ISoundEmitter} is, and uploaded to the source ({@link #tick()}).
 * <p>
 * 26.x uploads on the thread playing the sound, its context's; here uploads are made holding paulscode's
 * {@code THREAD_SYNC}, by the thread starting the sound (paulscode's command thread) and after each of the workers'
 * passes (see EnhancedSoundProcessor). Its paulscode source is kept as its {@link #owner()}: a source's channel can be
 * handed to another before the first source is cleaned up.
 */
public final class SourceContext implements Callable<Void> {

    private static final LogThrottle CALCULATION_ERRORS = LogThrottle.firstN("sound effect calculation errors", 10);

    // Frequency of sound effect updates in thread schedule ticks.  Works out to be 3 times a second.
    private static final int UPDATE_FEQUENCY_TICKS = 7;

    // Sounds starting may spend 2 ms calculating every 50 ms (a client tick): about four calculations that trace, at
    // a hundred a second more than play usually starts, so only a burst is held back
    private static final StartBudget START_BUDGET = new StartBudget(50_000_000L, 2_000_000L, System::nanoTime);

    private final Object sync = new Object();
    // One per reverb, shortest first; Efx decides which of the context's sends carries each
    private final LowPassData[] reverbs = new LowPassData[Efx.SENDS];
    private final LowPassData direct;
    private final SourcePropertyFloat airAbsorb;
    private final SourceAcoustics acoustics;

    private final int sourceId;
    private final Efx efx;
    private final ISoundEmitter emitter;
    private final Object owner;

    // The emitter's position, taken at the start of each calculation so it holds still during it
    private volatile Vec3d pos;

    // Cleared by disable(), on the thread playing the sound; read by the worker threads
    private volatile boolean isEnabled = true;
    // 1, not 0: a context is made as its sound is asked to play and calculated as it starts (exec); at 0 the workers'
    // next pass took it at once, often before then
    private int updateCount = 1;
    // Held through a calculation: the workers and the thread starting the sound both calculate, and SourceAcoustics'
    // traces and cache are one calculation's at a time. Two at once wrote one result over the other, cached it as
    // valid and shared it with the sounds about it
    private final AtomicBoolean calculating = new AtomicBoolean();

    /**
     * @param sourceId the OpenAL source the sound plays on
     * @param efx      the effects of the OpenAL context the source belongs to
     * @param emitter  what the sound comes from
     * @param owner    the paulscode source playing it
     */
    public SourceContext(int sourceId, Efx efx, ISoundEmitter emitter, Object owner) {
        this.sourceId = sourceId;
        this.efx = efx;
        this.emitter = emitter;
        this.owner = owner;
        for (int i = 0; i < this.reverbs.length; i++)
            this.reverbs[i] = new LowPassData();
        this.direct = new LowPassData();
        this.airAbsorb = new SourcePropertyFloat(EFX10.AL_AIR_ABSORPTION_FACTOR, EFX10.AL_DEFAULT_AIR_ABSORPTION_FACTOR, EFX10.AL_MIN_AIR_ABSORPTION_FACTOR, EFX10.AL_MAX_AIR_ABSORPTION_FACTOR);
        this.pos = emitter.position();
        this.acoustics = new SourceAcoustics(this);
    }

    public Object sync() {
        return this.sync;
    }

    /**
     * The paulscode source the sound plays from
     */
    public Object owner() {
        return this.owner;
    }

    public int getId() {
        return this.sourceId;
    }

    public boolean isEnabled() {
        return this.isEnabled;
    }

    /**
     * Stops processing the sound and takes its filters off, for a source that plays on without them. Called where
     * {@link #tick()} is.
     */
    public void disable() {
        synchronized (this.sync()) {
            this.isEnabled = false;
            for (var reverb : this.reverbs)
                reverb.disable();
            this.direct.disable();
            this.airAbsorb.setProcess(false);
            this.efx.uploadIfChanged(this.sourceId, this.reverbs, this.direct);
            this.airAbsorb.apply(this.sourceId);
            AudioUtilities.validate("SourceHandler::disable");
        }
    }

    /**
     * The send filter for a reverb, 0 (the shortest) to {@link Efx#SENDS} - 1.
     */
    public LowPassData getReverb(int reverb) {
        return this.reverbs[reverb];
    }

    public LowPassData getDirect() {
        return this.direct;
    }

    public SourcePropertyFloat getAirAbsorb() {
        return this.airAbsorb;
    }

    /**
     * Where the sound was at the start of the current calculation.
     */
    public Vec3d getPosition() {
        return this.pos;
    }

    public SoundCategory getCategory() {
        return this.emitter.category();
    }

    /**
     * Whether the listener is close enough to hear the sound.
     */
    public boolean inRange(final Vec3d listener) {
        return this.emitter.inRange(listener);
    }

    /**
     * Uploads what changed. Called holding paulscode's {@code THREAD_SYNC}, while the source is this sound's.
     */
    public void tick() {
        if (this.isEnabled()) {
            final boolean timed = SoundSamples.isRecording();
            final long began = timed ? System.nanoTime() : 0;
            synchronized (this.sync()) {
                // Upload what changed since the last tick
                this.efx.uploadIfChanged(this.sourceId, this.reverbs, this.direct);
                this.airAbsorb.apply(this.sourceId);

                AudioUtilities.validate("SourceHandler::tick");
            }
            if (timed)
                SoundSamples.uploaded(System.nanoTime() - began);
        }
    }

    /**
     * Called by the sound processing thread when scheduling work items for sound updates.  This routine should only
     * be called by the background thread.
     *
     * @return true the work item should be scheduled; false otherwise
     */
    public boolean shouldExecute() {
        return (this.updateCount++ % UPDATE_FEQUENCY_TICKS) == 0;
    }

    @Override
    public Void call() {
        final boolean timed = SoundSamples.isRecording();
        final long began = timed ? System.nanoTime() : 0;
        // The sound starting has it: its result is this pass's
        if (!this.calculating.compareAndSet(false, true))
            return null;
        try {
            this.captureState();
            this.updateImpl();
        } finally {
            this.calculating.set(false);
        }
        if (timed)
            SoundSamples.updated(System.nanoTime() - began);
        return null;
    }

    /**
     * Calculates and uploads straight away, when the sound starts playing, while the start budget lasts: past it, the
     * sound starts without its effects and is due on the workers' next pass (see {@link StartBudget}). Called where
     * {@link #tick()} is.
     */
    public void exec() {
        // A worker calculating it already (or past the budget): the sound starts without its effects, due on the next
        // pass
        if (!START_BUDGET.mayCalculate() || !this.calculating.compareAndSet(false, true)) {
            // Due on the next pass: shouldExecute() is true when the count is a multiple of the frequency
            this.updateCount = 0;
            if (SoundSamples.isRecording())
                SoundSamples.deferred();
            return;
        }
        final long began = System.nanoTime();
        try {
            this.captureState();
            this.updateImpl();
        } finally {
            this.calculating.set(false);
        }
        this.updateCount = Randomizer.current().nextInt(UPDATE_FEQUENCY_TICKS);
        this.tick();
        final long took = System.nanoTime() - began;
        START_BUDGET.spend(took);
        if (SoundSamples.isRecording())
            SoundSamples.started(took);
    }

    private void updateImpl() {
        try {
            this.acoustics.calculate(EnhancedSoundProcessor.getWorldContext());
        } catch (final Exception e) {
            // Usually a world unloading while the background threads are using it, which is harmless. Logged
            // (a limited number of times) so that anything else, like a calculation that always fails, is seen.
            CALCULATION_ERRORS.error(e, "Unable to calculate sound effects for %s", this.emitter.describe());
        }
    }

    private void captureState() {
        this.pos = this.emitter.position();
    }

    @Override
    public String toString() {
        return MoreObjects.toStringHelper(this)
                .addValue(this.emitter.describe())
                .toString();
    }

}
