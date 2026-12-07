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

package org.orecruncher.dsurround.registry.biome;

import java.util.Locale;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.lib.scripting.ArgType;
import org.orecruncher.lib.scripting.ConstantVariable;
import org.orecruncher.lib.scripting.ScriptDefinitions;
import org.orecruncher.lib.scripting.engine.ClassicValues;
import org.orecruncher.lib.scripting.engine.ScriptDialect;
import org.orecruncher.lib.scripting.engine.ScriptEngine;
import org.orecruncher.lib.scripting.engine.expression.Expression;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A biome rule's conditions, matched against each biome as the configs load, through OreLib's script engine in its
 * classic dialect. A rule reads the biome being matched: {@code biome.name}, {@code biome.id}, {@code biome.modid},
 * {@code biome.rainfall}, {@code biome.temperature} (its number), {@code biome.isFake}, each biome dictionary type
 * as {@code biome.isMountain} and as the bare {@code MOUNTAIN} (the 26.x line's form), {@code biomeType.<name>} for
 * each vanilla biome's id, and {@code biome.isLike('minecraft:desert')}.
 * <p>
 * As before, a rule that doesn't compile, is empty, or fails on a biome is left out whole (BiomeRegistry's "Skipping
 * biome entry"): the failure is thrown. ScriptCorpusTests holds what each shipped rule matches.
 */
@SideOnly(Side.CLIENT)
public abstract class BiomeMatcher {

	public abstract boolean match(@Nonnull final BiomeInfo info);

	/**
	 * A rule's matcher
	 *
	 * @throws RuntimeException if its conditions are empty or don't compile
	 */
	public static BiomeMatcher getMatcher(@Nonnull final BiomeConfig cfg) {
		if (cfg.conditions == null)
			cfg.conditions = "";
		return new ConditionsImpl(cfg);
	}

	/**
	 * The config files' script definitions (scripts.json): the constants and the biome rules' functions, as def.
	 * names, in place of those before; before the rules are matched
	 */
	public static void defineScripts(@Nonnull final ScriptDefinitions definitions,
			@Nonnull final java.util.function.Consumer<String> problems) {
		definitions.defineIn(Rules.engine(), ScriptDefinitions.Section.BIOME, problems);
	}

	private static final class ConditionsImpl extends BiomeMatcher {

		private final Expression exp;

		ConditionsImpl(@Nonnull final BiomeConfig config) {
			if (StringUtils.isBlank(config.conditions))
				throw new IllegalArgumentException("Empty expression");
			this.exp = Rules.engine().compile(config.conditions);
		}

		@Override
		public boolean match(@Nonnull final BiomeInfo info) {
			Rules.current = info;
			try {
				return ClassicValues.asBoolean(this.exp.eval());
			} finally {
				Rules.current = null;
			}
		}
	}

	/**
	 * The names a rule reads, of the biome being matched ({@link #current}); on the client thread, as the configs load
	 */
	private static final class Rules {

		@Nullable
		static BiomeInfo current;
		@Nullable
		private static ScriptEngine engine;

		static ScriptEngine engine() {
			if (engine == null)
				engine = build();
			return engine;
		}

		private static BiomeInfo biome() {
			if (current == null)
				throw new IllegalStateException("No biome is being matched");
			return current;
		}

		private static ScriptEngine build() {
			final ScriptEngine e = new ScriptEngine(ScriptDialect.CLASSIC);
			e.property("biome.name", () -> biome().getBiomeName());
			e.property("biome.id", () -> biome().getKey().toString());
			e.property("biome.modid", () -> biome().getKey().getResourceDomain());
			e.property("biome.rainfall", () -> (double) biome().getRainfall());
			e.property("biome.temperature", () -> (double) biome().getTemperature());
			e.property("biome.isFake", () -> biome().isFake());

			// Each biome dictionary type, as biome.isMountain and as the bare MOUNTAIN; a bare name some other name
			// already has (a mod's type named as a function) is left out
			final Set<BiomeDictionary.Type> types = BiomeUtil.getBiomeTypes();
			for (final BiomeDictionary.Type t : types)
				e.property("biome.is" + t.getName(), () -> biome().isBiomeType(t));
			final Set<String> taken = e.names();
			for (final BiomeDictionary.Type t : types) {
				final String bare = t.getName().toUpperCase(Locale.ROOT);
				if (!taken.contains(bare) && !"TRUE".equals(bare) && !"FALSE".equals(bare))
					e.property(bare, () -> biome().isBiomeType(t));
			}

			// The 26.x line's biome tags its rules name that Forge's types don't have (26.3's resource packs' music
			// rules), worked out from the types and names; a bare name a mod's type already has keeps the type
			final Set<String> named = e.names();
			for (final LineTag tag : LineTag.values())
				if (!named.contains(tag.name()))
					e.property(tag.name(), () -> tag.test(biome()));

			// The vanilla biomes' ids, by their names
			for (final ResourceLocation b : Biome.REGISTRY.getKeys())
				if ("minecraft".equals(b.getResourceDomain()))
					e.defineVariable("biomeType." + b.getResourcePath(), ConstantVariable.of(b.toString()));

			// Whether the biome is of the same kind (class) as another
			e.function("biome.isLike")
					.param(ArgType.STRING)
					.handler(args -> {
						final Biome other = Biome.REGISTRY.getObject(new ResourceLocation(args.string(0)));
						return other != null && biome().areBiomesSameClass(other);
					});
			return e;
		}
	}
}
