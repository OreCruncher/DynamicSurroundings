// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/BurningEntities.java @ 2c6c7d8244
// 26.x not taken: 2c6c7d82 the entity info cache cleared as the level ends: entity effects are a capability of each entity here, with no cache by id

package org.orecruncher.dsurround.effects.entity;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.entity.Entity;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The entities whose fire {@link BurningEffect} draws, by id, so vanilla's fire sheets are left off for them and only
 * them (the render hook in {@code MixinRender} asks). Everyone else, past the effect range for instance, keeps
 * vanilla's. Client thread only: effects tick and entities render there.
 * <p>
 * Each entity is marked with the tick its effect last drew for it, and counts for that tick and the next. The 26.x
 * line's effects are told when they stop (its {@code deactivate}); 1.12.2's are dropped without a word, by range,
 * a reload or the entity going, so a mark that isn't renewed lapses instead, and vanilla's fire is back a tick later.
 */
public final class BurningEntities {

    // Fastutil 7.1, the game's: no getOrDefault
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "the mobs burning now: those not marked last tick swept; emptied on disconnect")
    private static final Int2IntOpenHashMap MARKED = new Int2IntOpenHashMap();
    // The last tick anything was marked, and whether the render hook has been seen to run: without it vanilla's fire
    // can't be left off, and both together would be too much
    private static int lastTick = Integer.MIN_VALUE;
    private static boolean hooked;
    private static boolean failed;

    static {
        MARKED.defaultReturnValue(Integer.MIN_VALUE);
    }

    private BurningEntities() {
    }

    /**
     * Marks an entity whose fire the mod draws this tick
     */
    static void mark(int entityId, int tick) {
        if (tick != lastTick) {
            lastTick = tick;
            // Those not marked last tick or this have lapsed
            for (ObjectIterator<Int2IntMap.Entry> it = MARKED.int2IntEntrySet().iterator(); it.hasNext(); )
                if (!current(it.next().getIntValue(), tick))
                    it.remove();
        }
        MARKED.put(entityId, tick);
    }

    private static boolean current(int marked, int now) {
        return marked == now || marked == now - 1;
    }

    /**
     * Whether the mod draws this entity's fire in place of vanilla's at this tick
     */
    public static boolean drawsFireOf(int entityId, int now) {
        if (MARKED.isEmpty())
            return false;
        int marked = MARKED.get(entityId);
        return marked != Integer.MIN_VALUE && current(marked, now);
    }

    /**
     * How many entities' fire the mod draws at this tick, for diagnostics
     */
    public static int count(int now) {
        int count = 0;
        for (Int2IntMap.Entry e : MARKED.int2IntEntrySet())
            if (current(e.getIntValue(), now))
                count++;
        return count;
    }

    /**
     * Whether vanilla draws an entity's fire: the render hook's question, asked for every entity drawn. Notes that the
     * hook runs; adds the light of a fire the mod draws. Should it throw, it is logged once and vanilla's fire is drawn
     * from then on (the mod draws none: {@link #isHooked()} is false again), until a restart.
     *
     * @param burning whether vanilla would draw its fire
     */
    public static boolean vanillaFire(Entity entity, boolean burning, float partialTick) {
        if (failed)
            return burning;
        hooked = true;
        if (!burning)
            return false;
        try {
            if (!drawsFireOf(entity.getEntityId(), EnvironState.getTickCounter()))
                return true;
            // Should the light fail, the fire is still the mod's for this frame
            BurningLight.add(entity, partialTick);
            return false;
        } catch (final VirtualMachineError fatal) {
            throw fatal;
        } catch (final Throwable t) {
            failed = true;
            hooked = false;
            ModBase.log().error("Leaving vanilla's fire off burning mobs failed; the game's own fire is drawn until a restart", t);
            FailSafes.turnedOff("Leaving vanilla's fire off burning mobs failed; the game's own fire is drawn until a restart");
            return true;
        }
    }

    /**
     * Whether the render hook has been seen to run, so vanilla's fire can be left off
     */
    static boolean isHooked() {
        return hooked;
    }

    /**
     * Forgets every mark, as on leaving a world; for the tests too
     */
    static void clear() {
        MARKED.clear();
        lastTick = Integer.MIN_VALUE;
    }
}
