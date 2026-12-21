/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.registry.blockstate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.RuleGuard;
import org.orecruncher.dsurround.client.fx.BlockEffect;
import org.orecruncher.dsurround.client.fx.BlockEffectType;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.EffectConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.sound.SoundRegistry;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class BlockStateRegistry extends Registry {

	private Map<BlockStateMatcher, BlockStateProfile> registry;
	// Each block's rules, for finding the most specific one that applies to a state
	private final Map<Block, List<BlockStateMatcher>> byBlock = new Reference2ObjectOpenHashMap<>();

	public BlockStateRegistry() {
		super("BlockState Registry");
	}

	@Override
	protected void preInit() {
		this.registry = new Object2ObjectOpenHashMap<>();
		this.byBlock.clear();

		// Wipe out any cached data
		BlockStateUtil.clear();
		BlockStateUtil.setStateData(Blocks.AIR.getDefaultState(), BlockStateData.DEFAULT);
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		// A bad entry costs only itself, not the rest of the file
		RuleGuard.forEach(cfg.blocks, this::register,
				(entry, t) -> ModBase.log().error("Skipping block entry " + entry.blocks, t));
	}

	@Override
	protected void complete() {
		// A block state's data is worked out from the rules as it is first met (resolve), on the client thread: every
		// state in the game was worked out here just for this line, a large part of the load in a big pack
		ModBase.log().info("[%s] %d registry entries", getName(), this.registry.size());
	}

	/**
	 * A block state's data, worked out from the rules as the state is first met, and kept until the next load
	 */
	@Nonnull
	public BlockStateData resolve(@Nonnull final IBlockState state) {
		return get(state);
	}

	@Nonnull
	private BlockStateData get(@Nonnull final IBlockState state) {
		BlockStateData profile = BlockStateUtil.getStateDataRaw(state);
		if (profile == null) {
			if (this.registry == null) {
				ModBase.log().warn("Unknown blockstate encountered '%s'", state.toString());
			} else {
				final BlockStateMatcher rule = mostSpecific(BlockStateMatcher.create(state));
				if (rule != null)
					profile = this.registry.get(rule);
			}
			if (profile == null)
				profile = BlockStateData.DEFAULT;
			BlockStateUtil.setStateData(state, profile);
		}
		return profile;
	}

	/**
	 * The rule that applies to a state: of the rules for its block that the state takes in, the one naming the most
	 * properties (the block's generic rule last); between two as specific, the first registered
	 */
	@Nullable
	private BlockStateMatcher mostSpecific(@Nonnull final BlockStateMatcher state) {
		final List<BlockStateMatcher> rules = this.byBlock.get(state.getBlock());
		if (rules == null)
			return null;
		BlockStateMatcher best = null;
		for (final BlockStateMatcher rule : rules)
			if (state.covers(rule) && (best == null || rule.specificity() > best.specificity()))
				best = rule;
		return best;
	}

	@Nullable
	private BlockStateProfile getOrCreateProfile(@Nonnull final BlockStateMatcher info) {
		if (info.getBlock() == Blocks.AIR)
			return null;

		BlockStateProfile profile = this.registry.get(info);
		if (profile == null) {
			profile = new BlockStateProfile();
			this.registry.put(info, profile);
			this.byBlock.computeIfAbsent(info.getBlock(), b -> new ArrayList<>(2)).add(info);
		}

		return profile;
	}

	private void register(@Nonnull final BlockConfig entry) {
		if (entry.blocks.isEmpty())
			return;

		final SoundRegistry soundRegistry = RegistryManager.SOUND;

		for (final String blockName : entry.blocks)
			for (final BlockStateMatcher blockInfo : rulesOf(blockName))
				register(entry, blockName, blockInfo, soundRegistry);
	}

	/**
	 * The rules an entry of a block list names: a block as written elsewhere in the configs (with states), or, as the
	 * tag files take them, {@code #<tag>} (a block tag, {@code dsurround:} without a namespace) and {@code ore:<name>}
	 * (the blocks of the ore dictionary's items). A tag's or ore name's block it takes whole is one rule for the block,
	 * as if the block were named; the states of one it takes in part each a rule of their own. None, logged, for a
	 * block or tag nothing has; none quietly for an ore name nothing is listed under (a mod not installed).
	 */
	@Nonnull
	static List<BlockStateMatcher> rulesOf(@Nonnull final String entry) {
		final String name = entry.trim();
		final java.util.Collection<IBlockState> states;
		if (name.startsWith("#")) {
			states = RegistryManager.TAGS == null ? null : RegistryManager.TAGS.statesOfTag(name.substring(1));
			if (states == null) {
				ModBase.log().warn("Unknown block tag [%s] in block config file", name);
				return java.util.Collections.emptyList();
			}
		} else if (name.startsWith("ore:")) {
			states = org.orecruncher.dsurround.registry.tags.TagRegistry.statesOf(name);
		} else {
			final BlockStateMatcher matcher = BlockStateMatcher.create(name);
			if (matcher == null) {
				ModBase.log().warn("Unknown block [%s] in block config file", name);
				return java.util.Collections.emptyList();
			}
			return java.util.Collections.singletonList(matcher);
		}
		return rulesFor(states);
	}

	/**
	 * A set of states as rules: a block whose every state is there one rule for the block (a block named), the rest
	 * a rule a state, in the order met
	 */
	@Nonnull
	static List<BlockStateMatcher> rulesFor(@Nonnull final java.util.Collection<IBlockState> states) {
		final Map<Block, List<IBlockState>> byBlock = new java.util.LinkedHashMap<>();
		for (final IBlockState state : states)
			byBlock.computeIfAbsent(state.getBlock(), b -> new ArrayList<>()).add(state);
		final List<BlockStateMatcher> rules = new ArrayList<>();
		byBlock.forEach((block, taken) -> {
			if (new java.util.HashSet<>(taken).containsAll(block.getBlockState().getValidStates())) {
				rules.add(BlockStateMatcher.asGeneric(block.getDefaultState()));
			} else {
				for (final IBlockState state : taken)
					rules.add(BlockStateMatcher.create(state));
			}
		});
		return rules;
	}

	private void register(@Nonnull final BlockConfig entry, @Nonnull final String blockName,
			@Nonnull final BlockStateMatcher blockInfo, @Nonnull final SoundRegistry soundRegistry) {
		{
			final BlockStateProfile blockData = getOrCreateProfile(blockInfo);
			if (blockData == null) {
				ModBase.log().warn("Unknown block [%s] in block config file", blockName);
				return;
			}

			// Reset of a block clears all registry
			if (entry.soundReset != null && entry.soundReset)
				blockData.clearSounds();
			if (entry.effectReset != null && entry.effectReset)
				blockData.clearEffects();

			if (entry.chance != null)
				blockData.setChance(entry.chance);

			for (final SoundConfig sr : entry.sounds) {
				if (sr.sound != null && !soundRegistry.isSoundBlocked(new ResourceLocation(sr.sound))) {
					final SoundEffect.Builder b = new SoundEffect.Builder(sr);
					if (sr.soundCategory == null)
						b.setSoundCategory(SoundCategory.BLOCKS);
					final SoundEffect eff = b.build();
					eff.compileConditions("a sound of block [" + blockName + "]");
					blockData.addSound(eff);
				}
			}

			for (final EffectConfig e : entry.effects) {

				if (StringUtils.isEmpty(e.effect))
					continue;

				final BlockEffectType type = BlockEffectType.get(e.effect);
				if (type == BlockEffectType.UNKNOWN) {
					ModBase.log().warn("Unknown block effect type in configuration: [%s]", e.effect);
				} else if (type.isEnabled()) {
					final int chance = e.chance != null ? e.chance : 100;
					if (chance < 0) {
						// 0 is every time; below that nextInt would throw on every scan
						ModBase.log().warn("Block effect [%s] has a negative chance (%d), left out", e.effect, chance);
						continue;
					}
					final BlockEffect blockEffect = type.getInstance(chance);
					if (blockEffect != null) {
						if (e.conditions != null) {
							blockEffect.setConditions(e.conditions);
							blockEffect.compileConditions("the " + e.effect + " effect of block [" + blockName + "]");
						}
						blockData.addEffect(blockEffect);
					}
				}
			}
		}
	}
}
