// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/WorldActorHandler.java @ 29be495193


package org.orecruncher.dsurround.processing;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.config.ActorEntry;
import org.orecruncher.dsurround.config.ActorKind;
import org.orecruncher.dsurround.effects.actors.ActorPath;
import org.orecruncher.dsurround.effects.actors.ActorSpawns;
import org.orecruncher.dsurround.effects.actors.Apparition;
import org.orecruncher.dsurround.effects.actors.ApparitionPath;
import org.orecruncher.dsurround.effects.actors.ApparitionRenderer;
import org.orecruncher.dsurround.effects.actors.Firespout;
import org.orecruncher.dsurround.effects.actors.GroundVortex;
import org.orecruncher.dsurround.effects.actors.IActor;
import org.orecruncher.dsurround.effects.actors.VortexPath;
import org.orecruncher.dsurround.effects.actors.Waterspout;
import org.orecruncher.dsurround.effects.actors.Wisp;
import org.orecruncher.dsurround.effects.actors.WispPath;
import org.orecruncher.dsurround.effects.actors.WorldSeed;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.sound.SoundFactory;
import org.orecruncher.dsurround.runtime.weather.UpperWind;
import org.orecruncher.dsurround.runtime.weather.Wind;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * World actors: things that move through the world on their own for a while, such as dust devils, which every player
 * nearby sees alike. Where and when one may start comes from the world's seed and the game time ({@link ActorSpawns});
 * whether it does, from the biome there (its {@code actors} in {@code biomes.json}: a chance against the plan's roll,
 * and conditions) and from the ground. Each chance is looked at once, as it comes in range, and one already part way
 * through its life is started there.
 * <p>
 * The conditions are evaluated where the player is, as the biome's sounds are: weather and time of day are the same
 * for everyone, but a script on the player's own state would make players disagree.
 * <p>
 * What each kind is (its path, sound, config switch, where its ground is and how one is made) is a row of
 * {@link #types}: a new kind is a row there and its class. The 26.x line's, on 1.12.2: its seed is
 * {@link WorldSeed}'s, its heightmap the precipitation height, a roofed dimension one without sky light.
 */
public class WorldActorHandler extends EffectHandlerBase {

    // How far from the player actors are started, and kept, in blocks, unless their kind says nearer
    static final int RANGE = 160;
    private static final int KEEP_RANGE = RANGE + 32;
    // Under a roof (the Nether's) wisps are met nearer: past this its cliffs and pillars hide them, and their ground is
    // looked for near the player's height, which a far part of a valley isn't at
    static final int ROOFED_WISP_RANGE = 64;
    private static final int ROOFED_WISP_KEEP_RANGE = 80;
    // An apparition is only met near: in a dark forest one farther off would be behind the trees, and as there are only
    // a few at a time, it would keep a nearer one from starting. One left behind comes back when the player is near again.
    static final int APPARITION_RANGE = 48;
    private static final int APPARITION_KEEP_RANGE = 64;
    // Up to three in a cell, the second and third less likely, as a share of the biome's chance; three at most at once
    @Lifetime(Lifetime.Scope.GAME)
    static final List<Float> APPARITION_SHARES = Collections.unmodifiableList(Arrays.asList(1F, 0.5F, 0.25F));
    static final int APPARITION_MOST = 3;
    // How often chances are looked at, in ticks
    private static final int CHECK_TICKS = 20;
    // Where a summoned one starts, ahead of the player, in blocks
    private static final double SUMMON_AHEAD = 16D;

    @Nullable
    private static WorldActorHandler instance;

    /**
     * How a summons went
     */
    public enum Summoned {
        STARTED,
        // The kind is turned off, in the config or in this dimension
        OFF,
        // Nowhere for one ahead of the player: a waterspout needs open water, a firespout open lava
        NO_PLACE
    }

    /**
     * Whether one can start at a place
     */
    @FunctionalInterface
    interface Placement {
        boolean canStart(World level, double x, double z);
    }

    /**
     * The height of the ground one stands on in a column, for the biome there
     */
    @FunctionalInterface
    interface Ground {
        int y(World level, int x, int z);
    }

    /**
     * One's whole life, from where it starts, its seed and the day's wind
     */
    @FunctionalInterface
    interface PathMaker<P extends ActorPath> {
        P make(double x, double z, long seed, float windHeading);
    }

    /**
     * Makes one, where it can start; null if it can't after all
     */
    @FunctionalInterface
    interface Maker<P extends ActorPath> {
        @Nullable
        IActor make(World level, P path, int age, Biome biome, @Nullable SoundFactory sound);
    }

    /**
     * What a kind of actor is. A class, not the 26.x line's record (Jabel can't compile records).
     */
    static final class Type<P extends ActorPath> {
        // The longest one lives, in ticks
        final int maxLifetime;
        // How its life is worked out
        final PathMaker<P> path;
        // The sound factory that follows it, if any
        @Nullable
        final ResourceLocation sound;
        // Its switch in the config
        final BooleanSupplier enabled;
        // Whether /dsactor starts one wherever the player looks, for testing, rather than only where one could start
        final boolean summonsAnywhere;
        final Placement placement;
        final Ground ground;
        final Maker<P> maker;
        // How far from the player one is started, and kept (past it, it is dropped, to start again when the player
        // comes back within range), in blocks, in the open and under a roof
        final int range;
        final int keepRange;
        final int roofedRange;
        final int roofedKeepRange;
        // Its chances in a cell in a slot, each a share of the biome's chance: one, for most kinds
        final List<Float> shares;
        // How many there may be at once
        final int most;

        Type(int maxLifetime, PathMaker<P> path, @Nullable ResourceLocation sound, BooleanSupplier enabled,
             boolean summonsAnywhere, Placement placement, Ground ground, Maker<P> maker) {
            this(maxLifetime, path, sound, enabled, summonsAnywhere, placement, ground, maker, RANGE, KEEP_RANGE,
                    RANGE, KEEP_RANGE);
        }

        Type(int maxLifetime, PathMaker<P> path, @Nullable ResourceLocation sound, BooleanSupplier enabled,
             boolean summonsAnywhere, Placement placement, Ground ground, Maker<P> maker, int range, int keepRange,
             int roofedRange, int roofedKeepRange) {
            this(maxLifetime, path, sound, enabled, summonsAnywhere, placement, ground, maker, range, keepRange,
                    Collections.singletonList(1F), Integer.MAX_VALUE, roofedRange, roofedKeepRange);
        }

        Type(int maxLifetime, PathMaker<P> path, @Nullable ResourceLocation sound, BooleanSupplier enabled,
             boolean summonsAnywhere, Placement placement, Ground ground, Maker<P> maker, int range, int keepRange,
             List<Float> shares, int most, int roofedRange, int roofedKeepRange) {
            this.maxLifetime = maxLifetime;
            this.path = path;
            this.sound = sound;
            this.enabled = enabled;
            this.summonsAnywhere = summonsAnywhere;
            this.placement = placement;
            this.ground = ground;
            this.maker = maker;
            this.range = range;
            this.keepRange = keepRange;
            this.roofedRange = roofedRange;
            this.roofedKeepRange = roofedKeepRange;
            this.shares = shares;
            this.most = most;
        }

        // How far one is started from the player in a level, and kept, in blocks
        int range(World level) {
            return isRoofed(level) ? this.roofedRange : this.range;
        }

        int keepRange(World level) {
            return isRoofed(level) ? this.roofedKeepRange : this.keepRange;
        }
    }

    @Lifetime(Lifetime.Scope.GAME)
    private final Map<ActorKind, Type<?>> types = new EnumMap<>(ActorKind.class);
    // The longest any actor lives, in slots, so chances from slots before it can still be running
    private final int lifetimeSlots;
    @Lifetime(value = Lifetime.Scope.WORLD, note = "capped by kind; cleared in onWorldEnd and on disconnect")
    private final List<IActor> actors = new ArrayList<>();
    // The kinds whose actor has thrown ticking, said once each
    @Lifetime(Lifetime.Scope.GAME)
    private final EnumSet<ActorKind> failedKinds = EnumSet.noneOf(ActorKind.class);
    // The chance each running actor started from, by actor; summoned ones have none
    @Lifetime(value = Lifetime.Scope.WORLD, note = "removed with its actor; cleared in onWorldEnd and on disconnect")
    private final Map<IActor, Long> chances = new IdentityHashMap<>();
    // The chances looked at, by key, with the slot they were in, to forget them once past
    @Lifetime(value = Lifetime.Scope.WORLD, note = "past slots pruned at each check; cleared in onWorldEnd and on disconnect")
    private final Long2LongOpenHashMap seen = new Long2LongOpenHashMap();
    // The paths of chances begun but not yet looked at (out of reach, or their kind full), by key, so each check
    // doesn't work them out again; forgotten with their slot, as seen ones are
    @Lifetime(value = Lifetime.Scope.WORLD, note = "past slots pruned at each check; cleared in onWorldEnd and on disconnect")
    private final Long2ObjectOpenHashMap<Pending> pending = new Long2ObjectOpenHashMap<>();
    // How many of each kind are running, kept as they start and are dropped
    private final int[] counts = new int[ActorKind.values().length];
    // The world they are in, held weakly so a world left isn't kept in memory
    private WeakReference<World> level = new WeakReference<>(null);

    public WorldActorHandler() {
        super("World Actors");
        instance = this;

        // A dust devil's dust is the biome's
        this.types.put(ActorKind.DUST_DEVIL, new Type<>(VortexPath.DUST_DEVIL.maxLifetime(), vortex(VortexPath.DUST_DEVIL), soundOf("dust_devil"), () -> ModOptions.worldActorOptions.enableDustDevils, true,
                (level, x, z) -> GroundVortex.canStart(GroundVortex.DUST_DEVIL, level, x, z), WorldActorHandler::heightmap,
                (level, path, age, biome, sound) -> new GroundVortex(GroundVortex.DUST_DEVIL, path, age, BiomeUtil.getBiomeData(biome).getDustColor().rgb() & 0xFFFFFF, sound)));
        this.types.put(ActorKind.SNOWSPOUT, new Type<>(VortexPath.SNOWSPOUT.maxLifetime(), vortex(VortexPath.SNOWSPOUT), soundOf("snowspout"), () -> ModOptions.worldActorOptions.enableSnowspouts, true,
                (level, x, z) -> GroundVortex.canStart(GroundVortex.SNOWSPOUT, level, x, z), WorldActorHandler::heightmap,
                (level, path, age, biome, sound) -> new GroundVortex(GroundVortex.SNOWSPOUT, path, age, GroundVortex.SNOW_COLOR, sound)));
        // As tall as from the water to the clouds
        this.types.put(ActorKind.WATERSPOUT, new Type<>(VortexPath.WATERSPOUT.maxLifetime(), vortex(VortexPath.WATERSPOUT), soundOf("waterspout"), () -> ModOptions.worldActorOptions.enableWaterspouts, false,
                Waterspout::canStart, WorldActorHandler::heightmap,
                (level, path, age, biome, sound) -> {
                    var surface = heightmap(level, Mth.floor(path.x(age)), Mth.floor(path.z(age)));
                    return new Waterspout(path.withHeight(Waterspout.height(surface, EnvironState.getDimensionInfo().getCloudHeight())), age, sound);
                }));
        // Under the Nether's roof, its biome is the lava's, not the roof's
        this.types.put(ActorKind.FIRESPOUT, new Type<>(VortexPath.FIRESPOUT.maxLifetime(), vortex(VortexPath.FIRESPOUT), soundOf("firespout"), () -> ModOptions.worldActorOptions.enableFirespouts, false,
                Firespout::canStart,
                (level, x, z) -> {
                    var surface = Firespout.lavaSurface(level, x, z);
                    return surface == Integer.MIN_VALUE ? heightmap(level, x, z) : surface;
                },
                (level, path, age, biome, sound) -> new Firespout(path, age, sound)));
        // Silent; soul fire under the Nether's roof, a marsh light anywhere else
        this.types.put(ActorKind.WISP, new Type<>(WispPath.MAX_LIFETIME, (x, z, seed, wind) -> WispPath.of(x, z, seed), null, () -> ModOptions.worldActorOptions.enableWisps, true,
                Wisp::canStart,
                (level, x, z) -> {
                    var ground = Wisp.ground(level, x, z);
                    return ground == Integer.MIN_VALUE ? heightmap(level, x, z) : ground;
                },
                (level, path, age, biome, sound) -> new Wisp(path, age, isRoofed(level) ? Wisp.SOUL : Wisp.MARSH),
                RANGE, KEEP_RANGE, ROOFED_WISP_RANGE, ROOFED_WISP_KEEP_RANGE));
        // Silent, scary content, and a few at a time: drawn by ApparitionRenderer, so not under a shader pack
        this.types.put(ActorKind.APPARITION, new Type<>(ApparitionPath.MAX_LIFETIME, (x, z, seed, wind) -> ApparitionPath.of(x, z, seed), null,
                () -> ModOptions.worldActorOptions.enableApparitions && ModOptions.scaryContent.allowScaryContent && ApparitionRenderer.isUsable(), true,
                Apparition::canStart,
                (level, x, z) -> {
                    var ground = Apparition.ground(level, x, z);
                    return ground == null ? heightmap(level, x, z) : ground.getY();
                },
                (level, path, age, biome, sound) -> Apparition.create(level, path, age),
                APPARITION_RANGE, APPARITION_KEEP_RANGE, APPARITION_SHARES, APPARITION_MOST, APPARITION_RANGE, APPARITION_KEEP_RANGE));

        this.lifetimeSlots = ceilDiv(this.types.values().stream().mapToInt(t -> t.maxLifetime).max().orElse(0),
                ActorSpawns.SLOT_TICKS);
    }

    /**
     * The handler, once the effect manager has made it; null before
     */
    @Nullable
    public static WorldActorHandler instance() {
        return instance;
    }

    /**
     * Ticks an actor: one that throws (a mod's block under a vortex, an apparition's path over one) is taken as over,
     * so it is dropped and its chance isn't started again, logged once a kind
     *
     * @return whether it goes on
     */
    private boolean ticked(@Nonnull final IActor actor, @Nonnull final WorldClient level, final float particles) {
        try {
            return actor.tick(level, particles);
        } catch (final VirtualMachineError fatal) {
            throw fatal;
        } catch (final Throwable t) {
            if (this.failedKinds.add(actor.kind())) {
                ModBase.log().error(String.format("A world actor (%s) failed and was dropped (logged once a kind)",
                        actor.kind()), t);
                FailSafes.logged(String.format("A world actor (%s) failed and was dropped: %s", actor.kind(), t));
            }
            return false;
        }
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final World world = player.getEntityWorld();
        if (!(world instanceof WorldClient) || !this.enabled()) {
            this.clear();
            return;
        }
        final WorldClient clientLevel = (WorldClient) world;
        this.follow(clientLevel);

        final float particles = particleShare(Minecraft.getMinecraft().gameSettings.particleSetting);
        this.actors.removeIf(actor -> {
            // Ticked inside the predicate, so a throw would leave it part way: the bookkeeping already done for the
            // actors before it (their counts, their chances), with the list unchanged, and the same throw next tick
            boolean over = !this.ticked(actor, clientLevel, particles);
            if (!over && this.inRange(player, actor.x(), actor.z(), this.types.get(actor.kind()).keepRange(clientLevel))
                    && this.kindEnabled(actor.kind()))
                return false;
            var chance = this.chances.remove(actor);
            // Left behind or switched off, not over: its chance is looked at again, so coming back (or switching it
            // back on) finds it part way through its life, where everyone else sees it. One that is over, or broke
            // up early (or is breaking up), stays looked at, or it would start again, whole.
            if (!over && !actor.isEnding() && chance != null)
                this.seen.remove((long) chance);
            this.counts[actor.kind().ordinal()]--;
            return true;
        });
        this.makeRoom(clientLevel);

        final long time = clientLevel.getTotalWorldTime();
        if (time % CHECK_TICKS == 0)
            this.lookForNew(clientLevel, player, time);
    }

    // Apparitions don't stand in one another: two that meet are nudged apart
    private void makeRoom(World level) {
        if (this.count(ActorKind.APPARITION) < 2)
            return;
        var apparitions = new ArrayList<Apparition>(APPARITION_MOST);
        for (var actor : this.actors)
            if (actor instanceof Apparition)
                apparitions.add((Apparition) actor);
        Apparition.makeRoom(level, apparitions);
    }

    private void lookForNew(World level, EntityPlayer player, long time) {
        long slot = ActorSpawns.slotOf(time);
        this.seen.long2LongEntrySet().removeIf(entry -> entry.getLongValue() < slot - this.lifetimeSlots);
        this.pending.long2ObjectEntrySet().removeIf(entry -> entry.getValue().slot < slot - this.lifetimeSlots);

        final long worldSeed = WorldSeed.of(level);
        final int minX = ActorSpawns.cellOf(player.posX - RANGE), maxX = ActorSpawns.cellOf(player.posX + RANGE);
        final int minZ = ActorSpawns.cellOf(player.posZ - RANGE), maxZ = ActorSpawns.cellOf(player.posZ + RANGE);
        for (var kind : ActorKind.values()) {
            if (!this.kindEnabled(kind))
                continue;
            final int chances = this.types.get(kind).shares.size();
            for (long s = slot - this.lifetimeSlots; s <= slot; s++)
                for (int cx = minX; cx <= maxX; cx++)
                    for (int cz = minZ; cz <= maxZ; cz++)
                        for (int i = 0; i < chances; i++)
                            this.consider(level, player, time, s, ActorSpawns.plan(worldSeed, cx, cz, s, kind, i));
        }
    }

    private void consider(World level, EntityPlayer player, long time, long slot, ActorSpawns.Plan plan) {
        if (time < plan.startTick() || this.seen.containsKey(plan.key()))
            return;
        this.consider(this.types.get(plan.kind()), level, player, time, slot, plan);
    }

    @SuppressWarnings("unchecked")
    private <P extends ActorPath> void consider(Type<P> type, World level, EntityPlayer player, long time, long slot, ActorSpawns.Plan plan) {
        // As many of its kind as there may be: looked at again later
        if (this.count(plan.kind()) >= type.most)
            return;
        var known = this.pending.get(plan.key());
        P path;
        if (known != null)
            path = (P) known.path;
        else {
            path = type.path.make(plan.x(), plan.z(), plan.seed(), windHeading(plan.startTick()));
            this.pending.put(plan.key(), new Pending(path, slot));
        }
        int age = (int) (time - plan.startTick());
        if (age >= path.lifetime()) {
            this.markSeen(plan.key(), slot);
            return;
        }
        // Not yet in reach, or its ground not yet loaded: looked at again later
        double x = path.x(age), z = path.z(age);
        if (!this.inRange(player, x, z, type.range(level)) || !isLoaded(level, x, z))
            return;

        this.markSeen(plan.key(), slot);
        var biome = biomeAt(type, level, x, z);
        final ActorEntry entry = BiomeUtil.getBiomeData(biome).getActor(plan.kind());
        if (entry == null || plan.roll() >= entry.chance() * type.shares.get(plan.index()) || !entry.matches()
                || !type.placement.canStart(level, x, z))
            return;
        this.start(type, level, path, age, biome, plan.key());
    }

    /**
     * Starts one ahead of the player, whatever the biome and weather, for testing
     *
     * @param seed    its path's seed (size, course, life), so the same seed summons the same one again
     * @param bearing the compass bearing it drifts toward, in degrees clockwise from north, or null for the day's wind.
     *                The day is the world's total time's, which goes on while the time of day is held: a bench scene
     *                gives a bearing, or each launch's ones drift another way
     * @return how it went
     */
    public Summoned summon(@Nonnull final EntityPlayer player, @Nonnull final ActorKind kind, final long seed,
            @Nullable final Float bearing) {
        final World level = player.getEntityWorld();
        if (!(level instanceof WorldClient) || !this.enabled() || !this.kindEnabled(kind))
            return Summoned.OFF;
        this.follow(level);
        final Type<?> type = this.types.get(kind);
        // As many as there may be already: a summoned one takes the place of one of them
        if (this.count(kind) >= type.most)
            for (int i = 0; i < this.actors.size(); i++) {
                var actor = this.actors.get(i);
                if (actor.kind() == kind) {
                    this.actors.remove(i);
                    this.chances.remove(actor);
                    this.counts[kind.ordinal()]--;
                    break;
                }
            }
        final Vec3d look = player.getLookVec();
        var length = Math.max(1e-3D, Math.sqrt(look.x * look.x + look.z * look.z));
        final double x = player.posX + look.x / length * SUMMON_AHEAD;
        final double z = player.posZ + look.z / length * SUMMON_AHEAD;
        final float heading = bearing != null ? Wind.angleFor(bearing) : windHeading(level.getTotalWorldTime());
        return this.summon(type, level, x, z, seed, heading);
    }

    private <P extends ActorPath> Summoned summon(Type<P> type, World level, double x, double z, long seed, float heading) {
        if (!isLoaded(level, x, z) || (!type.summonsAnywhere && !type.placement.canStart(level, x, z)))
            return Summoned.NO_PLACE;
        final P path = type.path.make(x, z, seed, heading);
        return this.start(type, level, path, 0, biomeAt(type, level, x, z), null) ? Summoned.STARTED : Summoned.NO_PLACE;
    }

    private <P extends ActorPath> boolean start(Type<P> type, World level, P path, int age, Biome biome, @Nullable Long chance) {
        final SoundFactory sound = type.sound == null || RegistryManager.SOUND == null ? null
                : RegistryManager.SOUND.getSoundFactory(type.sound);
        final IActor actor = type.maker.make(level, path, age, biome, sound);
        if (actor == null)
            return false;
        this.actors.add(actor);
        this.counts[actor.kind().ordinal()]++;
        if (chance != null)
            this.chances.put(actor, chance);
        return true;
    }

    private static Biome biomeAt(Type<?> type, World level, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        return BiomeUtil.biomeAt(level, new BlockPos(bx, type.ground.y(level, bx, bz), bz));
    }

    private static PathMaker<VortexPath> vortex(VortexPath.Shape shape) {
        return (x, z, seed, wind) -> VortexPath.of(shape, x, z, seed, wind);
    }

    /**
     * The top of a column, as the 26.x line's motion blocking heightmap: the precipitation height
     */
    static int heightmap(World level, int x, int z) {
        return level.getPrecipitationHeight(new BlockPos(x, 0, z)).getY();
    }

    /**
     * Whether a dimension has a roof (the Nether): 1.12.2 has no ceiling flag, a dimension without sky light has one
     */
    static boolean isRoofed(World level) {
        return !level.provider.hasSkyLight();
    }

    private static boolean isLoaded(World level, double x, double z) {
        return level.isBlockLoaded(new BlockPos(Mth.floor(x), 0, Mth.floor(z)));
    }

    // The way the wind blows on the day one starts
    private static float windHeading(long startTick) {
        return UpperWind.heading(UpperWind.dayOf(startTick));
    }

    /**
     * Draws what isn't made of particles (apparitions), as each is at this frame
     */
    @SubscribeEvent
    public void render(@Nonnull final RenderWorldLastEvent event) {
        if (this.count(ActorKind.APPARITION) == 0)
            return;
        var poses = new ArrayList<Apparition.Pose>(APPARITION_MOST);
        for (var actor : this.actors)
            if (actor instanceof Apparition)
                poses.add(((Apparition) actor).pose(event.getPartialTicks()));
        var view = Minecraft.getMinecraft().getRenderManager();
        ApparitionRenderer.draw(poses, view.viewerPosX, view.viewerPosY, view.viewerPosZ);
    }

    /**
     * How many there are now, of a kind
     */
    public long count(@Nonnull final ActorKind kind) {
        return this.counts[kind.ordinal()];
    }

    /**
     * Whether a kind can start at all: this line has it, and it is turned on
     */
    public boolean hasKind(@Nonnull final ActorKind kind) {
        return this.types.containsKey(kind);
    }

    private boolean enabled() {
        return ModOptions.worldActorOptions.enableWorldActors && EnvironState.getDimensionInfo().worldActors();
    }

    private boolean kindEnabled(ActorKind kind) {
        final Type<?> type = this.types.get(kind);
        return type != null && type.enabled.getAsBoolean();
    }

    private boolean inRange(EntityPlayer player, double x, double z, int range) {
        final double dx = x - player.posX, dz = z - player.posZ;
        return dx * dx + dz * dz <= (double) range * range;
    }

    /**
     * The share of an actor's particles the game's Particles option allows (0 all, 1 decreased, 2 minimal)
     */
    static float particleShare(int setting) {
        switch (setting) {
            case 0:
                return 1F;
            case 1:
                return 0.4F;
            default:
                return 0F;
        }
    }

    private static int ceilDiv(int x, int y) {
        return -Math.floorDiv(-x, y);
    }

    // The level the actors are in; a new one is a fresh start (onWorldEnd)
    private void follow(World level) {
        if (level != this.level.get())
            this.level = new WeakReference<>(level);
    }

    private void markSeen(long key, long slot) {
        this.seen.put(key, slot);
        this.pending.remove(key);
    }

    // A chance's path, worked out once, and the slot it is in
    private static final class Pending {
        final ActorPath path;
        final long slot;

        Pending(ActorPath path, long slot) {
            this.path = path;
            this.slot = slot;
        }
    }

    private void clear() {
        this.actors.clear();
        this.chances.clear();
        this.seen.clear();
        this.pending.clear();
        Arrays.fill(this.counts, 0);
        this.level = new WeakReference<>(null);
    }

    @Override
    public void onWorldEnd() {
        this.clear();
    }

    @Override
    public void onDisconnect() {
        this.clear();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        if (!this.actors.isEmpty())
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format("World actors: %d (%s)", this.actors.size(),
                    Arrays.stream(ActorKind.values()).filter(this::hasKind)
                            .map(kind -> kind.getName() + " " + this.count(kind)).collect(Collectors.joining(", "))));
    }

    /**
     * The id of a kind's sound factory: {@code dsurround:actor/<name>}
     */
    static ResourceLocation soundOf(String name) {
        return new ResourceLocation(ModInfo.RESOURCE_ID, "actor/" + name);
    }
}
