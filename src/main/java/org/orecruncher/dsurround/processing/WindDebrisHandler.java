// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/WindDebrisHandler.java @ 04fa5f90b4
// 26.x not taken: 84be7ede the tumbleweeds' conflict is for Wilder Wild and Particular Reforged, newer Minecraft's

package org.orecruncher.dsurround.processing;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.GroundWetness;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.effects.debris.DebrisCap;
import org.orecruncher.dsurround.effects.debris.DebrisKind;
import org.orecruncher.dsurround.effects.debris.DebrisMotion;
import org.orecruncher.dsurround.effects.debris.TumbleweedMotion;
import org.orecruncher.dsurround.effects.particles.DebrisLook;
import org.orecruncher.dsurround.effects.particles.DebrisParticle;
import org.orecruncher.dsurround.effects.particles.Tumbleweed;
import org.orecruncher.dsurround.effects.particles.VortexDebris;
import org.orecruncher.dsurround.effects.particles.WindDebris;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.Lifetimes;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.BlockTags;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Lifts debris from the plants around the player once the wind is strong enough for each kind ({@link DebrisKind}):
 * a few dozen columns a tick, in a disc shifted upwind of the player so what is lifted blows past them, each looked at
 * for a plant on its top (the {@code wind_debris_*} block tags) and lifting a piece now and then, as often as the wind
 * there picks its kind up, less on wet ground and in shelter. Snow over the ground leaves nothing to lift: the column's
 * top is over it.
 * <p>
 * Keeps the pieces it made, to hold their number down: never more than {@link #MAX_PIECES} (less by the density
 * setting), as {@link DebrisCap} says. Keeps up how open to the wind each piece and tumbleweed is where it has got to,
 * a few a tick. Makes the rings of those that came down on water ({@link WindDebris#drainRipples}), the pieces of
 * falling leaves that settled (MoteFallingLeaf), the twigs of tumbleweeds broken apart, and takes on the plant scraps
 * vortices throw out ({@link VortexDebris#drainThrown}).
 * <p>
 * From the 26.x line, where the columns' tops are the motion blocking heightmap: here 1.12.2's precipitation height,
 * as for the shore waves. A tall plant's upper half has its kind from below, so a block is read as it is drawn.
 */
public class WindDebrisHandler extends EffectHandlerBase {

    // The disc looked at: its radius, and how far upwind of the player its middle is, in blocks
    static final float RADIUS = 24F;
    static final float UPWIND = 10F;
    // Columns looked at a tick, with all particles; half with fewer
    static final int SAMPLES = 32;
    // The chance a column's plant gives a piece when the wind there picks its kind up at the full rate
    static final float LIFT_CHANCE = 0.25F;
    // The most pieces about at once, and how far from the player one is let go
    static final int MAX_PIECES = 300;
    private static final double KEEP_RANGE = 64D;
    // How many pieces have how open to the wind they are read again a tick (all the tumbleweeds are)
    private static final int EXPOSURE_READS = 24;
    // How much of the texture a scrap shows, and the share of it from the top a petal comes from
    private static final float PETAL_SPAN = 0.3F;
    private static final float PETAL_ROWS = 0.5F;
    private static final float SCRAP_SPAN = 0.45F;
    // How fast a piece leaves its plant, up, as a share of its kind's hop; and of the wind, along
    private static final float LEAVE_HOP = 0.6F;
    private static final float LEAVE_CARRY = 0.5F;
    // The most tumbleweeds about at once (less by the density setting, never none), the chance a dead bush gives one
    // when the wind breaks them off at the full rate, and how fast it leaves its bush, up and as a share of the wind
    static final int MAX_TUMBLEWEEDS = 8;
    static final float TUMBLE_CHANCE = 0.05F;
    private static final float TUMBLE_HOP = 0.15F;
    private static final float TUMBLE_CARRY = 0.25F;
    // How far up a plant of one block stacked up (sugar cane, a tall flower) its top is looked for
    private static final int MAX_CLIMB = 4;
    // How big a ring a piece makes coming down on water, as a raindrop's is 1
    private static final float RIPPLE_SIZE = 0.8F;

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    // Oldest first
    @Lifetime(value = Lifetime.Scope.WORLD, note = "capped (DebrisCap); let go in onWorldEnd and onDisconnect")
    private final List<WindDebris> pieces = new ArrayList<>();
    @Lifetime(value = Lifetime.Scope.WORLD, note = "capped; let go in onWorldEnd and onDisconnect")
    private final List<Tumbleweed> tumbleweeds = new ArrayList<>();
    // The next piece to have its exposure read
    private int exposureNext;

    public WindDebrisHandler() {
        super("Wind Debris");
        Lifetimes.watch("Wind debris: pieces", this.pieces::size);
        Lifetimes.watch("Wind debris: tumbleweeds", this.tumbleweeds::size);
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final World level = player.world;
        WindDebris.drainRipples(ripple -> WaterRippleHandler.createRing(level, ripple[0], ripple[1], ripple[2],
                RIPPLE_SIZE, WaterRippleHandler.FLOATING_RING_LIGHTEN).ifPresent(WaterRings::add));
        // A leaf with no room for it is gone where it landed
        final int most = this.most();
        WindDebris.drainHandoffs(leaf -> {
            if (this.hasRoom(most))
                this.settle(level, leaf);
        });
        Tumbleweed.drainBreakups(breakup -> this.breakUp(level, breakup, most));
        final int particles = Minecraft.getMinecraft().gameSettings.particleSetting;
        final boolean enabled = ModOptions.weatherOptions.enableWindDebris && particles < 2;
        // Not taken, a scrap falls as it would have
        VortexDebris.drainThrown(scrap -> {
            if (enabled && this.hasRoom(most))
                this.takeOn(level, scrap);
        });
        this.keepDown(player, most);
        this.readExposures(level);

        if (!enabled)
            return;

        final double px = player.posX, pz = player.posZ;
        final float windX = SceneWind.x(px, pz), windZ = SceneWind.z(px, pz);
        final float speed = MathHelper.sqrt(windX * windX + windZ * windZ);
        // A gust passing elsewhere in the disc can be stronger than at the player, but not by enough to matter
        if (speed <= 0F || SceneWind.strength(px, pz) < DebrisKind.lowestStart() * 0.8F)
            return;

        final float density = density();
        final double cx = px - windX / speed * UPWIND, cz = pz - windZ / speed * UPWIND;
        final float falling = Math.min(1F, Math.max(0F, Weather.getIntensityLevel()));
        final int samples = particles == 0 ? SAMPLES : SAMPLES / 2;
        // Fading ones count: the oldest are faded to make room (keepDown), and none are lifted while there is none
        boolean room = this.hasRoom(most);
        final int mostTumbleweeds = Math.max(1, Math.round(MAX_TUMBLEWEEDS * density));
        boolean tumbleRoom = this.tumbleweeds.size() < mostTumbleweeds;
        for (int i = 0; i < samples && (room || tumbleRoom); i++) {
            final double r = RADIUS * Math.sqrt(RANDOM.nextFloat());
            final double a = RANDOM.nextFloat() * Math.PI * 2D;
            this.trySpot(level, MathHelper.floor(cx + r * Math.cos(a)), MathHelper.floor(cz + r * Math.sin(a)), falling, density, room, tumbleRoom);
            room = this.hasRoom(most);
            tumbleRoom = this.tumbleweeds.size() < mostTumbleweeds;
        }
    }

    private void trySpot(World level, int x, int z, float falling, float density, boolean room, boolean tumbleRoom) {
        this.pos.setPos(x, 0, z);
        if (!level.isBlockLoaded(this.pos))
            return;
        final int top = level.getPrecipitationHeight(this.pos).getY();
        this.pos.setPos(x, top, z);
        IBlockState state = level.getBlockState(this.pos);
        if (state.getMaterial() == Material.AIR)
            return;
        // As it is drawn: a tall plant's kind is in its lower half
        state = state.getActualState(level, this.pos);
        if (tumbleRoom && RegistryManager.TAGS.is(BlockTags.TUMBLEWEEDS, state) && this.tryTumbleweed(level, state, falling, density))
            return;
        if (!room)
            return;
        final DebrisKind kind = kindOf(state);
        if (kind == null)
            return;

        final float strength = SceneWind.strength(x + 0.5D, z + 0.5D);
        if (strength < kind.start())
            return;
        final float exposure = Shelter.exposure(level, this.pos);
        if (exposure <= 0F)
            return;
        final float wetness = falling > 0F ? falling * GroundWetness.openToRain(level, this.pos) : 0F;
        if (RANDOM.nextFloat() >= LIFT_CHANCE * density * kind.liftShare(strength, wetness) * exposure)
            return;

        // From the top of a tall plant: a tall flower's bloom is on its upper half, and sugar cane, which the column's
        // top passes through, is found at its foot
        BlockPos from = this.pos.toImmutable();
        for (int i = 0; i < MAX_CLIMB; i++) {
            final IBlockState above = level.getBlockState(from.up());
            if (above.getBlock() != state.getBlock())
                break;
            from = from.up();
            state = above.getActualState(level, from);
        }
        final DebrisLook look = kind == DebrisKind.PETALS
                ? DebrisLook.ofBlock(level, state, from, PETAL_SPAN, PETAL_ROWS, RANDOM)
                : DebrisLook.ofBlock(level, state, from, SCRAP_SPAN, 1F, RANDOM);
        if (look == null)
            return;

        final double sx = x + RANDOM.nextDouble(), sz = z + RANDOM.nextDouble();
        final double sy = from.getY() + 0.2D + RANDOM.nextDouble() * 0.5D;
        final float carry = kind.carry() * LEAVE_CARRY * exposure;
        final float size = kind.size() * (0.8F + RANDOM.nextFloat() * 0.4F);
        final WindDebris piece = new WindDebris(level, sx, sy, sz, look, kind, DebrisMotion.State.AIRBORNE, RANDOM.nextLong(), size,
                SceneWind.x(sx, sz) * carry, kind.hop() * LEAVE_HOP, SceneWind.z(sx, sz) * carry, exposure, top);
        Minecraft.getMinecraft().effectRenderer.addEffect(piece);
        this.pieces.add(piece);
    }

    /**
     * Breaks a tumbleweed off the dead bush at {@link #pos}, as often as the wind there does
     *
     * @return whether one did
     */
    private boolean tryTumbleweed(World level, IBlockState state, float falling, float density) {
        final double bx = this.pos.getX() + 0.5D, bz = this.pos.getZ() + 0.5D;
        final float strength = SceneWind.strength(bx, bz);
        if (strength < TumbleweedMotion.START)
            return false;
        final float exposure = Shelter.exposure(level, this.pos);
        if (exposure <= 0F)
            return false;
        final float wetness = falling > 0F ? falling * GroundWetness.openToRain(level, this.pos) : 0F;
        if (RANDOM.nextFloat() >= TUMBLE_CHANCE * density * TumbleweedMotion.breakShare(strength, wetness) * exposure)
            return false;
        // The whole bush
        final DebrisLook look = DebrisLook.ofBlock(level, state, this.pos, 1F, 1F, RANDOM);
        if (look == null)
            return false;
        final float carry = TUMBLE_CARRY * exposure;
        final Tumbleweed tumbleweed = new Tumbleweed(level, bx, this.pos.getY() + 0.05D, bz, look, state, RANDOM.nextLong(),
                SceneWind.x(bx, bz) * carry, TUMBLE_HOP, SceneWind.z(bx, bz) * carry, exposure);
        Minecraft.getMinecraft().effectRenderer.addEffect(tumbleweed);
        this.tumbleweeds.add(tumbleweed);
        return true;
    }

    /**
     * A tumbleweed broken apart: its twigs, thrown up and carried on as debris, as many as there is room for
     */
    private void breakUp(World level, Tumbleweed.Breakup breakup, int most) {
        final BlockPos at = new BlockPos(breakup.x, breakup.y, breakup.z);
        for (int i = 0; i < DebrisCap.TWIGS_PER_TUMBLEWEED && DebrisCap.hasRoomForTwig(this.pieces.size(), most); i++) {
            final DebrisLook look = DebrisLook.ofBlock(level, breakup.bush, at, SCRAP_SPAN, 1F, RANDOM);
            if (look == null)
                continue;
            final double sx = breakup.x + RANDOM.nextDouble() * 0.4D - 0.2D;
            final double sy = breakup.y + RANDOM.nextDouble() * 0.3D - 0.15D;
            final double sz = breakup.z + RANDOM.nextDouble() * 0.4D - 0.2D;
            final float size = DebrisKind.TWIGS.size() * (0.8F + RANDOM.nextFloat() * 0.4F);
            final WindDebris piece = new WindDebris(level, sx, sy, sz, look, DebrisKind.TWIGS, DebrisMotion.State.AIRBORNE, RANDOM.nextLong(), size,
                    breakup.xd * 0.5F + RANDOM.nextFloat() * 0.06F - 0.03F, DebrisKind.TWIGS.hop() * (0.5F + RANDOM.nextFloat() * 0.5F),
                    breakup.zd * 0.5F + RANDOM.nextFloat() * 0.06F - 0.03F, breakup.exposure, sy);
            Minecraft.getMinecraft().effectRenderer.addEffect(piece);
            this.pieces.add(piece);
        }
    }

    /**
     * A scrap a vortex threw out, going on as debris from where it is, as it was going: blown downwind, settling and
     * fading; the vortex's own is removed
     */
    private void takeOn(World level, VortexDebris scrap) {
        DebrisKind kind = kindOf(scrap.state());
        if (kind == null || kind == DebrisKind.PETALS)
            kind = DebrisKind.BLADES;
        final float exposure = Shelter.exposure(level, this.pos.setPos(scrap.x(), scrap.y(), scrap.z()));
        final WindDebris piece = new WindDebris(level, scrap.x(), scrap.y(), scrap.z(), scrap.look(), kind, DebrisMotion.State.AIRBORNE,
                RANDOM.nextLong(), scrap.size(), scrap.xd(), scrap.yd(), scrap.zd(), exposure, scrap.groundY());
        Minecraft.getMinecraft().effectRenderer.addEffect(piece);
        this.pieces.add(piece);
        scrap.setExpired();
    }

    /**
     * A falling leaf come down, as a piece of leaf litter lying, sliding down a wall or floating where it landed
     */
    private void settle(World level, WindDebris.Handoff leaf) {
        final WindDebris piece = new WindDebris(level, leaf.x, leaf.y, leaf.z, leaf.look, DebrisKind.LITTER, leaf.state, RANDOM.nextLong(),
                leaf.size, leaf.xd, 0F, leaf.zd, leaf.exposure, leaf.y);
        Minecraft.getMinecraft().effectRenderer.addEffect(piece);
        this.pieces.add(piece);
    }

    /**
     * The kind of debris a plant gives, if any
     */
    @Nullable
    static DebrisKind kindOf(IBlockState state) {
        if (state.getMaterial() == Material.AIR)
            return null;
        if (RegistryManager.TAGS.is(BlockTags.WIND_DEBRIS_BLADES, state))
            return DebrisKind.BLADES;
        if (RegistryManager.TAGS.is(BlockTags.WIND_DEBRIS_PETALS, state))
            return DebrisKind.PETALS;
        if (RegistryManager.TAGS.is(BlockTags.WIND_DEBRIS_LITTER, state))
            return DebrisKind.LITTER;
        if (RegistryManager.TAGS.is(BlockTags.WIND_DEBRIS_TWIGS, state))
            return DebrisKind.TWIGS;
        return null;
    }

    /**
     * Whether a piece may be made, room kept for the tumbleweeds' twigs
     */
    private boolean hasRoom(int most) {
        return DebrisCap.hasRoom(this.pieces.size(), this.tumbleweeds.size(), most);
    }

    /**
     * Forgets the pieces that are gone, lets go of those carried far off, and fades the oldest past the cap's share
     * ({@link DebrisCap#fadeOldest})
     */
    private void keepDown(EntityPlayer player, int most) {
        this.pieces.removeIf(piece -> !piece.isAlive());
        this.tumbleweeds.removeIf(tumbleweed -> !tumbleweed.isAlive());
        final double keep = KEEP_RANGE * KEEP_RANGE;
        for (final Tumbleweed tumbleweed : this.tumbleweeds) {
            final double dx = tumbleweed.x() - player.posX, dz = tumbleweed.z() - player.posZ;
            if (dx * dx + dz * dz > keep)
                tumbleweed.requestFade();
        }
        for (final WindDebris piece : this.pieces) {
            final double dx = piece.x() - player.posX, dz = piece.z() - player.posZ;
            if (dx * dx + dz * dz > keep)
                piece.requestFade();
        }
        DebrisCap.fadeOldest(this.pieces, most);
    }

    /**
     * Reads again how open to the wind it is where each tumbleweed and a few pieces have got to: under a roof or into
     * a wood, the wind no longer has them
     */
    private void readExposures(World level) {
        for (final Tumbleweed tumbleweed : this.tumbleweeds)
            this.readExposure(level, tumbleweed);
        final int count = this.pieces.size();
        for (int i = 0; i < Math.min(EXPOSURE_READS, count); i++) {
            if (this.exposureNext >= count)
                this.exposureNext = 0;
            this.readExposure(level, this.pieces.get(this.exposureNext++));
        }
    }

    private void readExposure(World level, DebrisParticle particle) {
        this.pos.setPos(particle.x(), particle.y(), particle.z());
        if (level.isBlockLoaded(this.pos))
            particle.setExposure(Shelter.exposure(level, this.pos));
    }

    @Override
    protected long otherNanos() {
        return DebrisParticle.takeTickNanos();
    }

    /**
     * The most pieces about at once, fading ones counted
     */
    private static int most() {
        return Math.round(MAX_PIECES * density());
    }

    /**
     * The density setting, as a share of the most
     */
    private static float density() {
        return Math.min(100, Math.max(25, ModOptions.weatherOptions.windDebrisDensity)) / 100F;
    }

    @Override
    public void onConnect() {
        this.onDisconnect();
    }

    @Override
    public void onDisconnect() {
        this.forget();
    }

    /**
     * The game drops its particles with the world without ending them: kept, ours stayed alive in the lists (holding
     * the old world, and the cap, so no debris came in the next)
     */
    @Override
    public void onWorldEnd() {
        this.forget();
    }

    /**
     * Forgets every piece and what is queued for them
     */
    private void forget() {
        this.pieces.clear();
        this.tumbleweeds.clear();
        WindDebris.clearQueues();
        Tumbleweed.clearQueue();
        VortexDebris.clearThrown();
        DebrisParticle.takeTickNanos();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        if (!this.pieces.isEmpty() || !this.tumbleweeds.isEmpty())
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format("Wind debris: %d, tumbleweeds: %d", this.pieces.size(), this.tumbleweeds.size()));
    }
}
