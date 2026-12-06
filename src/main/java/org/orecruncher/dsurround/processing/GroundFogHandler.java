// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/GroundFogHandler.java @ d3c3c35165
// 26.x not taken: f510ca6e56 Particle Rain is newer Minecraft's; FeatureConflict has no 1.12.2 mod to stand aside for
// 26.x not taken: de723b88da newer Minecraft's rendering API; drawn at RenderWorldLastEvent

package org.orecruncher.dsurround.processing;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.config.GroundFogQuality;
import org.orecruncher.dsurround.effects.groundfog.GroundFogConditions;
import org.orecruncher.dsurround.effects.groundfog.GroundFogField;
import org.orecruncher.dsurround.effects.groundfog.GroundFogVolume;
import org.orecruncher.dsurround.effects.groundfog.IGroundFogSource;
import org.orecruncher.dsurround.event.BlockUpdateEvent;
import org.orecruncher.dsurround.event.SectionLightEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.tags.BlockTags;
import org.orecruncher.dsurround.runtime.weather.Shelter;
import org.orecruncher.dsurround.runtime.weather.Wind;
import org.orecruncher.dsurround.runtime.weather.WindService;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Ground fog: mist lying low over the ground in the biomes given it ({@code groundFog} in the biome configs), as the
 * 26.x line's. Keeps the field of the columns around the camera up to date ({@link GroundFogField}), and how strong the
 * mist is for the time of day, the wind, the rain and whether the player is out in it, easing toward it.
 * <p>
 * Columns are looked at again as blocks change (BlockUpdateEvent) and chunks arrive, and their light read again where
 * it changes (SectionLightEvent, gathered from the world's notifyLightSet), as in the 26.x line. The ground is found from
 * the precipitation height (what blocks movement, or a liquid), down through any canopy ({@code fog_canopy}).
 * {@link GroundFogVolume} draws it, at the end of the world.
 * {@code /dsweather groundfog} gives it a thickness everywhere, for seeing how it looks.
 */
public class GroundFogHandler extends EffectHandlerBase {

    /**
     * The share of the wind's speed the mist drifts at: it creeps along rather than blowing past
     */
    static final float DRIFT_SHARE = 0.15F;
    /**
     * The slowest the mist drifts, in blocks a tick, so it never looks frozen: along the wind however light it is, and
     * east where there is no wind
     */
    static final float MIN_DRIFT = 0.01F;
    /**
     * The share of the way the strength moves toward the conditions' each tick: a change takes a few seconds
     */
    static final float EASE_PER_TICK = 0.02F;
    // Weaker than this, there is nothing to see
    static final float MIN_STRENGTH = 0.005F;
    /**
     * Where the noise the drift moves repeats, in blocks: the drift wraps there, so the wrap can't be seen
     */
    public static final float NOISE_WRAP = GroundFogVolume.NOISE_WRAP;

    @Nullable
    private static GroundFogHandler instance;

    private final WorldSource source = new WorldSource();
    private final GroundFogField field = new GroundFogField();
    // A thickness set by command for everywhere, 0 to 1, or NaN for the biomes'
    private float forced = Float.NaN;
    // How strong the mist is for the conditions, easing toward them, and what they were as of the last tick
    private float strength;
    private float target;
    private float driftX;
    private float driftZ;
    private int ticks;

    public GroundFogHandler() {
        super("Ground Fog");
        instance = this;
    }

    @Nullable
    public static GroundFogHandler instance() {
        return instance;
    }

    /**
     * Whether the mist is there to be drawn: turned on, its shaders built and drawing them hasn't failed, no OptiFine
     * shader pack, and the dimension has it
     */
    public boolean isActive() {
        return ModOptions.fogOptions.enableGroundFog && GroundFogVolume.isUsable() && !ShaderPacks.inUse()
                && EnvironState.getDimensionInfo().hasGroundFog();
    }

    /**
     * Drawn at the end of the world, after the other effects drawn then: what the mist lies over (foam, rings, the
     * waterfalls' mist) is in it, rather than drawn crisply on top
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (!this.hasMist() || Minecraft.getMinecraft().getRenderViewEntity() == null)
            return;
        GroundFogVolume.render(event, this.field, ModOptions.fogOptions.groundFogQuality, this.strength,
                this.driftX, this.driftZ, this.seconds(event.getPartialTicks()));
    }

    @SubscribeEvent
    public void onBlockUpdate(@Nonnull final BlockUpdateEvent event) {
        this.field.columnChanged(event.pos.getX(), event.pos.getZ());
    }

    @SubscribeEvent
    public void onLightChanged(@Nonnull final SectionLightEvent event) {
        this.field.lightChanged(event.sectionX, event.sectionY, event.sectionZ);
    }

    @SubscribeEvent
    public void onChunkLoad(@Nonnull final ChunkEvent.Load event) {
        if (event.getWorld().isRemote)
            this.field.chunkChanged(event.getChunk().x, event.getChunk().z);
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        if (!this.isActive()) {
            if (!this.field.isIdle())
                this.field.clear();
            return;
        }
        final World level = player.getEntityWorld();

        // Creeping along with the wind, and never quite still
        final Wind wind = WindService.wind();
        float dx, dz;
        if (WindService.isStill()) {
            dx = MIN_DRIFT;
            dz = 0F;
        } else {
            dx = wind.x() * DRIFT_SHARE;
            dz = wind.z() * DRIFT_SHARE;
            if (dx * dx + dz * dz < MIN_DRIFT * MIN_DRIFT) {
                dx = wind.directionX() * MIN_DRIFT;
                dz = wind.directionZ() * MIN_DRIFT;
            }
        }
        this.driftX = wrap(this.driftX + dx);
        this.driftZ = wrap(this.driftZ + dz);
        this.ticks++;

        // The time of day (by the sun), the wind, rain, and whether the player is out in it; all of it when set by command
        if (Float.isNaN(this.forced)) {
            final float exposure = Shelter.exposure(level, new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ));
            final float sunAngle = level.getCelestialAngle(1F) * 360F;
            this.target = GroundFogConditions.strength(sunAngle, WindService.percentOfFullStorm(), Weather.getIntensityLevel(), exposure);
        } else {
            this.target = 1F;
        }
        this.strength += (this.target - this.strength) * EASE_PER_TICK;

        // Too faint to draw and not thickening (most of the day): the field isn't kept up, as working it out again
        // each block walked was the handler's whole cost. It is looked at afresh when the mist returns, while the
        // strength eases up from nothing, before any of it shows.
        if (this.strength < MIN_STRENGTH && this.target < MIN_STRENGTH) {
            if (!this.field.isIdle())
                this.field.clear();
            return;
        }

        this.source.level = level;
        final net.minecraft.entity.Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        final double x = camera != null ? camera.posX : player.posX;
        final double z = camera != null ? camera.posZ : player.posZ;
        this.field.update(this.source, x, z, this.forced);
    }

    /**
     * The field of the columns around the camera, for the renderer
     */
    @Nonnull
    public GroundFogField field() {
        return this.field;
    }

    /**
     * How strong the mist is, 0 to 1
     */
    public float strength() {
        return this.strength;
    }

    /**
     * How far the mist has drifted, in blocks, wrapped at {@link #NOISE_WRAP}
     */
    public float driftX() {
        return this.driftX;
    }

    public float driftZ() {
        return this.driftZ;
    }

    /**
     * Seconds of the mist's own clock, for its noise's slow churning, at a part of a tick
     */
    public float seconds(final float partialTick) {
        return ((this.ticks % 72000) + partialTick) / 20F;
    }

    /**
     * Whether there is mist to draw: active, some in the area, and strong enough to see
     */
    public boolean hasMist() {
        return this.isActive() && !this.field.isEmpty() && this.strength >= MIN_STRENGTH;
    }

    /**
     * Gives the mist a thickness everywhere, 0 to 1, in place of the biomes', until {@link #clearForced}
     */
    public void setForced(final float thickness) {
        this.forced = Mth.clamp(thickness, 0F, 1F);
    }

    public void clearForced() {
        this.forced = Float.NaN;
    }

    /**
     * The thickness set by command, or NaN for the biomes'
     */
    public float forced() {
        return this.forced;
    }

    @Override
    public void onDisconnect() {
        this.field.clear();
        this.strength = 0F;
        this.target = 0F;
        this.clearForced();
        this.source.level = null;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final String text;
        final GroundFogQuality quality = ModOptions.fogOptions.groundFogQuality;
        if (!ModOptions.fogOptions.enableGroundFog)
            text = "Ground fog: off";
        else if (!this.isActive())
            text = "Ground fog: off (no shaders, drawing failed, a shader pack in use, or not in this dimension)";
        else {
            // The ground under the middle of the grid, which is where the camera is
            final int middle = this.field.size() / 2;
            text = String.format(Locale.ROOT, "Ground fog: %s, strength %.2f (for %.2f), %d cells, peak %.2f, ground Y %.1f%s",
                    quality.name().toLowerCase(Locale.ROOT), this.strength, this.target, this.field.foggyCells(), this.field.peak(),
                    this.field.height(middle, middle),
                    Float.isNaN(this.forced) ? "" : String.format(Locale.ROOT, " (set to %.0f%%)", this.forced * 100F));
        }
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }

    /**
     * Keeps the drift to a float's precision, wrapping where the noise it moves repeats, so the wrap can't be seen
     */
    private static float wrap(final float drift) {
        return drift % NOISE_WRAP;
    }

    /**
     * The player's world: the ground under any trees, and each biome's ground fog
     */
    private static final class WorldSource implements IGroundFogSource {

        // How far down through a canopy to look for the ground
        private static final int MAX_CANOPY_DEPTH = 32;

        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        @Nullable
        World level;

        /**
         * From the top of what blocks movement or is a liquid (1.12.2's precipitation height, which counts leaves),
         * down past a canopy ({@link BlockTags#FOG_CANOPY}: leaves, huge mushrooms' caps) and the air under and within
         * it, to the ground beneath. Without that, mist lay on top of a canopy, and on a slope in the air from its edge
         * down to the ground around it, seen from below as streaks (26.x's finding).
         */
        @Override
        public int groundHeight(final int x, final int z) {
            assert this.level != null;
            final int top = this.level.getPrecipitationHeight(this.pos.setPos(x, 0, z)).getY();
            final int lowest = Math.max(0, top - MAX_CANOPY_DEPTH);
            int y = top - 1;
            while (y > lowest) {
                final IBlockState state = this.level.getBlockState(this.pos.setPos(x, y, z));
                if (!state.getBlock().isAir(state, this.level, this.pos) && !RegistryManager.TAGS.is(BlockTags.FOG_CANOPY, state))
                    break;
                y--;
            }
            return y + 1;
        }

        @Override
        public float density(final int x, final int y, final int z) {
            assert this.level != null;
            return BiomeUtil.getBiomeData(BiomeUtil.biomeAt(this.level, this.pos.setPos(x, y, z))).getGroundFog().getIntensity();
        }

        @Override
        public int light(final int x, final int y, final int z) {
            assert this.level != null;
            return this.level.getCombinedLight(this.pos.setPos(x, y, z), 0);
        }
    }
}
