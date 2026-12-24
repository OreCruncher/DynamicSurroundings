// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/PrecipitationHandler.java @ 14cc018a28
// 26.x not taken: 2ba736fe38 building the quads off the render thread ahead of the frame: with the GPU drops (the default) the weather is 0.04-0.08 ms a frame on the render thread, not worth the threading (2026-12-04)
// 26.x not taken: 238543d7e1 the quads' own thread (above); the drops' step has its own
// 26.x not taken: 2874e3ddf1 the camera for the quads' thread (above)
// 26.x not taken: c959c1cc47 flecks and streaks on the GPU: 0.03-0.06 ms of CPU in snow after the culling, not worth a buffer and shader of their own (2026-12-04)
// 26.x not taken: aa0cd52f73 GPU dust, flecks and streaks and dust storms aren't here; light is packed whole and columns are asked again as the ground changes already, and the drops' one buffer is reused across worlds
// 26.x not taken: d4e4bbe6c4 the dust is still StormRenderer's sheets in this line
// 26.x not taken: 6f9c6e1c96 no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: de723b88da newer Minecraft's rendering API; drawn from RenderWeather
// 26.x not taken: 18d035ce5a the damp spots and the drops' timers are ParticleWeather's here
// 26.x not taken: 06f925dd43 Fabulous graphics' weather target is newer Minecraft's
// 26.x not taken: 701d35d678 GpuDrops is ParticleWeather's here
// 26.x not taken: 9b75fb4bca the drops' step on a thread of its own is ParticleWeather's here
// 26.x not taken: 14cc018a the streaks' QuadWriter is kept (at most 384 streaks, some 43 KB); the drops' and dust's buffers are let go by ParticleWeather
// 26.x not taken: fca3d872 the quads' threads are DustQuads' here; rain and snow are built on the render thread (2ba736fe38)
// 26.x not taken: 532bff1f the dust storms are ParticleWeather's here
// 26.x package: not followed (draws from WindowStreaks' package-private arrays, which 26.x's renderer reads in this package)

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.TickFailSafe;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.runtime.weather.WindService;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Rain running down windows, as the 26.x line's precipitation handler runs its window streaks: started on the windward
 * sides of windows near the camera ({@link RainOnWindows}), run down the glass ({@link WindowStreaks}), dripping off
 * the bottom edge over open air as vanilla's dripping water. Whether the rain is drawn as sheets or as particle
 * weather. Drawn untextured in the rain's color, lit by the lightmap, with no shader, after the window frost and before
 * the rain where the mod draws the weather, otherwise at the end of the world's drawing. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class WindowRain {

    // Drops on windows at once, at most
    static final int MAX_WINDOW_STREAKS = 384;
    // Where a drip hangs under the edge it ran off
    static final double DRIP_BELOW_EDGE = 0.05D;
    // The bead's half size, smallest and how much larger a large drop's is; how solid it is; and its trail's width, as
    // a share of the bead's, and how solid that is, fading out toward its top
    static final float STREAK_BEAD_MIN_HALF_SIZE = 0.018F;
    static final float STREAK_BEAD_HALF_SIZE_RANGE = 0.017F;
    static final float STREAK_BEAD_ALPHA = 0.6F;
    static final float STREAK_TRAIL_WIDTH = 0.45F;
    static final float STREAK_TRAIL_ALPHA = 0.5F;
    // Drawn this far around the camera at most
    static final float DRAW_RANGE = 48F;

    private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Window Streaks"));
    private static final WindowStreaks STREAKS = new WindowStreaks(MAX_WINDOW_STREAKS);
    private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
    private static final RainOnWindows SEEDER = new RainOnWindows();
    private static final WorldColumns COLUMNS = new WorldColumns();
    @Nullable
    private static World world;
    // Drawn this frame before the weather, so not again at the end of it
    private static boolean drawnThisFrame;

    // Its tick looks at the blocks around windows (a mod's can throw), and its drawing uses the shared Tessellator:
    // either failing turns the streaks off
    private static final TickFailSafe TICK_SAFE = new TickFailSafe(
            "Window streaks couldn't follow the windows nearby; they are off until the game restarts");
    private static final RenderFailSafe DRAW_SAFE = new RenderFailSafe(
            "Window streaks couldn't be drawn; they are off until the game restarts");

    private WindowRain() {
    }

    public static boolean isActive() {
        return ModOptions.weatherOptions.precipitation.enableWindowStreaks && !TICK_SAFE.isFailed()
                && !DRAW_SAFE.isFailed();
    }

    @SubscribeEvent
    public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !TICK_SAFE.run(WindowRain::tick))
            clear();
    }

    private static void tick() {
        final Minecraft mc = Minecraft.getMinecraft();
        final World current = mc.world;
        final Entity camera = mc.getRenderViewEntity();
        if (!isActive() || current == null || camera == null) {
            clear();
            return;
        }
        if (mc.isGamePaused())
            return;
        if (current != world) {
            STREAKS.clear();
            world = current;
            COLUMNS.setWorld(current);
        }
        if (STREAKS.count() > 0)
            STREAKS.tick(Randomizer.forThisThread(), (x, y, z) -> current.spawnParticle(EnumParticleTypes.DRIP_WATER, x,
                    y - DRIP_BELOW_EDGE, z, 0D, 0D, 0D));
        final IDimensionInfo info = CapabilityDimensionInfo.getCapability(current);
        if (info != null && !info.hasWeather())
            return;
        final float rainLevel = Mth.clamp(Weather.getIntensityLevel(), 0F, 1F);
        SEEDER.seedWindows(current, COLUMNS, camera.posX, camera.posY + camera.getEyeHeight(), camera.posZ, rainLevel,
                WindService.wind(), STREAKS, Randomizer.forThisThread());
    }

    /**
     * A rain drop of particle weather blown against the side of a window: it runs down the glass, as the 26.x line's do
     *
     * @param size how big the drop was, 0 to 1
     */
    public static void blownIntoWindow(@Nonnull final BlockPos window, @Nonnull final EnumFacing side,
            @Nonnull final Vec3d at, final float size) {
        if (isActive() && world != null)
            RainOnWindows.startStreak(world, window, side, at, size, STREAKS, Randomizer.forThisThread());
    }

    /**
     * Draws the streaks before the rain, from the mod's weather renderer, after the window frost
     */
    public static void renderBeforeWeather(final float partialTicks) {
        draw(partialTicks);
        drawnThisFrame = true;
    }

    /**
     * Draws the streaks at the end of the world's drawing, if the mod's weather renderer didn't
     */
    @SubscribeEvent
    public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (!drawnThisFrame) {
            // The game has turned the fog off by now, its range and color left set (see PassParticles.beginDraw)
            GlStateManager.enableFog();
            try {
                draw(event.getPartialTicks());
            } finally {
                GlStateManager.disableFog();
            }
        }
        drawnThisFrame = false;
    }

    private static void draw(final float partialTicks) {
        if (!isActive() || world == null || STREAKS.count() == 0)
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final RenderManager manager = mc.getRenderManager();
        RENDER_TIMER.begin();
        RENDER_TIMER.count(STREAKS.count());
        try {
            mc.entityRenderer.enableLightmap();
            GlStateManager.disableTexture2D();
            GlStateManager.disableCull();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            // The trails fade to nothing toward their tops: only what is fully clear is left out
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003921569F);
            GlStateManager.color(1F, 1F, 1F, 1F);

            QUADS.begin(STREAKS.count());
            build(STREAKS, QUADS, manager.viewerPosX, manager.viewerPosY, manager.viewerPosZ, partialTicks,
                    RainColor.ofTint(ModOptions.weatherOptions.precipitation.rainTint), ViewSides.ofDrawing());
            QUADS.draw();

        } catch (final Throwable t) {
            DRAW_SAFE.failed(t);
        } finally {
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            mc.entityRenderer.disableLightmap();
            RENDER_TIMER.end();
        }
    }

    /**
     * Writes the drops running down windows as particle quads around the camera: a bead, and above it the wet trail it
     * has left, fading toward its top, untextured in the rain's color
     */
    static void build(@Nonnull final WindowStreaks streaks, @Nonnull final QuadWriter buffer, final double camX,
            final double camY, final double camZ, final float partialTick, @Nonnull final RainColor rainColor,
            @Nullable final ViewSides sides) {
        final float rangeSq = DRAW_RANGE * DRAW_RANGE;
        for (int i = 0; i < streaks.count; i++) {
            final float fade = streaks.fade(i, partialTick);
            if (fade <= 0F)
                continue;
            final double x = streaks.x[i] - camX;
            final double y = streaks.prevY[i] + (streaks.y[i] - streaks.prevY[i]) * partialTick - camY;
            final double z = streaks.z[i] - camZ;
            if (x * x + y * y + z * z > rangeSq)
                continue;
            final float trailTop = (float) (streaks.prevTrailTop[i]
                    + (streaks.trailTop[i] - streaks.prevTrailTop[i]) * partialTick - camY);
            final float half = STREAK_BEAD_MIN_HALF_SIZE + STREAK_BEAD_HALF_SIZE_RANGE * streaks.size[i];
            // The bead's corners, and the trail above it, in view (26.x's)
            if (sides != null && !sides.contain((float) x, (float) y, (float) z,
                    half * Mth.SQRT_OF_TWO + Math.max(0F, trailTop - (float) y)))
                continue;
            final byte face = streaks.face[i];
            final int light = QuadWriter.packedLight(streaks.light[i]);
            final float a = STREAK_BEAD_ALPHA * fade;
            final int bead = QuadWriter.color(rainColor.red, rainColor.green, rainColor.blue, a);

            // The bead
            corner(buffer, face, x, y, z, -half, -half, bead, light);
            corner(buffer, face, x, y, z, half, -half, bead, light);
            corner(buffer, face, x, y, z, half, half, bead, light);
            corner(buffer, face, x, y, z, -half, half, bead, light);

            // The trail above it, narrower and fainter, fading out toward its top
            final float trail = (float) (trailTop - y) - half;
            if (trail > 0F) {
                final float width = half * STREAK_TRAIL_WIDTH;
                final int trailColor = QuadWriter.color(rainColor.red, rainColor.green, rainColor.blue,
                        a * STREAK_TRAIL_ALPHA);
                final int clear = QuadWriter.color(rainColor.red, rainColor.green, rainColor.blue, 0F);
                corner(buffer, face, x, y, z, -width, half, trailColor, light);
                corner(buffer, face, x, y, z, width, half, trailColor, light);
                corner(buffer, face, x, y, z, width, half + trail, clear, light);
                corner(buffer, face, x, y, z, -width, half + trail, clear, light);
            }
        }
    }

    /**
     * Writes a corner of something on the side of a window, offset from its center by (u, v) in the plane of the
     * glass: z and y on a west or east side, x and y on a north or south side
     */
    private static void corner(@Nonnull final QuadWriter buffer, final byte face, final double x, final double y,
            final double z, final float u, final float v, final int color, final int light) {
        final boolean alongZ = face == SnowFlecks.FACE_WEST || face == SnowFlecks.FACE_EAST;
        buffer.vertex((float) (alongZ ? x : x + u), (float) (y + v), (float) (alongZ ? z + u : z), 0F, 0F, color, light);
    }

    private static void clear() {
        STREAKS.clear();
        world = null;
        COLUMNS.setWorld(null);
    }

    @SubscribeEvent
    public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
        if (event.getWorld() == world)
            clear();
    }

    @SubscribeEvent
    public static void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        if (isActive() && world != null)
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format(Locale.ROOT, "Window streaks: %d", STREAKS.count()));
    }
}
