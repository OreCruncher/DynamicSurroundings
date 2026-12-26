// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/debris/DebrisMotionTests.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.effects.debris.DebrisMotion.State;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how debris moves: carried, let down, lying, floating and fading, over flat ground at height 0
 */
public class DebrisMotionTests {

    // A full storm's steady wind, in blocks a tick (Wind.MAX_SPEED): a strength's wind blows at that times the strength
    private static final float FULL_WIND = 0.25F;

    /**
     * A piece over flat ground at height 0, blown east
     */
    private static final class Piece {
        final DebrisMotion motion;
        float x;
        float y;
        float maxY;

        Piece(DebrisKind kind, State state, long seed, float y) {
            this.motion = new DebrisMotion(kind, state, seed, 0F, 0F, 0F);
            this.y = y;
            this.maxY = y;
        }

        void tick(float strength) {
            this.tick(strength * FULL_WIND, 0F, strength);
        }

        void tick(float windX, float windZ, float strength) {
            this.motion.step(windX, windZ, strength, 1F, this.y);
            float dy = this.motion.yd();
            boolean onGround = false;
            if (this.y + dy <= 0F && dy < 0F) {
                dy = -this.y;
                onGround = true;
            }
            this.y += dy;
            this.x += this.motion.xd();
            this.maxY = Math.max(this.maxY, this.y);
            this.motion.moved(onGround, false, false);
        }
    }

    @Test
    void inTheAirItIsCarriedAtItsKindsShareOfTheWind() {
        for (var kind : DebrisKind.values()) {
            var piece = new Piece(kind, State.AIRBORNE, 7L, 1F);
            float sum = 0F;
            for (int t = 0; t < 400; t++) {
                piece.tick(2F);
                if (t >= 200)
                    sum += piece.motion.xd();
            }
            float expected = 2F * FULL_WIND * kind.carry();
            assertEquals(expected, sum / 200F, expected * 0.25F, kind.name());
        }
    }

    @Test
    void itWandersToEitherSideOfTheWind() {
        var piece = new Piece(DebrisKind.PETALS, State.AIRBORNE, 11L, 2F);
        float least = Float.MAX_VALUE, most = -Float.MAX_VALUE;
        for (int t = 0; t < 400; t++) {
            piece.tick(1F);
            if (t >= 100) {
                least = Math.min(least, piece.motion.zd());
                most = Math.max(most, piece.motion.zd());
            }
        }
        assertTrue(least < 0F && most > 0F, "across the wind, from " + least + " to " + most);
    }

    @Test
    void noneRisesHigherThanItsLoft() {
        for (var kind : DebrisKind.values())
            for (long seed = 0; seed < 20; seed++) {
                var piece = new Piece(kind, State.AIRBORNE, seed, 0.5F);
                for (int t = 0; t < 600; t++)
                    piece.tick(3F);
                assertTrue(piece.maxY <= kind.loft(), kind.name() + " rose to " + piece.maxY);
            }
    }

    @Test
    void aStrongWindKeepsPetalsUp() {
        var piece = new Piece(DebrisKind.PETALS, State.AIRBORNE, 3L, 0.5F);
        for (int t = 0; t < 300; t++)
            piece.tick(1F);
        assertEquals(State.AIRBORNE, piece.motion.state());
        assertTrue(piece.y > 1F, "at " + piece.y);
    }

    @Test
    void aDyingWindLetsItDownDriftingAsItSinks() {
        for (var kind : DebrisKind.values()) {
            var piece = new Piece(kind, State.AIRBORNE, 5L, 1F);
            for (int t = 0; t < 100; t++)
                piece.tick(2F);
            float heightThen = piece.y;
            float xThen = piece.x;
            // Becalmed: it sinks at its kind's speed
            for (int t = 0; t < 40 && piece.motion.state() == State.AIRBORNE; t++)
                piece.tick(0F);
            if (piece.motion.state() == State.AIRBORNE)
                assertEquals(-kind.fall(), piece.motion.yd(), kind.fall() * 0.15F, kind.name());
            assertTrue(piece.x > xThen, kind.name() + " kept drifting");
            for (int t = 0; t < 1000 && piece.motion.state() == State.AIRBORNE; t++)
                piece.tick(0F);
            assertNotEquals(State.AIRBORNE, piece.motion.state(), kind.name() + " came down from " + heightThen);
        }
    }

    @Test
    void itComesToRestLiesAWhileAndFadesLikeASnowFleck() {
        var piece = new Piece(DebrisKind.BLADES, State.GROUNDED, 9L, 0F);
        int t = 0;
        for (; t < 50 && piece.motion.state() != State.RESTING; t++)
            piece.tick(0F);
        assertEquals(State.RESTING, piece.motion.state());
        int rested = t;
        for (; t < 1000 && !piece.motion.isDone(); t++) {
            piece.tick(0F);
            assertEquals(0F, piece.motion.xd());
        }
        assertTrue(piece.motion.isDone());
        int lay = t - rested;
        assertTrue(lay >= DebrisMotion.MIN_REST_TICKS + DebrisMotion.FADE_TICKS, "lay " + lay);
        assertTrue(lay <= DebrisMotion.MIN_REST_TICKS + DebrisMotion.REST_TICKS_RANGE + DebrisMotion.FADE_TICKS + 2, "lay " + lay);
        assertEquals(1F, piece.motion.flatness(1F), 1.0E-3F, "lying flat");
    }

    @Test
    void aFadeKeepsItWholeAWhileThenShrinksItAway() {
        assertEquals(1F, DebrisMotion.alpha(0F));
        assertEquals(1F, DebrisMotion.alpha(DebrisMotion.WHOLE_SHARE));
        assertEquals(0F, DebrisMotion.alpha(1F), 1.0E-6F);
        assertEquals(1F, DebrisMotion.size(DebrisMotion.WHOLE_SHARE));
        assertEquals(DebrisMotion.FADED_SIZE, DebrisMotion.size(1F), 1.0E-6F);
        float last = 2F;
        for (float f = 0F; f <= 1F; f += 0.05F) {
            assertTrue(DebrisMotion.alpha(f) <= last);
            last = DebrisMotion.alpha(f);
        }
    }

    @Test
    void aGustPicksALyingPieceUpUntilItStartsToFade() {
        var piece = new Piece(DebrisKind.PETALS, State.RESTING, 13L, 0F);
        piece.tick(0F);
        piece.tick(0F);
        piece.tick(DebrisKind.PETALS.start() + 0.05F);
        assertEquals(State.GROUNDED, piece.motion.state());

        var fading = new Piece(DebrisKind.PETALS, State.RESTING, 13L, 0F);
        fading.tick(0F);
        fading.motion.fadeNow();
        for (int t = 0; t < 10; t++)
            fading.tick(2F);
        assertEquals(State.RESTING, fading.motion.state());
    }

    @Test
    void aBreezeNeverLiftsTwigsAndTheyComeToRest() {
        var piece = new Piece(DebrisKind.TWIGS, State.GROUNDED, 17L, 0F);
        for (int t = 0; t < 200; t++) {
            piece.tick(0.12F);
            assertNotEquals(State.AIRBORNE, piece.motion.state());
        }
        assertEquals(State.RESTING, piece.motion.state());
    }

    @Test
    void twigsTumbleAlongTheGroundAndOnlyHop() {
        // A windstorm short of what holds twigs up
        for (long seed = 0; seed < 20; seed++) {
            var piece = new Piece(DebrisKind.TWIGS, State.GROUNDED, seed, 0F);
            for (int t = 0; t < 400; t++)
                piece.tick(0.9F);
            assertTrue(piece.maxY < 1F, "seed " + seed + " rose to " + piece.maxY);
            assertTrue(piece.x > 5F, "seed " + seed + " went " + piece.x);
        }
    }

    @Test
    void heldAgainstAWallItGivesUpAndRests() {
        // Pushed along (past three quarters of what picks twigs up), not hopping (short of it)
        var motion = new DebrisMotion(DebrisKind.TWIGS, State.GROUNDED, 19L, 0F, 0F, 0F);
        for (int t = 0; t < DebrisMotion.WALL_TICKS; t++) {
            assertEquals(State.GROUNDED, motion.state());
            motion.step(0.45F * FULL_WIND, 0F, 0.45F, 1F, 0F);
            motion.moved(true, true, false);
        }
        assertEquals(State.RESTING, motion.state());
    }

    @Test
    void onWaterItDriftsWithALittleOfTheWindAndTheCurrent() {
        var still = new DebrisMotion(DebrisKind.LITTER, State.AIRBORNE, 23L, 0F, -0.1F, 0F);
        assertTrue(still.onWater(0F, 0F), "came down on the water");
        assertFalse(still.onWater(0F, 0F), "only once");
        assertEquals(State.FLOATING, still.state());
        var flowing = new DebrisMotion(DebrisKind.LITTER, State.FLOATING, 23L, 0F, 0F, 0F);
        for (int t = 0; t < 150; t++) {
            still.onWater(0F, 0F);
            still.step(0F, FULL_WIND, 1F, 1F, 0F);
            flowing.onWater(1F, 0F);
            flowing.step(0F, 0F, 0F, 1F, 0F);
        }
        assertEquals(FULL_WIND * DebrisMotion.FLOAT_CARRY, still.zd(), 0.002F);
        assertEquals(0F, still.yd());
        assertEquals(DebrisMotion.CURRENT_SPEED, flowing.xd(), 0.002F);
        assertEquals(1F, flowing.flatness(1F), 1.0E-3F);
    }

    @Test
    void itFloatsAWhileThenFades() {
        var motion = new DebrisMotion(DebrisKind.PETALS, State.FLOATING, 29L, 0F, 0F, 0F);
        int t = 0;
        for (; t < 1000 && !motion.isDone(); t++) {
            motion.onWater(0F, 0F);
            motion.step(0F, 0F, 0F, 1F, 0F);
        }
        assertTrue(t >= DebrisMotion.MIN_FLOAT_TICKS + DebrisMotion.FADE_TICKS, "floated " + t);
        assertTrue(t <= DebrisMotion.MIN_FLOAT_TICKS + DebrisMotion.FLOAT_TICKS_RANGE + DebrisMotion.FADE_TICKS + 1, "floated " + t);
    }

    @Test
    void washedAshoreItRestsAndOverADropItFalls() {
        var ashore = new DebrisMotion(DebrisKind.PETALS, State.FLOATING, 31L, 0F, 0F, 0F);
        ashore.offWater(false);
        assertEquals(State.RESTING, ashore.state());
        var over = new DebrisMotion(DebrisKind.PETALS, State.FLOATING, 31L, 0F, 0F, 0F);
        over.offWater(true);
        assertEquals(State.AIRBORNE, over.state());
        // Only floating pieces are washed anywhere
        var flying = new DebrisMotion(DebrisKind.PETALS, State.AIRBORNE, 31L, 0F, 0F, 0F);
        flying.offWater(false);
        assertEquals(State.AIRBORNE, flying.state());
    }

    @Test
    void offAnEdgeItFalls() {
        var motion = new DebrisMotion(DebrisKind.BLADES, State.GROUNDED, 37L, 0F, 0F, 0F);
        motion.step(0.5F * FULL_WIND, 0F, 0.5F, 1F, 0F);
        motion.moved(false, false, false);
        assertEquals(State.AIRBORNE, motion.state());
    }

    @Test
    void oneFlyingTooLongFadesWhereItIs() {
        var motion = new DebrisMotion(DebrisKind.PETALS, State.AIRBORNE, 41L, 0F, 0F, 0F);
        int t = 0;
        for (; t < 2000 && !motion.isDone(); t++) {
            motion.step(FULL_WIND, 0F, 1F, 1F, 2F);
            motion.moved(false, false, false);
        }
        assertEquals(DebrisMotion.MAX_AIR_TICKS + DebrisMotion.AIR_FADE_TICKS + 1, t);
    }

    @Test
    void blownAgainstAWallItSlidesDownAndRestsAtItsFoot() {
        // A wall 1 block east, in a wind that keeps petals up for good in the open
        final float wall = 1F;
        var motion = new DebrisMotion(DebrisKind.PETALS, State.AIRBORNE, 53L, 0F, 0F, 0F);
        float x = 0F, y = 3F;
        int landed = -1, rested = -1;
        for (int t = 0; t < 400 && !motion.isDone(); t++) {
            motion.step(FULL_WIND, 0F, 1F, 1F, y);
            float dx = motion.xd(), dy = motion.yd();
            boolean blocked = false, onGround = false;
            if (x + dx > wall) {
                dx = wall - x;
                blocked = true;
            }
            if (y + dy <= 0F && dy < 0F) {
                dy = -y;
                onGround = true;
            }
            x += dx;
            y += dy;
            motion.moved(onGround, blocked, false);
            if (landed < 0 && y == 0F)
                landed = t;
            if (rested < 0 && motion.state() == State.RESTING)
                rested = t;
            // Once at rest against the wall, the wind doesn't pick it up again
            if (rested >= 0)
                assertTrue(motion.state() == State.RESTING, "picked up at " + t);
        }
        assertTrue(landed >= 0, "never came down the wall");
        assertTrue(landed < 200, "took " + landed + " ticks to come down 3 blocks");
        assertTrue(rested >= landed && rested <= landed + DebrisMotion.WALL_TICKS + 2, "rested at " + rested + ", landed at " + landed);
        assertTrue(motion.isDone(), "lay at the wall's foot and never faded");
    }

    @Test
    void oneKeptSlidingByASteadyGaleFadesToo() {
        // Pushed along the ground, too heavy to be held up: it would never come to rest
        var piece = new Piece(DebrisKind.TWIGS, State.GROUNDED, 47L, 0F);
        int t = 0;
        for (; t < 2000 && !piece.motion.isDone(); t++)
            piece.tick(0.9F);
        assertEquals(DebrisMotion.MAX_AIR_TICKS + DebrisMotion.AIR_FADE_TICKS + 1, t);
    }

    @Test
    void inShelterTheWindDoesntReachIt() {
        var motion = new DebrisMotion(DebrisKind.PETALS, State.RESTING, 43L, 0F, 0F, 0F);
        for (int t = 0; t < 10; t++)
            motion.step(FULL_WIND * 3F, 0F, 3F, 0F, 0F);
        assertEquals(State.RESTING, motion.state());
    }

    @Test
    void itTumblesWhileItMovesAndTurnsLittleWhenStill() {
        var flying = new DebrisMotion(DebrisKind.PETALS, State.AIRBORNE, 47L, 0F, 0F, 0F);
        float before = flying.spin(1F);
        flying.step(FULL_WIND, 0F, 1F, 1F, 1F);
        assertTrue(Math.abs(flying.spin(1F) - before) >= DebrisMotion.SPIN);
        assertEquals(before, flying.spin(0F), 1.0E-6F, "between ticks it starts from last tick's");

        var lying = new DebrisMotion(DebrisKind.PETALS, State.RESTING, 47L, 0F, 0F, 0F);
        before = lying.spin(1F);
        lying.step(0F, 0F, 0F, 1F, 0F);
        assertEquals(before, lying.spin(1F));
    }

    @Test
    void theSameSeedMovesTheSameWayAndAnotherDoesnt() {
        var a = new Piece(DebrisKind.LITTER, State.AIRBORNE, 53L, 1F);
        var b = new Piece(DebrisKind.LITTER, State.AIRBORNE, 53L, 1F);
        var c = new Piece(DebrisKind.LITTER, State.AIRBORNE, 54L, 1F);
        for (int t = 0; t < 300; t++) {
            float s = t < 150 ? 1.2F : 0.2F;
            a.tick(s);
            b.tick(s);
            c.tick(s);
        }
        assertEquals(a.x, b.x);
        assertEquals(a.y, b.y);
        assertEquals(a.motion.state(), b.motion.state());
        assertNotEquals(a.x, c.x);
    }

    @Test
    void nothingItIsGivenMakesItNaN() {
        var random = Randomizer.create(61L);
        float[] odd = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -5F, 0F, 1.0E-30F, 50F};
        for (var kind : DebrisKind.values())
            for (var state : State.values()) {
                var motion = new DebrisMotion(kind, state, random.nextLong(), odd[random.nextInt(odd.length)], 0F, Float.NaN);
                for (int t = 0; t < 500; t++) {
                    motion.step(pick(random, odd), pick(random, odd), pick(random, odd), pick(random, odd), pick(random, odd));
                    if (random.nextInt(20) == 0)
                        motion.onWater(pick(random, odd), pick(random, odd));
                    if (random.nextInt(20) == 0)
                        motion.offWater(random.nextBoolean());
                    motion.moved(random.nextBoolean(), random.nextBoolean(), random.nextBoolean());
                    assertTrue(Float.isFinite(motion.xd()) && Float.isFinite(motion.yd()) && Float.isFinite(motion.zd()),
                            kind + " " + state + " at " + t);
                    assertTrue(Float.isFinite(motion.spin(0.5F)) && Float.isFinite(motion.flatness(0.5F)));
                    float fade = motion.fade(0.5F);
                    assertTrue(fade >= 0F && fade <= 1F);
                }
            }
    }

    private static float pick(IRandomizer random, float[] odd) {
        return random.nextInt(4) == 0 ? odd[random.nextInt(odd.length)] : random.nextFloat() * 2F - 0.5F;
    }
}
