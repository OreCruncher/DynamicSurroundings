// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/LightningHandler.java @ a1bbb746e9
// 26.x not taken: a1bbb746 bolts are picked up only in the handler's tick, after onWorldEnd: the new world's first bolt is never cleared
// 26.x not taken: 4a379497 Cirrus has no 1.12.2 version

// 26.x not taken: 6f9c6e1c96 no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: de723b88da newer Minecraft's rendering API; drawn at RenderWorldLastEvent
// 26.x not taken: 7edbb63d59 no shader-pack lightning here: under a pack the game's bolts are drawn
// 26.x not taken: 1345f070d1 26.x's dynamic clouds aren't in this line; distant strikes dim with the fog (Strikes.visibility)

package org.orecruncher.dsurround.processing;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.SoundEffectHandler;
import org.orecruncher.dsurround.client.sound.SoundInstance;
import org.orecruncher.dsurround.client.sound.Sounds;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.clouds.CloudLights;
import org.orecruncher.dsurround.effects.lightning.LightningRenderer;
import org.orecruncher.dsurround.effects.lightning.Strike;
import org.orecruncher.dsurround.effects.lightning.Strikes;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.runtime.weather.WindService;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Lightning: strikes in the sky of a thunderstorm (bolts to the ground, spider lightning crawling under the cloud base,
 * flashes hidden in the cloud), mostly from upwind, with the sky flashing for close ones and thunder heard from their
 * way, later and lower the farther they are; and the game's own bolts drawn as branched strikes in place of its own.
 * <p>
 * 26.x's: with the mod's dynamic clouds drawn, a strike's glow lights them from inside ({@link CloudLights}, offered
 * to {@link CloudHandler} each frame) and strikes start from their base; otherwise the glow is drawn as patches under
 * vanilla's cloud height. 1.12.2 has no Hide Lightning Flashes option, so strikes always flicker. While on, its thunder stands in for
 * the mod's background thunder ({@link #takesThunder}), which would sound a second, overhead. The game's bolts are found
 * in the world's weather effects as they come; each client makes its own bolt's seed in 1.12.2, so not everyone sees the
 * same shape.
 */
public class LightningHandler extends EffectHandlerBase {

    /**
     * The most strikes at once
     */
    static final int MAX_STRIKES = 8;
    /**
     * How high above the ground a strike starts, at least and at most, in blocks: from the cloud base, if it is in
     * between
     */
    static final float MIN_HEIGHT = 60F;
    static final float MAX_HEIGHT = 160F;
    // The game's bolts are drawn as if the storm were at least this strong: a bolt close by is a big one
    private static final float BOLT_INTENSITY = 0.6F;
    // The sky's thunder plays this far from the player toward the strike, so it is heard from that way
    private static final double THUNDER_OFFSET = 8D;
    // A flash in the cloud is heard this often; the rest are too far in the cloud to hear
    private static final float SHEET_THUNDER = 0.6F;
    private static final String SKY_LIGHTNING = "sky lightning";
    /**
     * The glow lighting the mod's clouds from inside: how far up into the cloud each patch of it is, in blocks; how
     * much farther its light reaches than the patch would; and how bright it is against the patch
     */
    static final float DECK_DEPTH = 4F;
    static final float DECK_REACH = 1.3F;
    static final float DECK_LIGHT = 1.2F;

    @Nullable
    private static LightningHandler instance;

    @Lifetime(value = Lifetime.Scope.WORLD, note = "capped (MAX_STRIKES); emptied in onWorldEnd, as the world changes (inLevel) and on disconnect")
    private final List<Active> strikes = new ArrayList<>();
    // The game's bolts drawn as strikes, by entity id, until they are gone
    @Lifetime(value = Lifetime.Scope.WORLD, note = "emptied in onWorldEnd, as the world changes (inLevel) and on disconnect; gone bolts dropped each tick")
    private final IntSet bolts = new IntOpenHashSet();
    // The world the strikes are in, held weakly so a world left isn't kept in memory
    private WeakReference<World> level = new WeakReference<>(null);
    private float intensity;
    private String status = "none";
    private int drawn;
    // Handed to the renderer each frame
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew each frame; cleared with the strikes")
    private final List<Strike> toDraw = new ArrayList<>();

    private static final class Active {
        final Strike strike;
        // Its age at the last tick, for the strokes since
        float lastAge;

        Active(Strike strike) {
            this.strike = strike;
        }
    }

    public LightningHandler() {
        super("Lightning");
        instance = this;
    }

    @Override
    public void onConnect() {
        // Every handler is made by now, whatever order EffectManager makes them in
        final CloudHandler clouds = CloudHandler.instance();
        if (clouds != null)
            clouds.setLightSource(this::lightClouds);
    }

    /**
     * Whether the mod's clouds are drawn, for the lightning to light from inside
     */
    private static boolean cloudsLit() {
        final CloudHandler clouds = CloudHandler.instance();
        return clouds != null && clouds.isLit();
    }

    /**
     * Whether the mod draws lightning: turned on, it can be drawn, and Weather2 isn't drawing the weather (it has
     * lightning of its own)
     */
    public static boolean isActive() {
        return ModOptions.scaryContent.lightningAllowed() && LightningRenderer.isUsable()
                && !FeatureConflict.WEATHER_RENDERER.isBlocked();
    }

    /**
     * Whether the sky's lightning plays the storm's thunder, so the mod's background thunder (ThunderEvent) is left
     * unplayed: it would be a second thunder, overhead, with no strike to go with it
     */
    public static boolean takesThunder() {
        return isActive();
    }

    /**
     * Whether the mod draws this bolt, in place of the game drawing it
     */
    public static boolean drawsBolt(@Nonnull final Entity bolt) {
        final LightningHandler handler = instance;
        return handler != null && handler.bolts.contains(bolt.getEntityId()) && isActive();
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final World level = player.getEntityWorld();
        this.inLevel(level);
        if (!isActive()) {
            this.clear();
            this.intensity = 0F;
            this.status = !ModOptions.weatherOptions.storms.enableLightning ? "off"
                    : !ModOptions.scaryContent.allowScaryContent ? "off (scary content)"
                    : "off (shaders unavailable, failed, a shader pack or Weather2)";
            return;
        }

        final long now = level.getTotalWorldTime();
        this.tickStrikes(level, now);
        this.findBolts(level);

        final float thunder = level.getThunderStrength(1F);
        this.intensity = Strikes.intensity(thunder, Weather.getIntensityLevel());
        final String blocked = skyBlocked(level, thunder);
        this.status = blocked == null ? SKY_LIGHTNING : blocked;
        final IRandomizer random = Randomizer.current();
        if (blocked == null && this.strikes.size() < MAX_STRIKES && random.nextFloat() < Strikes.chancePerTick(this.intensity))
            this.strikeInSky(level, Strikes.pickKind(this.intensity, random), this.intensity, random);
    }

    /**
     * Why there is no lightning in the sky here, or null if there can be
     */
    @Nullable
    private static String skyBlocked(World level, float thunder) {
        if (thunder <= 0F)
            return "no thunderstorm";
        if (!level.provider.isSurfaceWorld() || !level.provider.hasSkyLight())
            return "no sky lightning in this dimension";
        return null;
    }

    // Ages the strikes, flashing the sky for each stroke of one close by, and lets go of those that are over
    private void tickStrikes(World level, long now) {
        final Iterator<Active> it = this.strikes.iterator();
        while (it.hasNext()) {
            final Active active = it.next();
            final Strike strike = active.strike;
            final float age = strike.age(now);
            if (flashesSky(strike) && strike.strokesBetween(active.lastAge, age) > 0)
                level.setLastLightningBolt(2);
            active.lastAge = age;
            if (strike.isDone(age))
                it.remove();
        }
    }

    // The game's bolts as they come into the world, each drawn as a strike; and those gone let go of
    private void findBolts(World level) {
        final IntSet present = new IntOpenHashSet();
        for (final Entity entity : level.weatherEffects) {
            if (!(entity instanceof EntityLightningBolt) || entity.isDead)
                continue;
            final int id = entity.getEntityId();
            present.add(id);
            if (!this.bolts.contains(id)) {
                final EntityLightningBolt bolt = (EntityLightningBolt) entity;
                this.add(level, Strike.Kind.GROUND, bolt.posX, bolt.posZ, Math.max(BOLT_INTENSITY, this.intensity), id,
                        Randomizer.create(bolt.boltVertex));
                this.bolts.add(id);
            }
        }
        this.bolts.retainAll(present);
    }

    /**
     * Whether a strike's strokes light up the sky and the ground: one of the sky's own close by. The game's bolts
     * flash the sky themselves.
     */
    static boolean flashesSky(Strike strike) {
        return strike.boltId() < 0 && strike.kind() != Strike.Kind.SHEET && strike.distance() <= Strikes.FLASH_RANGE;
    }

    /**
     * A strike of the given kind somewhere in the sky around the player
     */
    private void strikeInSky(World level, Strike.Kind kind, float intensity, IRandomizer random) {
        final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        if (camera == null)
            return;
        final float far = Strikes.farthest(depthFar());
        if (far <= Strikes.NEAREST)
            return;
        // Mostly from upwind, where the storm comes from; from anywhere where the air is still
        final var wind = WindService.wind();
        final boolean still = WindService.isStill() || wind.speed() <= 0F;
        final float angle = Strikes.strikeAngle(still ? 0F : wind.directionX(), still ? 0F : wind.directionZ(), random);
        final float distance = switch (kind) {
            // Its top is higher and may lean away: kept well inside the view
            case GROUND -> Strikes.spreadDistance(Strikes.NEAREST, far * 0.8F, random);
            // May be overhead
            case SPIDER -> Strikes.spreadDistance(0F, far * 0.8F, random);
            case SHEET -> Strikes.spreadDistance(Strikes.NEAREST * 1.5F, far, random);
        };
        final double x = camera.posX + Mth.cos(angle) * distance;
        final double z = camera.posZ + Mth.sin(angle) * distance;
        this.add(level, kind, x, z, intensity, -1, random);
    }

    /**
     * Adds a strike: on the ground at x, z for one from cloud to ground, otherwise around that point in the sky; and its
     * thunder, unless it stands in for one of the game's bolts, which have their own
     */
    private void add(World level, Strike.Kind kind, double x, double z, float intensity, int boltId, IRandomizer random) {
        final Entity viewer = Minecraft.getMinecraft().getRenderViewEntity();
        if (viewer == null)
            return;
        final double camX = viewer.posX, camY = viewer.posY + viewer.getEyeHeight(), camZ = viewer.posZ;
        final boolean flicker = true;
        // The base of the mod's clouds, which a storm lowers, or else of vanilla's; a dimension without clouds (only a
        // bolt, or /dsweather, strikes there) has it above the player
        final CloudHandler clouds = CloudHandler.instance();
        float cloud = clouds != null ? clouds.cloudBase() : Float.NaN;
        if (Float.isNaN(cloud))
            cloud = level.provider.isSurfaceWorld() ? level.provider.getCloudHeight() : Float.NaN;
        if (Float.isNaN(cloud))
            cloud = (float) camY + MAX_HEIGHT;
        final double now = level.getTotalWorldTime();
        final Strike strike;
        switch (kind) {
            case GROUND -> {
                final double ground = groundHeight(level, x, z);
                final float height = Mth.clamp((float) (cloud - ground), MIN_HEIGHT, MAX_HEIGHT);
                // The channel leans: it starts off to one side of where it lands
                final float lean = random.nextFloat(0F, 0.3F * height);
                final float leanAngle = random.nextFloat() * Mth.TWO_PI;
                final float lx = Mth.cos(leanAngle) * lean, lz = Mth.sin(leanAngle) * lean;
                final float distance = distance(camX, camY, camZ, x, ground, z);
                strike = Strikes.ground(x + lx, ground + height, z + lz, -lx, -height, -lz, intensity, distance, flicker, now,
                        boltId, random);
            }
            case SPIDER -> {
                final double y = cloud - random.nextFloat(4F, 16F);
                final float length = random.nextFloat(80F, 200F);
                final float heading = random.nextFloat() * Mth.TWO_PI;
                final float dx = Mth.cos(heading) * length, dz = Mth.sin(heading) * length;
                final float drop = random.nextFloat(4F, 16F);
                final float distance = distance(camX, camY, camZ, x, y, z);
                // Centered on x, z
                strike = Strikes.spider(x - dx / 2F, y, z - dz / 2F, dx, -drop, dz, intensity, distance, flicker, now, random);
            }
            default -> {
                final double y = cloud - random.nextFloat(0F, 10F);
                final float distance = distance(camX, camY, camZ, x, y, z);
                strike = Strikes.sheet(x, y, z, intensity, distance, flicker, now, random);
            }
        }
        // Full: the oldest makes way
        if (this.strikes.size() >= MAX_STRIKES)
            this.strikes.remove(0);
        this.strikes.add(new Active(strike));
        if (boltId < 0)
            this.thunder(strike, camX, camY, camZ, x, z, random);
    }

    private static float distance(double ax, double ay, double az, double bx, double by, double bz) {
        final double dx = bx - ax, dy = by - ay, dz = bz - az;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * The strike's thunder, heard from its direction, later and lower the farther away it is
     */
    private void thunder(Strike strike, double camX, double camY, double camZ, double x, double z, IRandomizer random) {
        if (strike.kind() == Strike.Kind.SHEET && random.nextFloat() > SHEET_THUNDER)
            return;
        final float distance = strike.distance();
        final double dx = x - camX, dz = z - camZ;
        final double length = Math.sqrt(dx * dx + dz * dz);
        double px = camX, pz = camZ;
        if (length > 1.0E-3D) {
            px += dx / length * THUNDER_OFFSET;
            pz += dz / length * THUNDER_OFFSET;
        }
        final float pitch = Strikes.thunderPitch(distance) * random.nextFloat(0.95F, 1.05F);
        final SoundInstance sound = Sounds.THUNDER.createSoundAt(new BlockPos(px, camY, pz))
                .setVolume(Strikes.thunderVolume(distance)).setPitch(pitch)
                .setAttenuationType(ISound.AttenuationType.NONE);
        SoundEffectHandler.INSTANCE.playSound(sound, Strikes.thunderDelay(distance));
    }

    /**
     * Where the ground is, from the client's height map where the chunk is loaded, else sea level
     */
    private static double groundHeight(World level, double x, double z) {
        final BlockPos pos = new BlockPos(MathHelper.floor(x), 0, MathHelper.floor(z));
        if (level.isBlockLoaded(pos, false))
            return level.getHeight(pos).getY();
        return level.getSeaLevel();
    }

    /**
     * How far the view reaches, in blocks: as 1.12.2's projection works it out (the render distance times the square
     * root of 2). Strikes past it are cut off.
     */
    private static float depthFar() {
        return Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16 * MathHelper.SQRT_2;
    }

    /**
     * Draws the strikes after the world and the weather
     */
    @SubscribeEvent
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        this.drawn = 0;
        if (this.strikes.isEmpty() || !isActive())
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final World level = mc.world;
        // Not the last world's strikes in the new one's sky, in the frames before the first tick there
        if (level == null || level != this.level.get() || mc.getRenderManager() == null)
            return;
        this.toDraw.clear();
        for (final Active active : this.strikes)
            this.toDraw.add(active.strike);
        // How far the view reaches in this frame's fog, which dims far strikes
        final float fogEnd = GL11.glGetFloat(GL11.GL_FOG_END);
        final float partialTicks = event.getPartialTicks();
        this.drawn = LightningRenderer.draw(this.toDraw, mc.getRenderManager().viewerPosX, mc.getRenderManager().viewerPosY,
                mc.getRenderManager().viewerPosZ, level.getTotalWorldTime() + partialTicks, fogEnd, !cloudsLit());
    }

    /**
     * The glow of each strike as light inside the mod's clouds, where they are drawn: the cloud around a strike lights
     * up from inside, its own shape and all, and a nearer cloud hides it. Asked for as the clouds are drawn, each frame.
     */
    private void lightClouds(CloudLights lights, float partialTick, double cameraX, double cameraY, double cameraZ) {
        if (this.strikes.isEmpty() || !isActive())
            return;
        final World level = Minecraft.getMinecraft().world;
        if (level == null || level != this.level.get())
            return;
        final double now = level.getTotalWorldTime() + partialTick;
        // Seen through the fog as the glow drawn without the mod's clouds is: the clouds add it whatever their fog
        final float reach = GL11.glGetFloat(GL11.GL_FOG_END);
        for (final Active active : this.strikes) {
            final Strike strike = active.strike;
            final float age = strike.age(now);
            if (age < 0F || strike.isDone(age))
                continue;
            final var glow = strike.glow();
            final float seen = Strikes.visibility(strike.distance(), reach);
            for (int p = 0; p < glow.count(); p++) {
                final float power = strike.glowBrightness(p, age) * DECK_LIGHT * seen;
                lights.add((float) (strike.x() + glow.x(p) - cameraX),
                        (float) (strike.y() + glow.y(p) + DECK_DEPTH - cameraY),
                        (float) (strike.z() + glow.z(p) - cameraZ), glow.radius(p) * DECK_REACH, power);
            }
        }
    }

    /**
     * A strike of the given kind ahead of the player now, whatever the weather; for /dsweather
     *
     * @return false if the mod's lightning is off
     */
    public static boolean strikeNow(@Nonnull final Strike.Kind kind) {
        final LightningHandler handler = instance;
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity();
        if (handler == null || mc.world == null || camera == null || !isActive())
            return false;
        handler.inLevel(mc.world);
        double lx = -Mth.sin(camera.rotationYaw * Mth.DEG_TO_RAD), lz = Mth.cos(camera.rotationYaw * Mth.DEG_TO_RAD);
        final double ahead = switch (kind) {
            case GROUND -> 100D;
            case SPIDER -> 80D;
            case SHEET -> 150D;
        };
        handler.add(mc.world, kind, camera.posX + lx * ahead, camera.posZ + lz * ahead, Math.max(handler.intensity, 0.8F),
                -1, Randomizer.current());
        return true;
    }

    /**
     * Drops the world's strikes as it ends (a dimension change, leaving): they were in its sky, and its bolts' ids are
     * its own. The game's bolts are picked up in this handler's tick only, after this, so none of the new world's is
     * lost (26.x's came as they spawned, and kept a new level's first)
     */
    @Override
    public void onWorldEnd() {
        this.clear();
    }

    @Override
    public void onDisconnect() {
        this.clear();
    }

    /**
     * Drops the strikes of another world than this one (a new dimension): they were in its sky, and its bolts' ids are
     * its own
     */
    private void inLevel(World level) {
        if (this.level.get() != level) {
            this.clear();
            this.level = new WeakReference<>(level);
        }
    }

    private void clear() {
        this.strikes.clear();
        this.bolts.clear();
        this.toDraw.clear();
        this.drawn = 0;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        String text = "Lightning: " + this.status;
        if (SKY_LIGHTNING.equals(this.status))
            text += String.format(" at %.2f", this.intensity);
        if (isActive())
            text += String.format(", %d strike(s), %d drawn", this.strikes.size(), this.drawn);
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }
}
