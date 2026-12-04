// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/ActorEntryTests.java @ d3c3c351

package org.orecruncher.dsurround.config;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.config.data.ActorConfig;
import org.orecruncher.dsurround.runtime.IConditionEvaluator;
import org.orecruncher.lib.scripting.Script;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A world actor's entry: its chance, a number or a script's, as a share; and its config as read (the 26.x line's
 * codec refuses a chance outside 0 to 1, which {@link ActorConfig#problem()} does here).
 */
public class ActorEntryTests {

    private static ActorConfig config(String json) {
        return new Gson().fromJson(json, ActorConfig.class);
    }

    private static ActorEntry entry(String chance, Object scriptResult) {
        IConditionEvaluator evaluator = new IConditionEvaluator() {
            @Override
            public boolean check(Script conditions) {
                return true;
            }

            @Override
            public Object eval(Script conditions) {
                return scriptResult;
            }
        };
        var config = config("{\"actor\": \"dsurround:dust_devil\", \"chance\": \"" + chance + "\"}");
        return new ActorEntry(ActorKind.DUST_DEVIL, config, evaluator);
    }

    @Test
    void aConstantChanceIsClampedToAShare() {
        assertEquals(0.25F, entry("0.25", null).chance());
        assertEquals(1F, entry("3", null).chance());
        assertEquals(0F, entry("-1", null).chance());
    }

    @Test
    void aConstantThatIsNotAFiniteNumberIsNoChance() {
        // A NaN chance would pass every roll, so the actor would start at every chance it got
        assertEquals(0F, entry("NaN", null).chance());
        assertEquals(0F, entry("Infinity", null).chance());
    }

    @Test
    void aScriptGivingNoFiniteNumberIsNoChance() {
        assertEquals(0F, entry("0 / 0", Double.NaN).chance());
        assertEquals(0F, entry("1 / 0", Double.POSITIVE_INFINITY).chance());
        assertEquals(0F, entry("weather.isRaining()", true).chance());
        assertEquals(0.5F, entry("weather.getRainIntensity()", 0.5).chance());
    }

    @Test
    void theChanceIsANumberOrAScriptWithADefault() {
        assertEquals("0.2", config("{\"actor\": \"dsurround:dust_devil\", \"chance\": 0.2}").chance());
        assertEquals("weather.isRaining() ? 0.06 : 0.01",
                config("{\"actor\": \"dsurround:waterspout\", \"chance\": \"weather.isRaining() ? 0.06 : 0.01\"}").chance());
        var none = config("{\"actor\": \"dsurround:dust_devil\"}");
        float chance = ActorConfig.constant(none.chance());
        assertTrue(chance > 0F && chance < 1F);
        assertEquals("true", none.conditions());
        assertNull(none.problem());
    }

    @Test
    void aChanceOutsideZeroToOneOrNoActorIsAProblem() {
        assertNotNull(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": 1.5}").problem());
        assertNotNull(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": -0.1}").problem());
        assertNotNull(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": [1]}").problem());
        assertNotNull(config("{\"chance\": 0.1}").problem());
        assertNull(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": 1}").problem());
    }

    @Test
    void aChanceOfNothingTakesTheActorAwayButAScriptDoesnt() {
        assertTrue(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": 0}").removes());
        assertFalse(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": \"def.NONE\"}").removes());
        assertFalse(config("{\"actor\": \"dsurround:dust_devil\", \"chance\": 0.01}").removes());
    }

    @Test
    void kindsAreFoundByTheirIds() {
        for (var kind : ActorKind.values())
            assertSame(kind, ActorKind.byId(kind.getId()));
        assertNull(ActorKind.byId(new net.minecraft.util.ResourceLocation("test", "tumbleweed")));
    }
}
