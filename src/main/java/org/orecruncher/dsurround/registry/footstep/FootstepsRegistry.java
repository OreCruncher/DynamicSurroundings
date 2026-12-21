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

package org.orecruncher.dsurround.registry.footstep;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.RuleGuard;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.footsteps.Generator;
import org.orecruncher.dsurround.client.footsteps.GeneratorQP;
import org.orecruncher.dsurround.client.footsteps.facade.FacadeHelper;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.acoustics.AcousticRegistry;
import org.orecruncher.dsurround.registry.acoustics.IAcoustic;
import org.orecruncher.dsurround.registry.blockstate.BlockStateMatcher;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.ItemStackUtil;
import org.orecruncher.lib.MCHelper;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockIce;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockMushroom;
import net.minecraft.block.BlockOre;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockReed;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockVine;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBlockSpecial;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;

@SideOnly(Side.CLIENT)
public final class FootstepsRegistry extends Registry {

	//@formatter:off
	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> FOOTPRINT_SOUND_PROFILE =
		Arrays.asList(
			"minecraft:block.sand.step",
			"minecraft:block.gravel.step",
			"minecraft:block.snow.step"
		);
	//@formatter:on

	private BlockMap blockMap;

	private Set<Material> FOOTPRINT_MATERIAL;
	private Set<IBlockState> FOOTPRINT_STATES;

	private Map<String, Variator> variators;
	private Variator defaultVariator;
	private Variator childVariator;
	private Variator playerVariator;
	private Variator playerQuadrupedVariator;

	private Set<IBlockState> missingAcoustics;

	public IAcoustic[] SWIM;
	public IAcoustic[] JUMP;
	public IAcoustic[] WET_SURFACE;
	public IAcoustic[] WET_MUD;
	public IAcoustic[] WET_SLAP;
	public IAcoustic[] FLOOR_SQUEAK;

	public FootstepsRegistry() {
		super("Footsteps Registry");
	}

	@Override
	protected void preInit() {

		final AcousticRegistry acoustics = RegistryManager.ACOUSTICS;
		this.blockMap = new BlockMap(acoustics);
		this.FOOTPRINT_MATERIAL = new ReferenceOpenHashSet<>();
		this.FOOTPRINT_STATES = new ReferenceOpenHashSet<>();
		this.variators = new Object2ObjectOpenHashMap<>();

		// Initialize the known materials that leave footprints
		this.FOOTPRINT_MATERIAL.add(Material.CLAY);
		this.FOOTPRINT_MATERIAL.add(Material.GRASS);
		this.FOOTPRINT_MATERIAL.add(Material.GROUND);
		this.FOOTPRINT_MATERIAL.add(Material.ICE);
		this.FOOTPRINT_MATERIAL.add(Material.PACKED_ICE);
		this.FOOTPRINT_MATERIAL.add(Material.SAND);
		this.FOOTPRINT_MATERIAL.add(Material.CRAFTED_SNOW);
		this.FOOTPRINT_MATERIAL.add(Material.SNOW);

		// The footsteps' own acoustics (swimming, jumping, the accents), compiled again at postInit
		this.SWIM = null;
		this.JUMP = null;
		this.WET_SURFACE = null;
		this.WET_MUD = null;
		this.WET_SLAP = null;
		this.FLOOR_SQUEAK = null;

		seedMap();
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		// A bad entry costs only itself, not the rest of the file
		RuleGuard.forEach(cfg.forgeMappings, entry -> {
			for (final String name : entry.dictionaryEntries)
				registerForgeEntries(entry.acousticProfile, name);
		}, (entry, t) -> ModBase.log().error("Skipping footstep ore dictionary entry " + entry.acousticProfile, t));
		RuleGuard.forEach(cfg.footsteps, (k, v) -> registerBlocks(v, k),
				(k, t) -> ModBase.log().error("Skipping footstep entry " + k, t));
		RuleGuard.forEach(cfg.footprints, this::registerFootprint,
				(b, t) -> ModBase.log().error("Skipping footprint entry " + b, t));
		RuleGuard.forEach(cfg.variators, (k, v) -> this.variators.put(k, new Variator(v)),
				(k, t) -> ModBase.log().error("Skipping footstep variator " + k, t));
	}

	@Override
	protected void postInit() {
		this.SWIM = RegistryManager.ACOUSTICS.compileAcoustics("_SWIM");
		this.JUMP = RegistryManager.ACOUSTICS.compileAcoustics("_JUMP");
		this.FLOOR_SQUEAK = RegistryManager.ACOUSTICS.compileAcoustics("floorsqueak");
		this.WET_SURFACE = RegistryManager.ACOUSTICS.compileAcoustics("_WETSURFACE");
		this.WET_MUD = RegistryManager.ACOUSTICS.compileAcoustics("_WETMUD");
		this.WET_SLAP = RegistryManager.ACOUSTICS.compileAcoustics("_WETSLAP");

		// The built in one where no config has "default" (a pack's own footsteps file): before, every lookup that
		// missed gave null, and making the entities' footsteps threw
		this.defaultVariator = this.variators.getOrDefault("default", new Variator());
		this.childVariator = getVariator("child");
		this.playerVariator = getVariator(ModOptions.soundOptions.firstPersonFootstepCadence ? "playerSlow" : "player");
		this.playerQuadrupedVariator = getVariator(
				ModOptions.soundOptions.firstPersonFootstepCadence ? "quadrupedSlow" : "quadruped");

		// The block states that have no acoustics from the configs or primitives, for
		// the debug log only. Asking resolves each state into the block map's cache;
		// done for every state in the game, it was a large part of the registry's load
		// in a big pack, so without debug logging each state is resolved the first
		// time something steps on it.
		//@formatter:off
		this.missingAcoustics = ModOptions.diagnostics.enableDebugLogging
			? allBlockStates()
				.filter(bs -> !getBlockMap().hasAcoustics(bs))
				.collect(Collectors.toSet())
			: null;
		//@formatter:on

		// Identify any IBlockStates that could have footprints associated and
		// register them if necessary.
		//@formatter:off
		allBlockStates()
			.filter(bs -> bs.getMaterial().blocksMovement()	&& !hasFootprint(bs))
			.filter(bs -> {
				final SoundType sound = MCHelper.getSoundType(bs);
				// A mod's sound type may have no step sound (AcousticRegistry.resolvePrimitive passes it over too)
				final SoundEvent event = sound == null ? null : sound.getStepSound();
				final ResourceLocation resource = event == null ? null : event.getSoundName();
				return resource != null && FOOTPRINT_SOUND_PROFILE.contains(resource.toString());
			})
			.forEach(bs -> this.FOOTPRINT_STATES.add(bs));
		//@formatter:on
	}

	/**
	 * Every state of every block registered with Forge, streamed from the registry
	 * (each block's states are distinct, so no set is needed).
	 */
	@Nonnull
	private static Stream<IBlockState> allBlockStates() {
		return StreamSupport.stream(ForgeRegistries.BLOCKS.spliterator(), false)
				.map(block -> block.getBlockState().getValidStates()).flatMap(Collection::stream);
	}

	@Override
	protected void complete() {
		FacadeHelper.initialize();
		if (this.missingAcoustics != null) {
			if (!this.missingAcoustics.isEmpty()) {
				ModBase.log().info("          >>>> MISSING ACOUSTIC ENTRIES <<<< ");
				ModBase.log().info("Sounds for these states will default to their step sound");
				ModBase.log().info("========================================================");
				this.missingAcoustics.stream().map(IBlockState::toString).sorted().forEach(ModBase.log()::info);
			}
		}
		this.missingAcoustics = null;
	}

	private void seedMap() {
		// Iterate through the blockmap looking for known pattern types.
		// Though they probably should all be registered with Forge
		// dictionary it's not a requirement.
		for (Block block : Block.REGISTRY) {
			final String blockName = MCHelper.nameOf(block);
			if (blockName != null) {
				if (block instanceof BlockCrops) {
					final BlockCrops crop = (BlockCrops) block;
					if (crop.getMaxAge() == 3) {
						// Like beets
						registerBlocks("#beets", blockName);
					} else if (blockName.equals("minecraft:wheat")) {
						// Wheat is special because it is straw like
						registerBlocks("#wheat", blockName);
					} else if (crop.getMaxAge() == 7) {
						// Like carrots and potatoes
						registerBlocks("#crop", blockName);
					}
				} else if (block instanceof BlockSapling) {
					registerBlocks("#sapling", blockName);
				} else if (block instanceof BlockReed) {
					registerBlocks("#reed", blockName);
				} else if (block instanceof BlockFence) {
					registerBlocks("#fence", blockName);
				} else if (block instanceof BlockVine) {
					registerBlocks("#vine", blockName);
				} else if (block instanceof BlockFlower || block instanceof BlockMushroom) {
					registerBlocks("NOT_EMITTER", blockName);
				} else if (block instanceof BlockPlanks) {
					registerBlocks("wood", blockName);
				} else if (block instanceof BlockLog) {
					registerBlocks("log", blockName);
				} else if (block instanceof BlockDoor) {
					registerBlocks("bluntwood", blockName);
				} else if (block instanceof BlockLeaves) {
					registerBlocks("leaves", blockName);
				} else if (block instanceof BlockOre) {
					registerBlocks("ore", blockName);
				} else if (block instanceof BlockIce) {
					registerBlocks("ice", blockName);
				} else if (block instanceof BlockChest) {
					registerBlocks("squeakywood", blockName);
				} else if (block instanceof BlockGlass) {
					registerBlocks("glass", blockName);
				}
			}
		}
	}

	public Generator createGenerator(@Nonnull final EntityLivingBase entity) {
		final EntityEffectInfo info = RegistryManager.EFFECTS.getEffects(entity);
		
		Variator var;
		if (entity.isChild()) {
			var = this.childVariator;
		} else if (entity instanceof EntityPlayer) {
			var = ModOptions.soundOptions.foostepsQuadruped ? this.playerQuadrupedVariator : this.playerVariator;
		} else {
			var = getVariator(info.variator);
		}
		
		return var.QUADRUPED ? new GeneratorQP(var) : new Generator(var);
	}

	@Nonnull
	private Variator getVariator(@Nonnull final String varName) {
		return this.variators.getOrDefault(varName, this.defaultVariator);
	}

	@Nonnull
	public BlockMap getBlockMap() {
		return this.blockMap;
	}

	/**
	 * Used by the cache routines to resolve a block state that it cannot be solved
	 * using configuration data. Typically it involves deeper analysis of a block
	 * state to determine the correct acoustic profile.
	 *
	 * @param state The state for which an AcousticProfile needs to be resolved
	 * @return AcousticProfile for the state, null otherwise
	 */
	@Nonnull
	public IAcoustic[] resolve(@Nonnull final IBlockState state) {
		return RegistryManager.ACOUSTICS.resolvePrimitive(state);
	}

	public boolean hasFootprint(@Nonnull final IBlockState state) {
		return this.FOOTPRINT_MATERIAL.contains(state.getMaterial()) || this.FOOTPRINT_STATES.contains(state);
	}

	private static Block resolveToBlock(@Nonnull final ItemStack stack) {
		if (!ItemStackUtil.isValidItemStack(stack))
			return null;
		final Item item = stack.getItem();
		if (item instanceof ItemBlock)
			return ((ItemBlock) item).getBlock();
		if (item instanceof ItemBlockSpecial)
			return ((ItemBlockSpecial) item).getBlock();
		return null;
	}

	private void registerFootprint(@Nonnull final String... blocks) {
		for (String b : blocks) {
			boolean materialMatch = false;
			if (b.startsWith("@")) {
				materialMatch = true;
				b = b.substring(1);
			}

			final BlockStateMatcher bi = BlockStateMatcher.create(b);
			if (bi != null) {
				if (materialMatch) {
					final IBlockState state = bi.getBlock().getDefaultState();
					this.FOOTPRINT_MATERIAL.add(state.getMaterial());
				} else {
					this.FOOTPRINT_STATES.addAll(bi.asBlockStates());
				}
			} else {
				ModBase.log().warn("Unable to create matcher for '%s'", b);
			}
		}
	}

	private void registerForgeEntries(@Nonnull final String blockClass, @Nonnull final String... entries) {
		for (final String dictionaryName : entries) {
			final List<ItemStack> stacks = OreDictionary.getOres(dictionaryName, false);
			for (final ItemStack stack : stacks) {
				final Block block = resolveToBlock(stack);
				if (block != null) {
					String blockName = null;
					if (stack.getHasSubtypes() && stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
						try {
							// TODO: Need to sort out with tagging in 1.13
							final int meta = stack.getItem().getMetadata(stack);
							@SuppressWarnings("deprecation")
							final IBlockState state = block.getStateFromMeta(meta);
							blockName = state.toString();
						} catch (@Nonnull final Throwable t) {
							ModBase.log().warn("Unable to resolve blockstate for [%s]",
									ItemStackUtil.getItemName(stack));
						}
					} else {
						blockName = MCHelper.nameOf(block);
					}
					if (blockName != null)
						getBlockMap().register(blockName, blockClass);
					else
						ModBase.log().warn("Unable to obtain block name for ItemStack [%s]", stack.toString());
				}
			}
		}
	}

	private void registerBlocks(@Nonnull final String blockClass, @Nonnull final String... blocks) {
		for (final String s : blocks)
			getBlockMap().register(s, blockClass);
	}
}
