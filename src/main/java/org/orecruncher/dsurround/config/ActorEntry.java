// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/ActorEntry.java @ d3c3c351

package org.orecruncher.dsurround.config;

import org.orecruncher.dsurround.config.data.ActorConfig;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.runtime.IConditionEvaluator;
import org.orecruncher.lib.scripting.Script;

import javax.annotation.Nullable;

/**
 * A world actor a biome gives, as configured (see {@link ActorConfig}), with what decides whether it can appear now.
 */
public final class ActorEntry {

    private final ActorKind kind;
    private final Script conditions;
    private final Script chance;
    // The chance, when it is a number rather than a script
    @Nullable
    private final Float constantChance;
    private final IConditionEvaluator conditionEvaluator;

    public ActorEntry(ActorKind kind, ActorConfig config, IConditionEvaluator conditionEvaluator) {
        this.kind = kind;
        this.conditions = config.conditions().trim().equalsIgnoreCase("true") ? Script.TRUE : new Script(config.conditions());
        this.chance = new Script(config.chance());
        this.constantChance = ActorConfig.constant(config.chance());
        this.conditionEvaluator = conditionEvaluator;
    }

    public ActorKind kind() {
        return this.kind;
    }

    /**
     * The scripts, for the config load to report a broken one
     */
    public Script conditions() {
        return this.conditions;
    }

    public Script chanceScript() {
        return this.chance;
    }

    /**
     * The chance now, 0 to 1, of one starting in a 128 block square of the biome in a minute: a script's that gives no
     * number is none
     */
    public float chance() {
        if (this.constantChance != null)
            return share(this.constantChance);
        return this.conditionEvaluator.eval(this.chance) instanceof Number number ? share(number.floatValue()) : 0F;
    }

    // Clamping keeps a NaN, which would pass every roll (roll >= NaN is false): one that isn't a finite number is none
    private static float share(float chance) {
        return Float.isFinite(chance) ? Mth.clamp(chance, 0F, 1F) : 0F;
    }

    public boolean matches() {
        return this.conditions == Script.TRUE || this.conditionEvaluator.check(this.conditions);
    }

    @Override
    public String toString() {
        return String.format("%s (chance %s, when %s)", this.kind.getId(), this.chance.asString(), this.conditions.asString());
    }
}
