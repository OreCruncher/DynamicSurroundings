// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/SourceAcoustics.java @ 3ed39dce7c

package org.orecruncher.dsurround.runtime.audio;

import java.util.Arrays;
import java.util.concurrent.atomic.LongAdder;

import javax.annotation.Nonnull;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.lib.block.ChunkCachingView;
import org.orecruncher.dsurround.lib.block.RayWalk;
import org.orecruncher.dsurround.profiling.BlockQuerySamples;
import org.orecruncher.dsurround.profiling.SoundSamples;
import org.orecruncher.dsurround.runtime.audio.effects.SourcePropertyFloat;

/**
 * Calculates the occlusion, reverb and air absorption filters for one playing sound.
 * <p>
 * The expensive part is ray tracing: rays cast around the sound and bounced off surfaces for reverb, and one cast
 * towards the player for occlusion. Its results are reused while the sound and the player stay in the same blocks
 * and the world hasn't changed (see {@link TraceCache}), and taken from another sound traced in the same block
 * under the same conditions (see {@link SharedTraces}); the cheap per-update factors (weather, being under water,
 * dampened hearing) are applied every time.
 */
public final class SourceAcoustics {

    /**
     * How much rain and snow absorb sound passing through them.
     */
    private static final float RAIN_AIR_ABSORPTION_FACTOR = 2F;
    private static final float SNOW_AIR_ABSORPTION_FACTOR = 5F;

    /**
     * Maximum number of segments to check when ray tracing for occlusion.
     */
    private static final int OCCLUSION_SEGMENTS = 5;
    /**
     * The golden angle, spacing the reverb rays' longitudes (26.x's MathStuff.ANGLE)
     */
    private static final double ANGLE = (0.5D + Math.sqrt(5) / 2D) * Math.PI * 2D;
    /**
     * Number of rays to project when doing reverb calculations.
     */
    private static final int REVERB_RAYS = ModOptions.enhancedSounds.reverbRays;
    /**
     * Number of bounces a sound wave will make when projecting.
     */
    private static final int REVERB_RAY_BOUNCES = ModOptions.enhancedSounds.reverbBounces;
    /**
     * Maximum distance to trace a reverb ray segment before stopping.
     */
    private static final float MAX_REVERB_DISTANCE = ModOptions.enhancedSounds.reverbRayTraceDistance;
    /**
     * Reciprocal of the total number of rays cast.
     */
    private static final float RECIP_TOTAL_RAYS = 1F / (REVERB_RAYS * REVERB_RAY_BOUNCES);
    /**
     * Sound reflection energy coefficient
     */
    private static final float ENERGY_COEFF = 0.75F * 0.25F * RECIP_TOTAL_RAYS;
    /**
     * Sound reflection energy constant
     */
    private static final float ENERGY_CONST = 0.25F * 0.25F * RECIP_TOTAL_RAYS;
    /**
     * Normals for the direction of each of the rays to be cast.
     */
    private static final Vec3d[] REVERB_RAY_NORMALS = new Vec3d[REVERB_RAYS];
    /**
     * Precalculated vectors to determine end targets relative to an origin.
     */
    private static final Vec3d[] REVERB_RAY_PROJECTED = new Vec3d[REVERB_RAYS];
    /**
     * Precalculated direction surface normals as Vec3 instead of Vec3i
     */
    private static final Vec3d[] SURFACE_DIRECTION_NORMALS = new Vec3d[EnumFacing.values().length];

    static {

        // Would have been cool to have a direction vec as a 3d as well as 3i.
        for (final EnumFacing d : EnumFacing.values()) {
            SURFACE_DIRECTION_NORMALS[d.ordinal()] = new Vec3d(d.getDirectionVec());
        }

        // Pre-calculate the known vectors that will be projected off a sound source when casting about to establish
        // reverb effects.
        for (int i = 0; i < REVERB_RAYS; i++) {
            final double longitude = ANGLE * i;
            final double latitude = Math.asin(((double) i / REVERB_RAYS) * 2.0D - 1.0D);

            REVERB_RAY_NORMALS[i] = new Vec3d(
                    Math.cos(latitude) * Math.cos(longitude),
                    Math.cos(latitude) * Math.sin(longitude),
                    Math.sin(latitude)
            ).normalize();

            REVERB_RAY_PROJECTED[i] = REVERB_RAY_NORMALS[i].scale(MAX_REVERB_DISTANCE);
        }

    }

    /**
     * How many recent results each thread keeps for other sounds to share.
     */
    private static final int SHARED_TRACES = 32;

    /**
     * The ray trace contexts for the current thread. Calculations run on the worker pool, and a sound's first one on
     * paulscode's command thread, so each thread keeps its own rather than creating them for every trace.
     */
    private static final ThreadLocal<TraceContexts> TRACE_CONTEXTS = ThreadLocal.withInitial(TraceContexts::new);

    /**
     * Loads what a sound's first calculation would, and makes the calling thread's trace contexts: called as the sound
     * system starts, on paulscode's command thread, where a sound's start waits for its calculation. The first sound
     * of a session otherwise loaded these classes there, each passed through every class transformer as it loads (in a
     * player's game too, under LaunchWrapper). A class literal loads its class without running its static setup.
     *
     * @return how many classes were named
     */
    static int preload() {
        TRACE_CONTEXTS.get();
        final Class<?>[] used = {SoundGeometry.class, AcousticFilters.class, AcousticFilters.Result.class,
                TraceResult.class, TraceCache.class, Submersion.class, WorldChangeTracker.class, RayWalk.class,
                RayWalk.Counts.class};
        return used.length;
    }

    /**
     * A thread's trace contexts: its own view of the blocks, which keeps the chunk its last read was in. Attached to
     * the world only while tracing; a view kept by a pool thread would otherwise keep the last world loaded after
     * leaving it. 26.x keeps a clip context per block shape type and an iterator for the occlusion: here the view
     * traces (see ChunkCachingView.clip) and the occlusion walks its hits itself.
     */
    private static final class TraceContexts {
        final ChunkCachingView blocks = new ChunkCachingView();
        // Results this thread traced recently, for other sounds in the same blocks
        final SharedTraces shared = new SharedTraces(SHARED_TRACES, AcousticFilters.CHANNELS, REVERB_RAY_BOUNCES);
    }

    // Calculations that traced, and ones that took another sound's result instead, since last taken (diagnostics)
    private static final LongAdder TRACED = new LongAdder();
    private static final LongAdder SHARED = new LongAdder();

    private final SourceContext source;

    // Ray traced results, reused while the cache says nothing relevant has changed
    private final TraceCache cache = new TraceCache();
    private final TraceResult traced = new TraceResult(AcousticFilters.CHANNELS, REVERB_RAY_BOUNCES);

    public SourceAcoustics(final SourceContext source) {
        this.source = source;
    }

    /**
     * How many calculations traced since the last call, for diagnostics.
     */
    static int takeTracedCount() {
        return (int) TRACED.sumThenReset();
    }

    /**
     * How many calculations took another sound's result since the last call, for diagnostics.
     */
    static int takeSharedCount() {
        return (int) SHARED.sumThenReset();
    }

    public void calculate(final @Nonnull WorldContext ctx) {

        if (ctx.isNotValid()
                || !this.source.isEnabled()
                || !this.source.inRange(ctx.playerEyePosition)
                || this.source.getPosition().equals(Vec3d.ZERO)) {
            this.cache.invalidate();
            this.clearSettings();
            if (SoundSamples.isRecording())
                SoundSamples.skipped();
            return;
        }

        // Read before tracing, so a change while tracing makes the next calculation trace again
        final long generation = WorldChangeTracker.generation();
        final long soundBlock = new BlockPos(this.source.getPosition()).toLong();
        final long eyeBlock = new BlockPos(ctx.playerEyePosition).toLong();

        if (!this.cache.matches(ctx.world, soundBlock, eyeBlock, generation)) {
            final TraceContexts traces = TRACE_CONTEXTS.get();
            final boolean occlusion = !skipOcclusion(this.source.getCategory());
            if (traces.shared.find(ctx.world, soundBlock, eyeBlock, generation, occlusion, this.traced)) {
                SHARED.increment();
                if (SoundSamples.isRecording())
                    SoundSamples.shared();
            } else {
                TRACED.increment();
                final boolean timed = SoundSamples.isRecording();
                final boolean counted = BlockQuerySamples.isRecording();
                final var rayCounts = traces.blocks.rayCounts();
                final long raysBefore = rayCounts.rays();
                final long blocksBefore = rayCounts.blocks();
                final long began = timed || counted ? System.nanoTime() : 0;
                traces.blocks.attach(ctx.world);
                try {
                    // Need to offset sound toward player if it is in a solid block or fluid
                    this.traced.soundPos = SoundGeometry.offsetPositionIfNeeded(traces.blocks, this.source.getPosition(), ctx.playerEyePosition);
                    this.traced.occlusion = occlusion ? this.calculateOcclusion(traces.blocks, this.traced.soundPos, ctx.playerEyePosition) : 0F;
                    this.traceReverb(ctx, traces.blocks, this.traced.soundPos);
                } finally {
                    traces.blocks.detach();
                }
                if (timed || counted) {
                    final long elapsed = System.nanoTime() - began;
                    if (timed)
                        SoundSamples.traced(elapsed);
                    if (counted)
                        BlockQuerySamples.traced(elapsed, rayCounts.rays() - raysBefore, rayCounts.blocks() - blocksBefore);
                }
                traces.shared.store(ctx.world, soundBlock, eyeBlock, generation, occlusion, this.traced);
            }
            this.cache.update(ctx.world, soundBlock, eyeBlock, generation);
        } else if (SoundSamples.isRecording()) {
            SoundSamples.reused();
        }

        final float airAbsorptionFactor = calculateWeatherAbsorption(ctx);
        final AcousticFilters.Result filters = AcousticFilters.compute(
                this.traced.occlusion,
                this.traced.sendGains,
                AcousticFilters.channelRatios(this.traced.bounceTotals, REVERB_RAYS),
                AcousticFilters.sharedAirspace(this.traced.sharedAirspace, this.traced.airspaceChecks),
                ctx.submersion);

        this.apply(filters, airAbsorptionFactor);
    }

    /**
     * Casts rays around the sound, bouncing them off what they hit, and accumulates the reflected energy per reverb
     * channel, the reflectivity per bounce, and how often a reflection point can see the player (shared airspace).
     * <p>
     * Shared airspace is checked from every reflection, or with {@code simplifiedSharedAirspace} only from each
     * ray's last one (up to a quarter as many rays with 4 bounces).
     */
    private void traceReverb(final WorldContext ctx, final ChunkCachingView blocks, final Vec3d soundPos) {
        final float[] sendGains = this.traced.sendGains;
        final float[] bounceTotals = this.traced.bounceTotals;
        Arrays.fill(sendGains, 0F);
        Arrays.fill(bounceTotals, 0F);
        float sharedAirspace = 0F;
        final boolean checkLastReflectionOnly = ModOptions.enhancedSounds.simplifiedSharedAirspace;


        for (int i = 0; i < REVERB_RAYS; i++) {

            Vec3d origin = soundPos;
            Vec3d target = origin.add(REVERB_RAY_PROJECTED[i]);

            RayTraceResult rayHit = blocks.clip(origin, target);

            if (isMiss(rayHit))
                continue;

            // Additional bounces
            BlockPos lastHitBlock = rayHit.getBlockPos();
            Vec3d lastHitPos = rayHit.hitVec;
            Vec3d lastHitNormal = surfaceNormal(rayHit.sideHit);
            Vec3d lastRayDir = REVERB_RAY_NORMALS[i];

            double totalRayDistance = origin.distanceTo(rayHit.hitVec);

            // Secondary ray bounces
            for (int j = 0; j < REVERB_RAY_BOUNCES; j++) {

                final float blockReflectivity = getReflectivity(blocks.getBlockState(lastHitBlock));
                final float energyTowardsPlayer = blockReflectivity * ENERGY_COEFF + ENERGY_CONST;

                final Vec3d newRayDir = reflection(lastRayDir, lastHitNormal);
                origin = addScaled(lastHitPos, newRayDir, 0.01F);
                target = addScaled(origin, newRayDir, MAX_REVERB_DISTANCE);

                rayHit = blocks.clip(origin, target);
                final boolean missed = isMiss(rayHit);

                if (missed) {
                    totalRayDistance += lastHitPos.distanceTo(ctx.playerEyePosition);
                } else {
                    bounceTotals[j] += blockReflectivity;
                    totalRayDistance += lastHitPos.distanceTo(rayHit.hitVec);

                    lastHitPos = rayHit.hitVec;
                    lastHitNormal = surfaceNormal(rayHit.sideHit);
                    lastRayDir = newRayDir;
                    lastHitBlock = rayHit.getBlockPos();

                    // Cast a ray back at the player.  If it is a miss there is a path back from the reflection
                    // point to the player meaning they share the same airspace.
                    if (!checkLastReflectionOnly && canReachPlayer(blocks, lastHitPos, lastHitNormal, ctx.playerEyePosition)) {
                        sharedAirspace += 1.0F;
                    }
                }

                assert totalRayDistance >= 0;
                final float reflectionDelay = (float) totalRayDistance * 0.12F * blockReflectivity;

                // Spread the energy over the channels by delay: channel n peaks at a delay of n
                final float cross0 = 1.0F - AcousticFilters.clamp1(Math.abs(reflectionDelay - 0.0F));
                final float cross1 = 1.0F - AcousticFilters.clamp1(Math.abs(reflectionDelay - 1.0F));
                final float cross2 = 1.0F - AcousticFilters.clamp1(Math.abs(reflectionDelay - 2.0F));
                final float cross3 = AcousticFilters.clamp1(reflectionDelay - 2.0F);

                sendGains[0] += cross0 * energyTowardsPlayer * 6.4F;
                sendGains[1] += cross1 * energyTowardsPlayer * 12.8F;
                sendGains[2] += cross2 * energyTowardsPlayer * 12.8F;
                sendGains[3] += cross3 * energyTowardsPlayer * 12.8F;

                // Nowhere to bounce off of, stop bouncing!
                if (missed) {
                    break;
                }
            }

            // Simplified: one check per ray, from the last surface it reflected off
            if (checkLastReflectionOnly && canReachPlayer(blocks, lastHitPos, lastHitNormal, ctx.playerEyePosition)) {
                sharedAirspace += 1.0F;
            }
        }

        this.traced.sharedAirspace = sharedAirspace;
        this.traced.airspaceChecks = checkLastReflectionOnly ? REVERB_RAYS : REVERB_RAYS * REVERB_RAY_BOUNCES;
    }

    /**
     * Whether a straight path leads from a reflection point (just off the surface) to the player.
     */
    private static boolean canReachPlayer(final ChunkCachingView blocks, final Vec3d hitPos, final Vec3d hitNormal, final Vec3d playerEye) {
        final Vec3d start = addScaled(hitPos, hitNormal, 0.01F);
        return isMiss(blocks.clip(start, playerEye));
    }

    private void apply(final AcousticFilters.Result filters, final float airAbsorptionFactor) {
        synchronized (this.source.sync()) {
            for (int c = 0; c < AcousticFilters.CHANNELS; c++)
                this.source.getReverb(c).set(filters.sendGain()[c], filters.sendCutoff()[c]);
            this.source.getDirect().set(filters.directGain(), filters.directCutoff());

            final SourcePropertyFloat airAbsorb = this.source.getAirAbsorb();
            airAbsorb.setValue(airAbsorptionFactor);
            airAbsorb.setProcess(true);
        }
    }

    private void clearSettings() {
        synchronized (this.source.sync()) {
            for (int c = 0; c < AcousticFilters.CHANNELS; c++)
                this.source.getReverb(c).disable();
            this.source.getDirect().disable();
            this.source.getAirAbsorb().setProcess(false);
        }
    }

    /**
     * The occlusion between the sound and the player: each block the line passes through, by the distance it travels
     * in it, up to {@link #OCCLUSION_SEGMENTS} of them. The walk is 26.x's ReusableRaycastIterator's: after each hit the
     * line goes on from a block further along it, so a block crossed for longer than that (on a diagonal) is met again
     * from inside; it stops at the block holding the end, or once the next start would be past it.
     */
    private float calculateOcclusion(final ChunkCachingView blocks, final Vec3d origin, final Vec3d target) {

        float factor = 0F;

        final Vec3d ray = target.subtract(origin);
        final Vec3d normal = ray.normalize();
        final BlockPos targetBlock = new BlockPos(target);
        int stepsRemaining = (int) Math.ceil(ray.lengthVector()) + 2;

        Vec3d lastHit = origin;
        IBlockState lastState = blocks.getBlockState(new BlockPos(lastHit));
        RayTraceResult result = blocks.clip(origin, target);
        for (int i = 0; i < OCCLUSION_SEGMENTS && result != null; i++) {
            final float occlusion = getOcclusion(lastState);
            final double distance = lastHit.distanceTo(result.hitVec);
            // Occlusion is scaled by the distance traveled through the block.
            factor += (float) (occlusion * distance);
            lastHit = result.hitVec;
            lastState = blocks.getBlockState(result.getBlockPos());

            // The next hit along, if any
            if (result.getBlockPos().equals(targetBlock) || --stepsRemaining <= 0)
                break;
            final Vec3d nextStart = result.hitVec.add(normal);
            // At or past the end: a trace from there would go backwards
            if (target.subtract(nextStart).dotProduct(normal) <= 0)
                break;
            result = blocks.clip(nextStart, target);
        }

        return factor;
    }

    /**
     * How much rain or snow between the sound and the player absorbs it. 26.x asks what falls at the sound, halfway
     * and at the player; here what falls where the player is stands for all three (see {@link WorldContext}).
     */
    private static float calculateWeatherAbsorption(final WorldContext ctx) {
        if (!ctx.isPrecipitating)
            return 1F;

        // Calculate the impact of weather on dampening
        float factor = calcFactor(ctx.precipitation, 0.25F);
        factor += calcFactor(ctx.precipitation, 0.5F);
        factor += calcFactor(ctx.precipitation, 0.25F);
        // From clear air (1) toward the weather's own as it strengthens. Scaling the weather's factor itself (26.x's,
        // too) put light rain, and any weather in a dry biome, below clear air: sounds carried their treble further
        // as a shower began than on a clear day
        return 1F + (factor - 1F) * ctx.precipitationStrength;
    }

    private static float getReflectivity(IBlockState state) {
        return BlockAcoustics.reflectivity(state);
    }

    private static float getOcclusion(IBlockState state) {
        return BlockAcoustics.occlusion(state);
    }

    private static Vec3d surfaceNormal(final EnumFacing d) {
        return SURFACE_DIRECTION_NORMALS[d.ordinal()];
    }

    private static float calcFactor(final PrecipitationType type, final float base) {
        // Dust is 1.12.2's own; it is taken as dry air
        if (type == PrecipitationType.SNOW)
            return base * SNOW_AIR_ABSORPTION_FACTOR;
        if (type == PrecipitationType.RAIN)
            return base * RAIN_AIR_ABSORPTION_FACTOR;
        return base;
    }

    private static boolean isMiss(final RayTraceResult result) {
        return result == null;
    }

    private static boolean skipOcclusion(SoundCategory category) {
        return !ModOptions.enhancedSounds.enableOcclusionProcessing
                || category == SoundCategory.MASTER
                || category == SoundCategory.MUSIC;
    }

    /**
     * A vector reflected off a surface (26.x's MathStuff.reflection)
     */
    private static Vec3d reflection(final Vec3d vector, final Vec3d surfaceNormal) {
        final double dot2 = vector.dotProduct(surfaceNormal) * 2;
        final double x = vector.x - dot2 * surfaceNormal.x;
        final double y = vector.y - dot2 * surfaceNormal.y;
        final double z = vector.z - dot2 * surfaceNormal.z;
        return new Vec3d(x, y, z);
    }

    /**
     * base + addend * scale (26.x's MathStuff.addScaled)
     */
    private static Vec3d addScaled(final Vec3d base, final Vec3d addend, final double scale) {
        return base.addVector(addend.x * scale, addend.y * scale, addend.z * scale);
    }

}
