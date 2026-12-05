// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/IConditionEvaluator.java @ d3c3c351
// 26.x not taken: 58ab964d77 script definitions are defined through ExpressionEngine.defineScripts here

package org.orecruncher.dsurround.runtime;

import org.orecruncher.lib.scripting.Script;

import javax.annotation.Nullable;

/**
 * What evaluates the conditions' scripts: {@link org.orecruncher.dsurround.expression.ExpressionEngine} in game, a
 * stand-in in tests.
 */
public interface IConditionEvaluator {

    /**
     * Whether a script's conditions hold: a broken one doesn't
     */
    boolean check(final Script conditions);

    /**
     * A script's value (a number, a boolean, a string), or null if it doesn't work
     */
    @Nullable
    Object eval(final Script conditions);
}
