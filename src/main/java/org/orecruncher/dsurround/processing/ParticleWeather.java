// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/PrecipitationHandler.java @ 14cc018a28
// 26.x not taken: 14cc018a its MeshDraws are newer Minecraft's: the Quads' grown buffers are let go through IdleRelease here (releaseQuads)
// 26.x not taken: fca3d872 rain and snow are built on the render thread (2ba736fe38); the dust's quads in shares on DustQuads' threads


// 26.x not taken: 2ba736fe38 building the rain and snow's quads off the render thread ahead of the frame: with the GPU drops (the default) they are 0.04-0.08 ms a frame on the render thread, not worth the threading (2026-12-04); the dust's are (DustQuads, from beforeFrame)
// 26.x not taken: 238543d7e1 the rain and snow's quads' own thread (above); the drops' step has its own, and the dust's quads theirs
// 26.x not taken: 2874e3ddf1 the camera for the quads' thread (above)
// 26.x not taken: c959c1cc47 flecks and streaks on the GPU: 0.03-0.06 ms of CPU in snow after the culling, not worth a buffer and shader of their own (2026-12-04)
// 26.x not taken: aa0cd52f73 GPU dust, flecks and streaks aren't here; light is packed whole and columns are asked again as the ground changes already, and the drops' one buffer is reused across worlds
// 26.x not taken: d4e4bbe6c4 puffs of dust are built on the CPU each frame, drawn soft with MistPuffs' shader; motes are made on the GPU where it has OpenGL 3's instancing (GpuMotes), otherwise built on the CPU
// 26.x not taken: 6f9c6e1c96 no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: de723b88da newer Minecraft's rendering API; drawn from RenderWeather
// 26.x not taken: 06f925dd43 Fabulous graphics' weather target is newer Minecraft's

package org.orecruncher.dsurround.processing;

import org.lwjgl.BufferUtils;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.effects.ViewSides;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.DustStyle;
import org.orecruncher.dsurround.effects.IdleRelease;
import org.orecruncher.dsurround.client.fx.ParticleCollections;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.particles.VortexPuff;
import org.orecruncher.dsurround.client.renderer.weather.RenderWeather;
import org.orecruncher.dsurround.effects.precipitation.DampSpots;
import org.orecruncher.dsurround.effects.precipitation.DropRenderer;
import org.orecruncher.dsurround.effects.precipitation.DropScales;
import org.orecruncher.dsurround.effects.precipitation.DustQuads;
import org.orecruncher.dsurround.effects.precipitation.GpuDrops;
import org.orecruncher.dsurround.effects.precipitation.GpuMotes;
import org.orecruncher.dsurround.effects.precipitation.Landings;
import org.orecruncher.dsurround.effects.precipitation.PrecipitationField;
import org.orecruncher.dsurround.effects.precipitation.RainColor;
import org.orecruncher.dsurround.effects.precipitation.SnowFlecks;
import org.orecruncher.dsurround.effects.precipitation.Snowflakes;
import org.orecruncher.dsurround.effects.precipitation.WindowRain;
import org.orecruncher.dsurround.effects.precipitation.WorldColumns;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.BlockTags;
import org.orecruncher.dsurround.runtime.weather.WindService;
import org.orecruncher.lib.gfx.ParticleHelper;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Particle weather: rain and snow drawn as single drops and flakes around the player, in place of vanilla's sheets,
 * ported from the 26.x line ({@link PrecipitationField} and {@link DropRenderer}), blown by the scene's wind
 * ({@link WindService}). Where snow lands it leaves flecks that melt away, on the ground and, blown by the wind,
 * on the sides of walls and trees ({@link Landings}, {@link SnowFlecks}); where rain soaks into soft ground it
 * leaves damp spots that dry ({@link DampSpots}), and elsewhere splashes, ripples or smokes; rain blown against a
 * window runs down it ({@link WindowRain}). The storm splash renderer then only places the rain's sounds. A dust
 * storm's dust is blown along the ground as large faint puffs, drawn soft, or as motes, fine grains filling the air
 * (the Dust Style option), in place of the dust sheets. Off under an OptiFine shader pack, which draws the weather its
 * own way.
 * <p>
 * Run from the weather renderer, so it only runs where the mod draws the weather: the drops are ticked by the first
 * frame of each client tick (the renderer's tick count), then drawn every frame: uploaded once a tick for the GPU to
 * make their quads ({@link GpuDrops}), or, without shaders, built on the CPU each frame ({@link DropRenderer}). The
 * render thread only.
 */
@SideOnly(Side.CLIENT)
public final class ParticleWeather {

    /**
     * Drops at a storm's full strength, at the field's default range ({@link PrecipitationField#DEFAULT_RADIUS}). A
     * field at another range holds as many for its area, so the drops are as dense at any range.
     */
    static final int MAX_DROPS = 6000;
    /**
     * Snow flecks at once, at the default range; as many more for the area at a wider one. Snow lands far more slowly
     * than rain, and the flecks melt in a few seconds.
     */
    static final int MAX_SNOW_FLECKS = 1024;
    /**
     * Damp spots at once, at the default range; as many more for the area at a wider one. They last a few seconds, so
     * this is a few seconds of a heavy rain's landings on soft ground.
     */
    static final int MAX_DAMP_SPOTS = 2048;
    private static final ResourceLocation DAMP_SPOT_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
            "textures/particles/damp_spot.png");
    // Where a rain drop blown in meets a window: it runs down the glass
    private static final Landings.WindowHit WINDOWS = WindowRain::blownIntoWindow;
    // What a rain drop makes where it lands: the motes and particles the storm splash renderer made, at the heights it
    // made them (a splash a little over the surface; a ripple, a ring, on it)
    private static final Landings.Splashes SPLASHES = new Landings.Splashes() {
        @Override
        public void splash(final double x, final double surfaceY, final double z) {
            ParticleCollections.addRainSplash(Minecraft.getMinecraft().world, x, surfaceY + 0.1D, z);
        }

        @Override
        public void ripple(final double x, final double surfaceY, final double z) {
            if (!FeatureConflict.RAIN_RIPPLES.isBlocked())
                ParticleCollections.addWaterRipple(Minecraft.getMinecraft().world, x, surfaceY, z);
        }

        @Override
        public void smoke(final double x, final double surfaceY, final double z) {
            ParticleHelper.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, surfaceY + 0.1D, z);
        }

        @Override
        public void lava(final double x, final double surfaceY, final double z) {
            ParticleHelper.spawnParticle(EnumParticleTypes.LAVA, x, surfaceY + 0.1D, z);
        }
    };

    // The drops' ticks run here, while frames are drawn: started each tick and finished at the next (see
    // PrecipitationField.start), as the 26.x line's; one thread, so a step never overlaps the next, and only it uses
    // its random numbers. On the client thread, the step was most of the field's 0.5-0.6 ms a tick.
    private static final Executor STEPPER = Executors.newSingleThreadExecutor(task -> {
        final Thread thread = new Thread(task, "Dynamic Surroundings Precipitation");
        thread.setDaemon(true);
        return thread;
    });

    private static final ParticleWeather INSTANCE = new ParticleWeather();

    // Made again, sized for its area, when the range option changes (fitRange), with the flecks and damp spots
    private PrecipitationField field = new PrecipitationField(MAX_DROPS);
    private final WorldColumns columns = new WorldColumns();
    private final Snowflakes snowflakes = new Snowflakes();
    private SnowFlecks flecks = new SnowFlecks(MAX_SNOW_FLECKS);
    private DampSpots dampSpots = new DampSpots(MAX_DAMP_SPOTS);
    private final Landings landings = new Landings(state -> RegistryManager.TAGS.is(BlockTags.RAIN_ABSORBING, state));
    // The step's own, used only on its thread
    private final IRandomizer stepRandom = Randomizer.create(System.nanoTime());
    private final DropRenderer.Quads fleckQuads = new DropRenderer.Quads();
    private final DropRenderer.Quads spotQuads = new DropRenderer.Quads();
    private final DropRenderer.Quads rain = new DropRenderer.Quads();
    private final DropRenderer.Quads snow = new DropRenderer.Quads();
    // The dust's quads built on a thread of their own, from early in the frame
    private final DustQuads dustQuads = new DustQuads();
    // The CPU-built quads' buffers, grown to the heaviest storm seen: let go once nothing has been drawn from them for
    // a while (the weather clear, particle weather off, the player gone) and as the session ends
    private final IdleRelease.Use quadsUse = IdleRelease.register(this::releaseQuads);
    private final GpuDrops gpu = new GpuDrops();
    private final GpuMotes gpuMotes = new GpuMotes();
    // The drops changed since the motes were last uploaded for the GPU
    private boolean motesDue = true;
    // Whether dust storms were on at the last tick
    private boolean dustStorms = ModOptions.fogOptions.allowDesertFog;
    // The drops changed since they were last uploaded for the GPU
    private boolean uploadDue;
    // The drops drawn packed, and their vertices made for the GPU, on the step's thread (see GpuDrops.prepare); waited
    // for before the upload. Queued ahead of the next step, so whatever waits for a step waits for this too.
    private CompletableFuture<Void> preparing;
    // The snowflakes the last frame drew with, for the vertices made ahead
    private List<Snowflakes.Flake> drawnFlakes;
    private int drawnLargest;
    private World world;
    private int lastTick = Integer.MIN_VALUE;

    // The step, the landings (a mod's block asked for its collision box) and the drawing: one that throws turns the
    // particle weather off, and the sheets take its place, instead of ending the game every frame
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Particle weather failed; the weather is drawn as sheets until the game restarts");

    private ParticleWeather() {
    }

    /**
     * Whether particle weather draws now, in place of the sheets of rain, snow and dust: turned on, and no shader pack
     */
    public static boolean isActive() {
        return ModOptions.weatherOptions.precipitation.enableParticlePrecipitation && !ShaderPacks.inUse()
                && !SAFE.isFailed();
    }

    /**
     * Resources have loaded again: the snowflakes are looked up afresh
     */
    public static void reload() {
        INSTANCE.snowflakes.reload();
    }

    /**
     * The snowflakes found in the game's snow texture, for others drawing snow as the particle weather does (a
     * snowspout's)
     */
    public static Snowflakes snowflakes() {
        return INSTANCE.snowflakes;
    }

    /**
     * Ticks the drops if a client tick has gone by since the last frame, and draws them. Called at the end of the
     * world's drawing, after the translucent blocks (see RenderWeather.onRenderWorldLast)
     *
     * @param tick      the renderer's tick count, which goes up once a client tick
     * @param rainLevel how strong the storm is, 0 to 1
     * @param frame     something new each frame and the same through it, for the depth copy the soft dust shares with
     *                  the other effects drawn then (see SceneDepth)
     */
    public static void render(@Nonnull final EntityRenderer renderer, @Nonnull final World world,
            @Nonnull final Entity camera, final int tick, final float rainLevel, final float partialTicks,
            @Nonnull final Object frame) {
        try {
            INSTANCE.tickIfDue(world, camera, tick, rainLevel);
            if (INSTANCE.field.count() > 0 || INSTANCE.flecks.count() > 0 || INSTANCE.dampSpots.count() > 0)
                INSTANCE.quadsUse.used();
            // Under the drops: the ground they darken
            if (INSTANCE.dampSpots.count() > 0)
                RenderWeather.DAMP_SPOTS_TIMER.time(() -> INSTANCE.drawSpots(partialTicks), INSTANCE.dampSpots::count);
            final boolean onGpu = ModOptions.weatherOptions.precipitation.gpuDrops && INSTANCE.gpu.isAvailable();
            final RenderTimer timer = onGpu ? RenderWeather.GPU_DROPS_TIMER : RenderWeather.DROPS_TIMER;
            timer.time(() -> INSTANCE.draw(renderer, partialTicks), () -> INSTANCE.dropsDrawn);
            if (INSTANCE.field.dustCount() > 0)
                RenderWeather.DUST_TIMER.time(() -> INSTANCE.drawDust(renderer, partialTicks, frame), () -> INSTANCE.dustDrawn);
        } catch (final Throwable t) {
            SAFE.failed(t, () -> INSTANCE.tidyAfterFailure(renderer));
        }
    }

    /**
     * Early in the world pass, once the frame's camera is set: ticks the drops if a client tick has gone by, and starts
     * building the dust's quads on their own thread for this frame, to be drawn with the weather ({@link #render}, which
     * then finds the drops ticked)
     */
    public static void beforeFrame(@Nonnull final EntityRenderer renderer, @Nonnull final World world,
            @Nonnull final Entity camera, final int tick, final float rainLevel, final float partialTicks) {
        try {
            INSTANCE.tickIfDue(world, camera, tick, rainLevel);
            if (INSTANCE.field.dustCount() > 0)
                INSTANCE.dustQuads.start(INSTANCE.field, view(Minecraft.getMinecraft(), partialTicks), partialTicks,
                        !INSTANCE.motesOnGpu());
        } catch (final Throwable t) {
            SAFE.failed(t, () -> INSTANCE.tidyAfterFailure(renderer));
        }
    }

    /**
     * Lets go of the room the CPU-built quads grew to, the dust's builds waited out first
     */
    private void releaseQuads() {
        this.dustQuads.release();
        this.fleckQuads.release();
        this.spotQuads.release();
        this.rain.release();
        this.snow.release();
    }

    /**
     * After a failure: the drops and what they left let go, and the drawing state the passes set put back
     */
    private void tidyAfterFailure(@Nonnull final EntityRenderer renderer) {
        this.dustQuads.awaitQuietly();
        // A failure after the step finished leaves no step queued behind the packing to wait for
        try {
            this.awaitPrepared();
        } catch (final RuntimeException ignored) {
            // It only packed
        }
        this.field.clear();
        this.flecks.clear();
        this.dampSpots.clear();
        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.disableBlend();
        GlStateManager.alphaFunc(516, 0.1F);
        renderer.disableLightmap();
    }

    private void tickIfDue(@Nonnull final World world, @Nonnull final Entity camera, final int tick,
            final float rainLevel) {
        if (world == this.world && tick == this.lastTick)
            return;
        // The dust's build reads the drops: done before they change
        this.dustQuads.await();
        if (world != this.world) {
            // The step under way, if any, waited out first
            this.field.clear();
            this.world = world;
            this.columns.setWorld(world);
            this.flecks.clear();
            this.dampSpots.clear();
            this.lastTick = Integer.MIN_VALUE;
        }
        if (tick == this.lastTick)
            return;
        RenderWeather.FIELD_TIMER.begin();
        try {
            tick(world, camera, tick, rainLevel);
        } finally {
            RenderWeather.FIELD_TIMER.end();
        }
    }

    private void tick(@Nonnull final World world, @Nonnull final Entity camera, final int tick, final float rainLevel) {
        // They melt and dry whether or not anything falls
        this.flecks.tick();
        this.dampSpots.tick();
        // Ticks missed (the game paused, or the weather not drawn): the columns found then may be out of date
        if (tick != this.lastTick + 1)
            this.field.idle();
        this.lastTick = tick;
        if (this.field.isIdle(rainLevel)) {
            this.field.idle();
            return;
        }
        if (this.fitRange(ModOptions.weatherOptions.precipitation.precipitationRange)) {
            this.uploadDue = true;
            this.motesDue = true;
        }
        // The drops' last tick, made while the frames since were drawn: its drops are drawn from now on, and its
        // landings land. The drops run a tick behind the world, which nobody sees.
        if (this.field.finish(this.columns)) {
            this.uploadDue = true;
            this.motesDue = true;
            this.prepare(camera);
        }
        // Dust storms switched on or off (Desert Fog): the columns can't see that change, so they are looked up again
        final boolean dustStorms = ModOptions.fogOptions.allowDesertFog;
        if (dustStorms != this.dustStorms) {
            this.dustStorms = dustStorms;
            this.field.weatherChanged();
        }
        final IRandomizer random = Randomizer.forThisThread();
        final int particles = Minecraft.getMinecraft().gameSettings.particleSetting;
        this.landings.land(world, this.field, this.flecks, this.dampSpots, SPLASHES, particles,
                ModOptions.weatherOptions.precipitation.enableSnowOnSides, WindowRain.isActive() ? WINDOWS : null, random);
        this.field.setDustMotes(ModOptions.weatherOptions.precipitation.dustStyle == DustStyle.MOTES);
        // Last: once started, the drops being stepped are the step's until the next tick
        this.field.start(this.columns, camera.posX, camera.posY + camera.getEyeHeight(), camera.posZ, rainLevel,
                density(ModOptions.weatherOptions.precipitation.precipitationDensity, particles), WindService.wind(),
                this.stepRandom, STEPPER);
    }

    // Waits for the vertices made ahead, if they are still being made
    private void awaitPrepared() {
        final CompletableFuture<Void> running = this.preparing;
        if (running == null)
            return;
        this.preparing = null;
        running.join();
    }

    /**
     * Queues the packing of the drops now drawn, and their vertices for the GPU when they are drawn there, on the step's
     * thread, ahead of the next step: the frame that uploads them then only hands them over
     */
    private void prepare(@Nonnull final Entity camera) {
        final PrecipitationField field = this.field;
        final double x = camera.posX, y = camera.posY + camera.getEyeHeight(), z = camera.posZ;
        final List<Snowflakes.Flake> flakes = this.drawnFlakes;
        final int largest = this.drawnLargest;
        final GpuDrops gpu = ModOptions.weatherOptions.precipitation.gpuDrops && flakes != null
                && this.gpu.isAvailable() ? this.gpu : null;
        this.preparing = CompletableFuture.runAsync(() -> {
            try {
                if (gpu != null)
                    gpu.prepare(field, x, y, z, flakes, largest);
                else
                    field.pack(x, y, z);
            } catch (final RuntimeException ignored) {
                // Done again on the render thread, where a failure turns the drawing off
            }
        }, STEPPER);
    }

    /**
     * Makes the field, the damp spots and the snow flecks again if the range they are drawn to has changed, sized for
     * its area. The drops and spots of the old ones go with them; the new field fills in a few ticks.
     *
     * @return whether they were made again
     */
    private boolean fitRange(final int range) {
        if (this.field.radius() == range)
            return false;
        // Its step under way is waited out and dropped
        this.field.clear();
        this.field = new PrecipitationField(capacityFor(range), range);
        this.dampSpots = new DampSpots(PrecipitationField.forArea(MAX_DAMP_SPOTS, range));
        this.flecks = new SnowFlecks(PrecipitationField.forArea(MAX_SNOW_FLECKS, range));
        return true;
    }

    /**
     * The drops a field holds at full strength to be as dense at the given range as at the default one: as many more
     * as its area is larger
     */
    static int capacityFor(final int range) {
        return PrecipitationField.forArea(MAX_DROPS, range);
    }

    /**
     * Lets go of a world as it unloads, with its drops
     */
    @SubscribeEvent
    public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
        if (event.getWorld() == INSTANCE.world) {
            INSTANCE.dustQuads.awaitQuietly();
            INSTANCE.field.clear();
            INSTANCE.world = null;
            INSTANCE.columns.setWorld(null);
            INSTANCE.flecks.clear();
            INSTANCE.dampSpots.clear();
        }
    }

    @SubscribeEvent
    public static void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        if (!isActive() || INSTANCE.world == null)
            return;
        event.add(CollectDiagnosticsEvent.Section.Systems, String.format(Locale.ROOT, "Particle weather: %d drops (%d puffs, %d motes), %d damp spots, %d snow flecks",
                INSTANCE.field.count(), INSTANCE.field.dustCount() - INSTANCE.field.moteCount(),
                INSTANCE.field.moteCount(), INSTANCE.dampSpots.count(), INSTANCE.flecks.count()));
        if (INSTANCE.field.dustCount() > 0) {
            final boolean motesOnGpu = INSTANCE.motesOnGpu();
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format(Locale.ROOT,
                    "Dust quads: %.2f ms on the slowest of %d threads, %d parts built on the render thread, %s",
                    INSTANCE.dustQuads.buildNanos() / 1_000_000D, motesOnGpu ? 1 : DustQuads.PARTS,
                    INSTANCE.dustQuads.builtHere(), motesOnGpu
                            ? String.format(Locale.ROOT, "%d motes made on the GPU", INSTANCE.gpuMotes.count())
                            : INSTANCE.dustQuads.skippedGrains() + " grains under half a pixel"));
        }
    }

    /**
     * The share of the drops a storm calls for that there are: the density option, lowered further by the Particles
     * video setting, as vanilla lowers its own particles (half at Decreased, a quarter at Minimal)
     *
     * @param densityPercent  the density option, 25 to 100
     * @param particleSetting the Particles setting: 0 All, 1 Decreased, 2 Minimal
     */
    static float density(final int densityPercent, final int particleSetting) {
        final float density = Mth.clamp(densityPercent / 100F, 0F, 1F);
        return particleSetting <= 0 ? density : particleSetting == 1 ? density / 2F : density / 4F;
    }

    /**
     * How big rain and snow are drawn, from the options
     */
    static DropScales scales() {
        return new DropScales(ModOptions.weatherOptions.precipitation.rainDropScale / 100F,
                ModOptions.weatherOptions.precipitation.snowflakeScale / 100F);
    }

    /**
     * Where the camera is and which way it faces, as the world is drawn
     */
    private static DropRenderer.View view(@Nonnull final Minecraft mc, final float partialTicks) {
        // The camera relative to the viewer's feet, as the world is drawn (its eye height, and in third person where it
        // was moved back to). The feet where the world places the viewer (RenderManager.viewerPosX, set later in the
        // frame than the dust's build starts), worked out the same way.
        final Entity viewer = mc.getRenderViewEntity();
        final Vec3d eye = ActiveRenderInfo.getCameraPosition();
        return new DropRenderer.View(viewer.lastTickPosX + (viewer.posX - viewer.lastTickPosX) * (double) partialTicks,
                viewer.lastTickPosY + (viewer.posY - viewer.lastTickPosY) * (double) partialTicks,
                viewer.lastTickPosZ + (viewer.posZ - viewer.lastTickPosZ) * (double) partialTicks,
                // As vanilla turns particles: left is (X, 0, Z), up is (YZ, XZ, XY)
                ActiveRenderInfo.getRotationX(), 0F, ActiveRenderInfo.getRotationZ(),
                ActiveRenderInfo.getRotationYZ(), ActiveRenderInfo.getRotationXZ(), ActiveRenderInfo.getRotationXY(),
                mc.gameSettings.thirdPersonView != 0 ? 4F : 0F, ViewSides.ofDrawing(), (float) eye.x, (float) eye.y,
                (float) eye.z, pixelSize(mc));
    }

    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    /**
     * How wide a pixel is, in blocks, a block from the camera, as the world is drawn: from the projection's vertical
     * scale (1 / tan of half the field of view) and the screen's height. 0 if it can't be told.
     */
    private static float pixelSize(@Nonnull final Minecraft mc) {
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        final float scale = PROJECTION.get(5);
        return scale > 0F && mc.displayHeight > 0 ? 2F / (scale * mc.displayHeight) : 0F;
    }

    /**
     * Draws the damp spots: each darkens the ground under it by its alpha (what is drawn there is scaled by one less
     * it), so its color plays no part, as the 26.x line's blend. Faded by the fog as they are built.
     */
    private void drawSpots(final float partialTicks) {
        final Minecraft mc = Minecraft.getMinecraft();
        final boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        DropRenderer.build(this.dampSpots, this.spotQuads, view(mc, partialTicks), partialTicks,
                fog ? GL11.glGetFloat(GL11.GL_FOG_START) : 0F, fog ? GL11.glGetFloat(GL11.GL_FOG_END) : 0F);
        if (this.spotQuads.count() == 0)
            return;
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.ONE);
        GlStateManager.alphaFunc(516, 0.003921569F);
        GlStateManager.depthMask(false);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        mc.getTextureManager().bindTexture(DAMP_SPOT_TEXTURE);
        this.spotQuads.draw();
        GlStateManager.depthMask(true);
        GlStateManager.alphaFunc(516, 0.1F);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
    }

    /**
     * The drops and flakes in the field, for the weather's timer to count
     */
    public static int drops() {
        return INSTANCE.field.count();
    }

    // Drawn the last frame, for the drops' timers to count, as 26.x's: on the CPU those in view, on the GPU all of them
    private int dropsDrawn;

    private void draw(@Nonnull final EntityRenderer renderer, final float partialTicks) {
        this.dropsDrawn = 0;
        if (this.field.count() == 0 && this.flecks.count() == 0)
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final DropRenderer.View view = view(mc, partialTicks);
        final List<Snowflakes.Flake> flakes = this.snowflakes.flakes(mc.getResourceManager());
        this.drawnFlakes = flakes;
        this.drawnLargest = this.snowflakes.largest();
        final boolean onGpu = ModOptions.weatherOptions.precipitation.gpuDrops && this.gpu.isAvailable();
        final DropScales scales = scales();
        final RainColor rainColor = RainColor.ofTint(ModOptions.weatherOptions.precipitation.rainTint);
        DropRenderer.build(this.flecks, this.fleckQuads, view, partialTicks, flakes, this.snowflakes.largest(),
                scales.snow);
        if (onGpu) {
            // Uploaded once a tick; the shader makes each frame's quads
            if (this.uploadDue) {
                this.uploadDue = false;
                this.awaitPrepared();
                this.gpu.upload(this.field, view.x, view.y, view.z, flakes, this.snowflakes.largest());
            }
        } else {
            this.uploadDue = true;
            DropRenderer.build(this.field, this.rain, this.snow, view, partialTicks, flakes,
                    this.snowflakes.largest(), scales, rainColor);
            this.dropsDrawn = this.rain.count() + this.snow.count();
            if (this.rain.count() == 0 && this.snow.count() == 0 && this.fleckQuads.count() == 0)
            return;
        }

        beginDrawing(renderer);
        if (onGpu) {
            // Rain and snow in one draw: the shader leaves the rain untextured
            mc.getTextureManager().bindTexture(Snowflakes.TEXTURE);
            // The rain and snow: the dust is drawn on its own (drawDust)
            this.dropsDrawn = this.field.count() - this.field.dustCount();
            if (this.dropsDrawn > 0)
                this.gpu.draw(view.x, view.y, view.z, partialTicks, view, this.field.radius(), scales, rainColor);
        } else {
            GlStateManager.disableTexture2D();
            this.rain.draw();
            GlStateManager.enableTexture2D();
            if (this.snow.count() > 0) {
                mc.getTextureManager().bindTexture(Snowflakes.TEXTURE);
                this.snow.draw();
            }
        }
        // The flecks, cut from the snow texture as the falling flakes are (plain without one)
        if (this.fleckQuads.count() > 0) {
            if (flakes.isEmpty()) {
                GlStateManager.disableTexture2D();
                this.fleckQuads.draw();
                GlStateManager.enableTexture2D();
            } else {
                mc.getTextureManager().bindTexture(Snowflakes.TEXTURE);
                this.fleckQuads.draw();
            }
        }

        endDrawing(renderer);
    }

    // The state the drops, flecks and dust are drawn in: lit, blended, writing no depth, both faces
    private static void beginDrawing(@Nonnull final EntityRenderer renderer) {
        renderer.enableLightmap();
        GlStateManager.disableCull();
        GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        // The streaks fade to nothing toward their tails: only what is fully clear is left out
        GlStateManager.alphaFunc(516, 0.003921569F);
        GlStateManager.depthMask(false);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    private static void endDrawing(@Nonnull final EntityRenderer renderer) {
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.alphaFunc(516, 0.1F);
        renderer.disableLightmap();
    }

    // Dust drawn the last frame, puffs and grains, for its timer to count
    private int dustDrawn;

    /**
     * Draws the dust blowing: the puffs soft (faded where they near what is behind them) with the dust sprites, then
     * the motes' grains, untextured. The puffs are built on the CPU each frame whether the rain and snow are made on the
     * GPU or not; the motes' grains are made on the GPU with the drops where the card can ({@link GpuMotes}).
     */
    private void drawDust(@Nonnull final EntityRenderer renderer, final float partialTicks,
            @Nonnull final Object frame) {
        this.dustDrawn = 0;
        final Minecraft mc = Minecraft.getMinecraft();
        final DropRenderer.View view = view(mc, partialTicks);
        final boolean motesOnGpu = this.motesOnGpu();
        // Taken from their threads where they were built for this frame and are done in time, otherwise built here
        this.dustQuads.prepare(this.field, view, partialTicks, !motesOnGpu);
        if (this.dustQuads.buildNanos() >= 0)
            RenderWeather.DUST_QUADS_TIMER.record(this.dustQuads.buildNanos());
        final DropRenderer.Quads dust = this.dustQuads.dust();
        this.dustDrawn = dust.count();
        if (motesOnGpu) {
            // Uploaded once a tick; the shader makes each frame's grains
            if (this.motesDue) {
                this.motesDue = false;
                this.gpuMotes.upload(this.field, view.x, view.y, view.z);
            }
            this.dustDrawn += this.gpuMotes.grains();
        } else {
            this.motesDue = true;
            for (int part = 0; part < DustQuads.PARTS; part++)
                this.dustDrawn += this.dustQuads.motes(part).count();
        }
        if (this.dustDrawn == 0)
            return;

        beginDrawing(renderer);
        if (dust.count() > 0) {
            mc.getTextureManager().bindTexture(VortexPuff.TEXTURE);
            // 16 pixel sprites, a block or more across: smoothed
            GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            final boolean soft = MistPuffs.isSoft();
            if (soft) {
                // The frame's depth copy, shared with the other effects drawn at the end of the world's drawing
                // A failure is the render's fail-safe's (it is timed in a Runnable, which can't throw the shader's)
                try {
                    MistPuffs.beginSoft(frame, DropRenderer.DUST_SOFT_DISTANCE);
                    dust.draw();
                    Shaders.SOFT_PARTICLE.unUse();
                } catch (final Exception e) {
                    throw new IllegalStateException("Drawing the dust soft failed", e);
                } finally {
                    MistPuffs.unbindDepth();
                }
            } else {
                dust.draw();
            }
        }
        if (this.dustDrawn > dust.count()) {
            if (motesOnGpu) {
                // A failure turns it off: the CPU builds them from the next frame
                this.gpuMotes.draw(view, partialTicks, this.field.radius());
            } else {
                GlStateManager.disableTexture2D();
                for (int part = 0; part < DustQuads.PARTS; part++)
                    this.dustQuads.motes(part).draw();
                GlStateManager.enableTexture2D();
            }
        }
        endDrawing(renderer);
    }

    /**
     * Whether the motes' grains are made on the GPU, with the rain and snow ({@code gpuDrops}), rather than written on
     * the CPU ({@link DustQuads}): where the graphics card can ({@link GpuMotes})
     */
    private boolean motesOnGpu() {
        return ModOptions.weatherOptions.precipitation.gpuDrops && this.gpuMotes.isAvailable();
    }
}
