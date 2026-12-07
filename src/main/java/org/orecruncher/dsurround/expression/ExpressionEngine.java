/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.orecruncher.dsurround.expression;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.runtime.IConditionEvaluator;
import org.orecruncher.dsurround.runtime.PlatformFunctions;
import org.orecruncher.lib.scripting.ExecutionContext;
import org.orecruncher.lib.scripting.IScriptLog;
import org.orecruncher.lib.scripting.Script;
import org.orecruncher.lib.scripting.ScriptDefinitions;
import org.orecruncher.lib.scripting.engine.ScriptDialect;

/**
 * The conditions of sounds and block effects, and the diagnostics' lines, run through OreLib's script engine
 * (lib/scripting) in its classic dialect: the language the configs and resource packs are written in, with the 26.x
 * line's additions. ScriptCorpusTests holds the names and the shipped scripts' answers to what the older engine gave.
 */
public final class ExpressionEngine implements IConditionEvaluator {

	private static ExpressionEngine instance;

	public static ExpressionEngine instance() {
		if (instance == null)
			instance = new ExpressionEngine();
		return instance;
	}

	private final ExecutionContext context = new ExecutionContext("Conditions", IScriptLog.of(ModBase.log()),
			ScriptDialect.CLASSIC);
	// The scripts reported as broken, so each is reported once however many places use it
	private final Set<String> reported = new HashSet<>();

	private ExpressionEngine() {
		this.context.add(new BattleVariables());
		this.context.add(new BiomeTypeVariables());
		this.context.add(new BiomeVariables());
		this.context.add(new DimensionVariables());
		this.context.add(new DiurnalVariables());
		this.context.add(new GlobalVariables());
		this.context.add(new PlayerVariables());
		this.context.add(new SeasonVariables());
		this.context.add(new StateVariables());
		this.context.add(new WeatherVariables());
		// platform.isModLoaded, platform.isCurrentDateInRangeOf (scripts.json's isHalloween), as the 26.x line's
		this.context.configureScripting(new PlatformFunctions());
	}

	/**
	 * The config files' script definitions (scripts.json): the constants and the conditions' functions, as def. names,
	 * in place of those before
	 */
	public void defineScripts(@Nonnull final ScriptDefinitions definitions, @Nonnull final Consumer<String> problems) {
		this.context.define(definitions, ScriptDefinitions.Section.CONDITIONS, problems);
	}

	/**
	 * Once a tick: the variable sets look again at what they keep
	 */
	public void reset() {
		this.context.tick();
	}

	/**
	 * Every name the conditions read, with its kind (boolean, number or string)
	 */
	@Nonnull
	public Map<String, String> getVariables() {
		return Variables.kinds();
	}

	/**
	 * A script's value as text, as the diagnostics show it
	 */
	@Nonnull
	public String eval(@Nonnull final String exp) {
		return this.context.evalAsString(new Script(exp));
	}

	/**
	 * A script's value as text, for a caller that evaluates it often to keep (the diagnostics overlay's lines): it is
	 * compiled once
	 */
	@Nonnull
	public String evalAsString(@Nonnull final Script script) {
		return this.context.evalAsString(script);
	}

	/**
	 * The scripts that failed, compiling or evaluating
	 */
	@Nonnull
	public List<String> getNaughtyList() {
		return this.context.failingScripts();
	}

	/**
	 * A script, for a caller that evaluates it often to keep (a sound's or block effect's conditions): it is compiled
	 * the first time it is checked, or by {@link #reportIfBroken}
	 */
	@Nonnull
	public Script compile(@Nonnull final String exp) {
		return new Script(exp);
	}

	/**
	 * Why a script doesn't compile, compiling it now if it isn't already
	 */
	@Nonnull
	public Optional<String> compileProblem(@Nonnull final Script script) {
		return this.context.compileProblem(script);
	}

	/**
	 * Reports a script that doesn't compile, naming where it came from, once: config errors show as the config loads,
	 * rather than when a sound or effect is first checked
	 *
	 * @param where where it came from: "biome rule 'Desert wind'", "block [minecraft:lava]"
	 */
	public void reportIfBroken(@Nonnull final Script script, @Nonnull final String where) {
		final Optional<String> problem = compileProblem(script);
		if (problem.isPresent() && this.reported.add(script.asString()))
			ModBase.log().warn("Conditions [%s] in %s don't work, so they are never true: %s", script.asString(),
					where, problem.get());
	}

	/**
	 * Whether a script's conditions hold: a blank one does, a broken one doesn't
	 */
	@Override
	public boolean check(@Nonnull final Script script) {
		return this.context.check(script);
	}

	/**
	 * A script's value (a number, a boolean, a string), or null if it doesn't work: a world actor's chance
	 */
	@Override
	@Nullable
	public Object eval(@Nonnull final Script script) {
		return this.context.eval(script).orElse(null);
	}

	public boolean check(@Nonnull final String exp) {
		return check(new Script(exp));
	}

}
