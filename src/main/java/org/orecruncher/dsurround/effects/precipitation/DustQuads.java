// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/DropMeshes.java @ fca3d872e7
// 26.x not taken: 9c8a959433 the rain, snow, flecks, streaks and spots: only the dust is built here, as the rest is made on the GPU or costs too little a frame to be worth the threading
// 26.x not taken: c959c1cc47 its kinds, requests and marks: one build, of the dust, kept apart from the drops' packing
// 26.x not taken: b8cc8697bf its view from the projection and modelview matrices: this line's View, with the edges of the view (ViewSides) read once on the render thread
// 26.x not taken: b3818813f3 QuadWriter: the drops' own Quads (DropRenderer), faster here for thousands of quads

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * A dust storm's quads built on threads of their own, as the 26.x line builds its weather's (DropMeshes): started once
 * the frame's camera is set, early in the world pass, and taken when the weather is drawn, later in the same pass, so
 * the render thread only draws them. The motes' grains are most of the work (16 a mote, a quad each: 25,000-40,000 in
 * a full storm, about 70 ns each), more than the millisecond or two of the world drawn between the start and the
 * weather, frame limit or not (the game waits out its limit after the frame): so the motes are split among
 * {@link #PARTS} threads, each building its share, the first the puffs as well. Where the GPU makes the grains
 * ({@link GpuMotes}), only the puffs are built here, by the first.
 * <p>
 * What the builds read doesn't change while they run: the drops drawn (the field's step works on the other set) and
 * their packing, which changes only when the field finishes a step, and the field is ticked before the builds start,
 * every caller that changes it waiting for them first ({@link #await}). Each writes only its own buffers. A part that
 * isn't for the frame drawn (its camera moved: another pass, or a mod drawing the world again), or isn't done after
 * {@link #WAIT_NANOS}, is built by the render thread into buffers of its own instead, and its thread told to stop
 * (asked every 64 motes): left to finish, it built on into the next frame, whose start waited for it, the work done
 * twice. {@link #await} stops the builds too, before waiting them out, as a frame no longer wants them.
 */
@SideOnly(Side.CLIENT)
public final class DustQuads {

    /**
     * How long the render thread waits for the builds, all told, before building what isn't done itself: the 26.x
     * line's. A starved thread there held frames 10-30 ms when they waited for it whatever it took.
     */
    static final long WAIT_NANOS = 2_000_000L;

    /**
     * Threads the motes are split among: three, fewer on a machine with few cores (leaving two for the game's own
     * threads), at least one
     */
    public static final int PARTS = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() - 2));

    private static final ExecutorService BUILDERS = Executors.newFixedThreadPool(PARTS, new ThreadFactory() {
        private final AtomicInteger made = new AtomicInteger();

        @Override
        public Thread newThread(@Nonnull final Runnable task) {
            final Thread thread = new Thread(task, "dsurround-DustQuads-" + this.made.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    });

    /**
     * A share of the motes (the first's with the puffs): the buffers its thread builds into and those the render thread
     * builds it into when the thread's aren't ready
     */
    private static final class Part {
        final DropRenderer.Quads dust = new DropRenderer.Quads();
        final DropRenderer.Quads motes = new DropRenderer.Quads();
        final DropRenderer.Quads dustHere = new DropRenderer.Quads();
        final DropRenderer.Quads motesHere = new DropRenderer.Quads();
        @Nullable
        CompletableFuture<Void> build;
        // Set once its thread's build is no longer wanted: written here instead, or the frame given up
        final AtomicBoolean stopped = new AtomicBoolean();
        volatile long nanos;
        // What is drawn this frame: the thread's buffers or the render thread's
        DropRenderer.Quads drawnDust;
        DropRenderer.Quads drawnMotes;
    }

    private final Part[] parts = new Part[PARTS];
    // What the builds under way, or last done, were for
    @Nullable
    private PrecipitationField field;
    @Nullable
    private DropRenderer.View view;
    private float partialTick;
    private boolean motes;
    // How long the slowest part taken last took, on its thread
    private long buildNanos;
    // Parts built on the render thread, as they weren't ready (diagnostics)
    private int builtHere;

    public DustQuads() {
        for (int i = 0; i < PARTS; i++) {
            this.parts[i] = new Part();
            this.parts[i].drawnDust = this.parts[i].dustHere;
            this.parts[i].drawnMotes = this.parts[i].motesHere;
        }
    }

    /**
     * Starts building the dust's quads for a frame, once the last builds are done; none if there is no dust
     *
     * @param motes whether the motes' grains are built too, or only the puffs (the GPU makes the grains, {@link GpuMotes})
     */
    public void start(@Nonnull final PrecipitationField field, @Nonnull final DropRenderer.View view,
            final float partialTick, final boolean motes) {
        this.await();
        if (field.dustCount() == 0)
            return;
        this.field = field;
        this.view = view;
        this.partialTick = partialTick;
        this.motes = motes;
        // Without the motes, the puffs alone: the first part's
        final int parts = motes ? PARTS : 1;
        for (int i = 0; i < parts; i++) {
            final Part part = this.parts[i];
            final int share = i;
            part.stopped.set(false);
            part.build = CompletableFuture.runAsync(() -> {
                final long began = System.nanoTime();
                build(field, part.dust, part.motes, view, partialTick, share, motes, part.stopped::get);
                part.nanos = System.nanoTime() - began;
            }, BUILDERS);
        }
    }

    /**
     * Builds a part: the puffs if it is the first, then its share of the motes, unless {@code stop} says to stop first
     */
    private static void build(@Nonnull final PrecipitationField field, @Nonnull final DropRenderer.Quads dust,
            @Nonnull final DropRenderer.Quads motes, @Nonnull final DropRenderer.View view, final float partialTick,
            final int share, final boolean withMotes, @Nonnull final BooleanSupplier stop) {
        if (share == 0)
            DropRenderer.buildDust(field, dust, view, partialTick);
        else
            dust.begin(0);
        if (stop.getAsBoolean())
            return;
        if (withMotes)
            DropRenderer.buildMotes(field, motes, view, partialTick, share, PARTS, stop);
        else
            motes.begin(0);
    }

    /**
     * Stops the builds under way, if any, waits them out and forgets them: before anything changes what they read, when
     * no frame will take them. A failure in one is thrown here, for the caller's fail-safe.
     */
    public void await() {
        this.field = null;
        this.view = null;
        for (final Part part : this.parts)
            part.stopped.set(true);
        RuntimeException failed = null;
        for (final Part part : this.parts) {
            final CompletableFuture<Void> running = part.build;
            part.build = null;
            if (running != null) {
                try {
                    running.join();
                } catch (final RuntimeException e) {
                    failed = e;
                }
            }
        }
        if (failed != null)
            throw failed;
    }

    /**
     * Waits out the builds under way, if any, and forgets them, a failure set aside: for tidying up after one
     */
    public void awaitQuietly() {
        try {
            this.await();
        } catch (final RuntimeException e) {
            // Already reported, or about to be by what is tidying up
        }
    }

    /**
     * Lets go of the room each part's buffers grew to, once the builds under way are done: grown again by the next
     * build that needs it
     */
    public void release() {
        this.awaitQuietly();
        for (final Part part : this.parts) {
            part.dust.release();
            part.motes.release();
            part.dustHere.release();
            part.motesHere.release();
        }
    }

    /**
     * Makes this frame's quads ready to draw: each part from its thread where that was built for this field, camera
     * and partial tick and is done within {@link #WAIT_NANOS} of the first wait, otherwise built here. Then
     * {@link #dust} and {@link #motes} hold them, until the next call.
     *
     * @param motes whether the motes' grains are wanted too, or only the puffs
     */
    public void prepare(@Nonnull final PrecipitationField field, @Nonnull final DropRenderer.View view,
            final float partialTick, final boolean motes) {
        final boolean ours = field == this.field && partialTick == this.partialTick && this.view != null
                && this.view.sameCamera(view) && motes == this.motes;
        final long deadline = System.nanoTime() + WAIT_NANOS;
        long slowest = -1;
        for (int i = 0; i < PARTS; i++) {
            final Part part = this.parts[i];
            if (!motes && i > 0) {
                // Only the first part holds the puffs
                part.dustHere.begin(0);
                part.motesHere.begin(0);
                part.drawnDust = part.dustHere;
                part.drawnMotes = part.motesHere;
            } else if (ours && finished(part, deadline)) {
                part.drawnDust = part.dust;
                part.drawnMotes = part.motes;
                slowest = Math.max(slowest, part.nanos);
            } else {
                // Its thread's build, if still going, is no longer wanted
                part.stopped.set(true);
                build(field, part.dustHere, part.motesHere, view, partialTick, i, motes, DropRenderer.NEVER);
                part.drawnDust = part.dustHere;
                part.drawnMotes = part.motesHere;
                this.builtHere++;
            }
        }
        this.buildNanos = slowest;
    }

    private static boolean finished(@Nonnull final Part part, final long deadline) {
        final CompletableFuture<Void> running = part.build;
        if (running == null)
            return false;
        try {
            running.get(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            return true;
        } catch (final TimeoutException e) {
            return false;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (final ExecutionException e) {
            part.build = null;
            throw new IllegalStateException("Building the dust's quads failed", e.getCause());
        }
    }

    /**
     * Whether a part's thread was told to stop its build (for tests)
     */
    boolean isStopped(final int part) {
        return this.parts[part].stopped.get();
    }

    /**
     * The puffs ready to draw, once {@link #prepare}d
     */
    @Nonnull
    public DropRenderer.Quads dust() {
        return this.parts[0].drawnDust;
    }

    /**
     * A share of the motes' grains ready to draw, once {@link #prepare}d: 0 to {@link #PARTS}, less one
     */
    @Nonnull
    public DropRenderer.Quads motes(final int part) {
        return this.parts[part].drawnMotes;
    }

    /**
     * How long the slowest part taken from its thread last took there, in nanoseconds; -1 if none was
     */
    public long buildNanos() {
        return this.buildNanos;
    }

    /**
     * Parts built on the render thread so far, as they weren't ready or weren't for the frame drawn
     */
    public int builtHere() {
        return this.builtHere;
    }

    /**
     * Grains left out of the motes drawn last for being under half a pixel
     */
    public int skippedGrains() {
        int skipped = 0;
        for (final Part part : this.parts)
            skipped += DropRenderer.skippedGrains(part.drawnMotes);
        return skipped;
    }
}
