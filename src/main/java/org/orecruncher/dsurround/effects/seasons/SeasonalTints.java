// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/SeasonalTints.java @ be9c70993e
// 26.x not taken: 6dab5682bf its tint source wrapper, color resolvers and leaf litter: 1.12.2's BlockColors.colorMultiplier is hooked (MixinBlockColors), BiomeColorHelper says which biome color a block asked for (MixinBiomeColorHelper), and 1.12.2 has no dry foliage
// 26.x not taken: 6dab5682bf its leaves known by tag: 1.12.2 has no leaves tag, so by material (Material.LEAVES)
// 26.x not taken: df1d939951 its section build samples for /dsprofile: 1.12.2's recordings have no section build events
// 26.x not taken: be9c7099 Sodium's own chunk builds: this line's counterpart, Celeritas, has no official builds and isn't tested here

package org.orecruncher.dsurround.effects.seasons;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.property.IExtendedBlockState;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.Lifetimes;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.BiomeTags;
import org.orecruncher.dsurround.registry.tags.BlockTags;
import org.orecruncher.dsurround.registry.tags.TagRegistry;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Seasonal colors where the game works out a block's tint ({@code BlockColors.colorMultiplier}, hooked by
 * MixinBlockColors), so blocks as chunks are built and the particles of breaking them follow. The block's own color
 * handler works out its color as before; which of the biome's colors it asked for along the way
 * ({@code BiomeColorHelper}, noted by MixinBiomeColorHelper) says what the block is: grass or leaves, a mod's included.
 * Leaves tinted with a fixed color (birch) are known by their material. Anything else (water, redstone) is passed on as
 * it is, and so is a color worked out for an item (no world or position).
 * <p>
 * Runs on the threads building chunks: it reads only what {@link #publish} last handed it, the palettes and tags
 * (replaced whole on a reload) and the world's biomes, which the game reads from those threads too.
 */
public final class SeasonalTints {

    /**
     * What tints look like now: whether leaves and grass change, and where in the year it is (26.x's record)
     */
    public static final class Look {
        public static final Look OFF = new Look(false, false, false, SeasonCalendar.Place.at(0D), null, false, false);

        private final boolean leaves;
        private final boolean grass;
        private final boolean thinning;
        private final SeasonCalendar.Place place;
        @Nullable
        private final World level;
        private final boolean seasonal;
        private final boolean falling;

        /**
         * @param leaves   leaves change color
         * @param grass    grass changes color
         * @param thinning leaves thin out: the setting, with leaves drawn with their gaps
         * @param place    where in the year, and any easing across a skipped season
         * @param level    the world it is for
         * @param seasonal whether the world has seasons
         * @param falling  more leaves fall as the trees thin, fewer from bare ones
         */
        public Look(boolean leaves, boolean grass, boolean thinning, SeasonCalendar.Place place, @Nullable World level,
                    boolean seasonal, boolean falling) {
            this.leaves = leaves;
            this.grass = grass;
            this.thinning = thinning;
            this.place = place;
            this.level = level;
            this.seasonal = seasonal;
            this.falling = falling;
        }

        public boolean leaves() {
            return this.leaves;
        }

        public boolean grass() {
            return this.grass;
        }

        public boolean thinning() {
            return this.thinning;
        }

        public SeasonCalendar.Place place() {
            return this.place;
        }

        @Nullable
        public World level() {
            return this.level;
        }

        public boolean seasonal() {
            return this.seasonal;
        }

        public boolean falling() {
            return this.falling;
        }

        public double position() {
            return this.place.position();
        }

        public boolean any() {
            return (this.leaves || this.grass || this.thinning) && this.seasonal && this.level != null;
        }

        /**
         * Whether chunks drawn with one look would be drawn differently with the other
         */
        public boolean differsFrom(Look other) {
            return this.leaves != other.leaves || this.grass != other.grass || this.thinning != other.thinning
                    || this.falling != other.falling || !this.place.equals(other.place) || this.level != other.level
                    || this.seasonal != other.seasonal;
        }

        /**
         * Whether both draw the same parts of chunks (colors, thinning, the world), differing at most in the place in
         * the year (or the falling leaves, which chunks don't draw): what {@link SeasonalSections} recorded under one
         * holds for the other
         */
        public boolean drawsAlike(Look other) {
            return this.any() && other.any() && this.leaves == other.leaves && this.grass == other.grass
                    && this.thinning == other.thinning && this.level == other.level && this.seasonal == other.seasonal;
        }
    }

    /**
     * The biome colors a block's color handler can ask for
     */
    public static final int GRASS = 1;
    public static final int FOLIAGE = 2;

    // What a block's color handler asked for, on this thread, while it works out its color. Set rather than counted,
    // so a handler that throws leaves nothing behind: a color worked out inside another's loses what the outer asked
    private static final class Call {
        int resolver;
        boolean active;
    }

    // The share of their turn a patch's leaves may come early or late, in sub-seasons, and a block's within its patch
    static final float PATCH_SHIFT = 0.6F;
    static final float BLOCK_SHIFT = 0.1F;
    // How much lighter or darker a block's autumn color can be than its patch's
    static final float BRIGHTNESS_SPREAD = 0.12F;
    // How much of the shade a fully bare leaf block no longer casts on the corners of the blocks around it
    static final float LEAF_SHADE_LIFT = 0.8F;

    private static final ThreadLocal<Call> CALL = ThreadLocal.withInitial(Call::new);

    // What a block state is, worked out once: whether it's leaves at all, never turns, and its palette
    private static final class Profile {
        final boolean leaves;
        final boolean evergreen;
        final LeafPalette palette;

        Profile(boolean leaves, boolean evergreen, LeafPalette palette) {
            this.leaves = leaves;
            this.evergreen = evergreen;
            this.palette = palette;
        }
    }

    @Lifetime(value = Lifetime.Scope.GAME, note = "by plain block state (getClean), one a registered state; emptied on a reload")
    private static final Map<IBlockState, Profile> PROFILES = new ConcurrentHashMap<>();
    // Whether a biome has seasons, 1 or 0
    // A connection's: a mod making its biomes for each world it joins (OTG) made new ones each time, and the old stayed
    private static final Lifetimes.Scoped<Map<Biome, Float>> BIOME_WEIGHTS =
            Lifetimes.perSession("Seasonal tints: biome weights", ConcurrentHashMap::new);

    // The profiles met last, by identity, ahead of PROFILES: a block state's hashCode hashes its whole property map
    // each call (1.12.2's StateImplementation keeps none), and the states of different blocks with the same properties
    // hash alike, so the map's bins had turned to trees. The leaf shade hook asks for every full block beside a block
    // drawn: it was a quarter of the chunk builders' time with seasons on (BENCHMARKS.md). A slot is an immutable
    // RecentProfile, so a thread reading it unsynchronized sees it whole; a slot lost to a race is only a miss.
    private static final int RECENT_SLOTS = 1024;
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "1024 slots of registered states; replaced on a reload")
    private static volatile RecentProfile[] recent = new RecentProfile[RECENT_SLOTS];

    private static final class RecentProfile {
        final IBlockState state;
        final Profile profile;

        RecentProfile(IBlockState state, Profile profile) {
            this.state = state;
            this.profile = profile;
        }
    }

    static {
        Lifetimes.watch("Seasonal tints: block profiles", PROFILES::size);
    }

    private static volatile Look look = Look.OFF;
    private static volatile SeasonalLeaves palettes = SeasonalLeaves.NONE;
    // The block states each of the palettes' block entries names, worked out as they load
    @Lifetime(value = Lifetime.Scope.GAME, note = "replaced as the configs load")
    private static volatile Map<String, Set<IBlockState>> paletteBlocks = Collections.emptyMap();
    private static volatile boolean failed;

    private SeasonalTints() {
    }

    public static Look look() {
        return look;
    }

    /**
     * Hands over how tints look from now on; chunks built after this use it
     */
    public static void publish(Look next) {
        look = next;
    }

    /**
     * New palettes or tags: what blocks were found to be is worked out again. Client thread.
     */
    public static void reset(@Nullable SeasonalLeaves leaves) {
        if (leaves != null) {
            Map<String, Set<IBlockState>> blocks = new ConcurrentHashMap<>();
            for (String entry : leaves.blocks().keySet())
                blocks.put(entry, Collections.unmodifiableSet(new java.util.HashSet<>(TagRegistry.statesOf(entry))));
            paletteBlocks = blocks;
            palettes = leaves;
        }
        recent = new RecentProfile[RECENT_SLOTS];
        PROFILES.clear();
        BIOME_WEIGHTS.drop();
    }

    public static SeasonalLeaves palettes() {
        return palettes;
    }

    /**
     * From MixinBlockColors, as a block's color is about to be worked out
     */
    public static void colorBegins() {
        if (!look.any())
            return;
        var call = CALL.get();
        call.resolver = 0;
        call.active = true;
    }

    /**
     * From MixinBiomeColorHelper, as one of the biome's colors is asked for at a position
     */
    public static void resolverAsked(int resolver) {
        if (!look.any())
            return;
        var call = CALL.get();
        if (call.active)
            call.resolver = resolver;
    }

    /**
     * From MixinBlockColors, the color a block's handler worked out, with the season's change
     */
    public static int colorEnds(int color, IBlockState state, @Nullable IBlockAccess world, @Nullable BlockPos pos) {
        var current = look;
        if (!current.any())
            return color;
        var call = CALL.get();
        int resolver = call.resolver;
        boolean active = call.active;
        call.active = false;
        call.resolver = 0;
        // No handler (-1, untinted), or a color for an item
        if (!active || failed || color == -1 || world == null || pos == null)
            return color;
        try {
            return (color & 0xFF000000) | seasonal(current, resolver, state, world, pos, color);
        } catch (RuntimeException e) {
            // Turned off rather than failing every block of every chunk
            failed = true;
            ModBase.log().error(String.format("Seasonal colors failed for %s at %s, and are off until the game restarts", state, pos), e);
            FailSafes.turnedOff(String.format("Seasonal colors failed for %s, and are off until the game restarts", state));
            return color;
        }
    }

    private static int seasonal(Look current, int resolver, IBlockState state, IBlockAccess world, BlockPos pos, int color) {
        final boolean leaves;
        if (resolver == GRASS) {
            // Recorded whether or not its part of the look is on now: the record holds for any place in the year
            SeasonalSections.touched(pos.getX(), pos.getY(), pos.getZ());
            if (!current.grass())
                return color & 0xFFFFFF;
            leaves = false;
        } else if (resolver == FOLIAGE || (resolver == 0 && profile(state).leaves)) {
            SeasonalSections.touched(pos.getX(), pos.getY(), pos.getZ());
            if (!current.leaves())
                return color & 0xFFFFFF;
            leaves = true;
        } else {
            return color & 0xFFFFFF;
        }

        float weight = biomeWeight(world, pos);
        if (weight <= 0F)
            return color & 0xFFFFFF;

        var place = current.place();
        int here = tint(leaves, color, state, pos, place.position(), weight);
        if (place.blend() <= 0F)
            return here;
        // Easing across a skipped season: toward the colors of the next season's start
        return blendColors(here, tint(leaves, color, state, pos, place.next(), weight), place.blend());
    }

    private static int blendColors(int from, int to, float share) {
        int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * share);
        int g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * share);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * share);
        return (r << 16) | (g << 8) | b;
    }

    private static int tint(boolean leaves, int color, IBlockState state, BlockPos pos, double position, float weight) {
        if (!leaves)
            return SeasonalColors.grass(color, position, weight);
        var profile = profile(state);
        if (profile.evergreen)
            return color & 0xFFFFFF;
        int x = pos.getX();
        int z = pos.getZ();
        long patch = LeafPatches.patch(x, z);
        long block = LeafPatches.block(x, pos.getY(), z);
        var palette = profile.palette;
        int autumn = LeafPatches.unit(block, 0) < palette.mix() ? palette.pick(block >>> 17) : palette.pick(patch >>> 33);
        float shift = (LeafPatches.unit(patch, 32) * 2F - 1F) * PATCH_SHIFT + (LeafPatches.unit(block, 16) * 2F - 1F) * BLOCK_SHIFT;
        float brightness = 1F + (LeafPatches.unit(block, 32) - 0.5F) * BRIGHTNESS_SPREAD;
        return SeasonalColors.leaves(color, position, autumn, shift, brightness, weight);
    }

    /**
     * The thinned copy of its textures a leaf block is drawn with (see {@link ThinnedLeaves}): 0 for none, up to
     * {@link LeafThinning#STAGES}, or {@link ThinnedLeaves#REMOVED} for a block inside a bare crown that is left out
     * (see {@link LeafThinning#removed}), its leaf neighbors read from {@code blocks}. Worked out once a block.
     */
    static int thinningStage(Look current, IBlockAccess blocks, IBlockState state, int x, int y, int z, BlockPos.MutableBlockPos scratch) {
        if (!current.thinning() || failed)
            return 0;
        var profile = profile(state);
        if (!profile.leaves || profile.evergreen)
            return 0;
        float shift = patchShift(x, z);
        float bareness = current.place().blended(p -> LeafThinning.bareness(p, shift));
        if (bareness <= 0F || biomeWeight(blocks, scratch.setPos(x, y, z)) <= 0F)
            return 0;
        long block = LeafPatches.block(x, y, z);
        if (bareness > LeafThinning.REMOVAL_FROM) {
            int neighbors = 0;
            for (var direction : EnumFacing.VALUES)
                if (profile(blocks.getBlockState(scratch.setPos(x + direction.getFrontOffsetX(), y + direction.getFrontOffsetY(), z + direction.getFrontOffsetZ()))).leaves)
                    neighbors++;
            if (LeafThinning.removed(bareness, neighbors, LeafPatches.unit(block, 40)))
                return ThinnedLeaves.REMOVED;
        }
        return LeafThinning.stage(bareness, LeafPatches.unit(block, 48));
    }

    /**
     * How much a leaf block shades the corners of the blocks around it (the game's ambient occlusion: 0.2 for a full
     * block, 1 for none), lighter as it thins: hidden and thinned leaves would otherwise still darken a trunk inside
     * the crown nearly to black
     */
    static float shadeBrightness(IBlockState state, IBlockAccess blocks, BlockPos pos, float shade) {
        var current = look;
        if (!current.thinning() || failed || shade >= 1F)
            return shade;
        var profile = profile(state);
        if (!profile.leaves || profile.evergreen)
            return shade;
        float shift = patchShift(pos.getX(), pos.getZ());
        float bareness = current.place().blended(p -> LeafThinning.bareness(p, shift));
        if (bareness <= 0F || biomeWeight(blocks, pos) <= 0F)
            return shade;
        return shade + (1F - shade) * bareness * LEAF_SHADE_LIFT;
    }

    /**
     * How much more often than the base rate leaves fall from a block now (see {@link LeafFall#season}): 1 for blocks
     * that never turn, in a biome without seasons, or without seasons. Client thread (display ticks).
     */
    public static float leafFall(IBlockState state, IBlockAccess world, BlockPos pos) {
        var current = look;
        if (!current.falling() || !current.seasonal() || failed)
            return 1F;
        var profile = profile(state);
        if (!profile.leaves || profile.evergreen || biomeWeight(world, pos) <= 0F)
            return 1F;
        float shift = patchShift(pos.getX(), pos.getZ());
        return current.place().blended(p -> LeafFall.season(p, shift));
    }

    /**
     * The most {@link #leafFall} can give for any leaves today: 1 outside the fall, when no patch is shedding
     */
    public static float leafFallMost() {
        var current = look;
        if (!current.falling() || !current.seasonal() || failed)
            return 1F;
        var place = current.place();
        float most = LeafFall.seasonMost(place.position(), PATCH_SHIFT);
        return place.blend() > 0F ? Math.max(most, LeafFall.seasonMost(place.next(), PATCH_SHIFT)) : most;
    }

    /**
     * How far a patch's leaves turn early (negative) or late, in sub-seasons
     */
    static float patchShift(int x, int z) {
        return (LeafPatches.unit(LeafPatches.patch(x, z), 32) * 2F - 1F) * PATCH_SHIFT;
    }

    static boolean isTurningLeaves(IBlockState state) {
        var profile = profile(state);
        return profile.leaves && !profile.evergreen;
    }

    /**
     * The profile of a state's plain form: a mod's leaves with unlisted properties (connected textures, Forestry's)
     * come as a new extended state each time the color hook or a chunk build asks, which as keys grew the map all
     * session and held their chunk caches, and their worlds, in it
     */
    private static Profile profile(IBlockState state) {
        var clean = state instanceof IExtendedBlockState ? ((IExtendedBlockState) state).getClean() : state;
        var slots = recent;
        int slot = System.identityHashCode(clean) & (RECENT_SLOTS - 1);
        var met = slots[slot];
        if (met != null && met.state == clean)
            return met.profile;
        var found = profileOf(clean);
        // Into the slots read above: after a reload's new ones, a profile worked out before it goes nowhere
        slots[slot] = new RecentProfile(clean, found);
        return found;
    }

    private static Profile profileOf(IBlockState clean) {
        // Looked up first: Java 8's computeIfAbsent locks the key's bin even when the key is there (Java 9 added the
        // fast path), and every chunk builder asks for the same few leaves and grass, block after block
        var known = PROFILES.get(clean);
        if (known != null)
            return known;
        return PROFILES.computeIfAbsent(clean, s -> {
            var tags = RegistryManager.TAGS;
            boolean leaves = s.getMaterial() == Material.LEAVES;
            boolean evergreen = tags != null && tags.is(BlockTags.EVERGREEN_LEAVES, s);
            var blocks = paletteBlocks;
            var palette = palettes.paletteFor(entry -> {
                var states = blocks.get(entry);
                return states != null && states.contains(s);
            }, tag -> tags != null && tags.is(tag, s));
            return new Profile(leaves, evergreen, palette);
        });
    }

    /**
     * Whether a biome has seasons, 1 or 0, as the season's temperature does: neither too warm nor snowy, and not
     * opted out by the no_seasonal_tint biome tag
     */
    static float biomeWeight(IBlockAccess world, BlockPos pos) {
        var biome = world.getBiome(pos);
        var weights = BIOME_WEIGHTS.get();
        // Looked up first, as profile's
        var known = weights.get(biome);
        if (known != null)
            return known;
        return weights.computeIfAbsent(biome, b -> {
            var library = RegistryManager.TAGS;
            var id = b.getRegistryName();
            boolean opted = library != null && id != null && library.is(BiomeTags.NO_SEASONAL_TINT, id);
            return !opted && SeasonCalendar.hasSeasons(b.getDefaultTemperature()) ? 1F : 0F;
        });
    }

    static boolean isFailed() {
        return failed;
    }
}
