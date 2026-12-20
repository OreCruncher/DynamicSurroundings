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

package org.orecruncher.dsurround.commands;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.client.handlers.effects.EntityChatEffect;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.biome.traits.BiomeTraits;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.dsurround.registry.effect.EntityEffectType;
import org.orecruncher.dsurround.registry.item.IArmorItemData;
import org.orecruncher.dsurround.registry.item.IItemData;
import org.orecruncher.dsurround.registry.item.ItemBehavior.Classification;
import org.orecruncher.dsurround.registry.item.ItemUtils;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeDecorator;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * /dsdump items writes every item to config/dsurround/dumps/items-(time).csv: the class its sounds come from, why, and
 * the sounds it makes (dumpItems).
 * <p>
 * /dsdump entities writes every entity to config/dsurround/dumps/entities-(time).csv: the classes it comes from, its
 * entity tags, effects, footstep variator and chat lines (dumpEntities).
 * <p>
 * /dsdump biomes writes every biome to config/dsurround/dumps/biomes-(time).csv, for seeing how well the biomes in a
 * pack are classified: each biome's mod, its Forge biome dictionary types and whether Forge had to guess them (a
 * biome registered with none: Forge guesses from its climate and logs a warning, read from this session's log), its
 * climate and what it grows, and what the mod's config gives it (background and spot sounds, fog, the config entries
 * that matched). A summary goes to chat. A client command: the mod's biome information is the client's.
 */
@SideOnly(Side.CLIENT)
public final class CommandDSDump extends ClientCommandBase {

	private static final String COMMAND = "dsdump";
	private static final String BIOMES = "biomes";
	private static final String ITEMS = "items";
	private static final String ENTITIES = "entities";
	// Forge's warning for a biome registered without types
	private static final Pattern GUESSED = Pattern.compile("No types have been added to Biome (\\S+?),");

	@Override
	@Nonnull
	public String getName() {
		return COMMAND;
	}

	@Override
	@Nonnull
	public String getUsage(@Nonnull final ICommandSender sender) {
		return "/" + COMMAND + " <" + BIOMES + "|" + ITEMS + "|" + ENTITIES + ">";
	}

	@Override
	@Nonnull
	public List<String> getTabCompletions(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args, @Nullable final net.minecraft.util.math.BlockPos targetPos) {
		return args.length == 1 ? getListOfStringsMatchingLastWord(args, BIOMES, ITEMS, ENTITIES) : Collections.emptyList();
	}

	@Override
	public void execute(@Nullable final MinecraftServer server, @Nonnull final ICommandSender sender,
			@Nonnull final String[] args) throws CommandException {
		if (args.length == 1 && ITEMS.equalsIgnoreCase(args[0])) {
			try {
				final File file = dumpItems();
				sender.sendMessage(new TextComponentString("Items written to " + file.getPath()));
			} catch (final Throwable t) {
				ModBase.log().error("Unable to dump the items", t);
				sender.sendMessage(new TextComponentString("Unable to dump the items: " + t.getMessage()));
			}
			return;
		}
		if (args.length == 1 && ENTITIES.equalsIgnoreCase(args[0])) {
			try {
				final File file = dumpEntities();
				sender.sendMessage(new TextComponentString("Entities written to " + file.getPath()));
			} catch (final Throwable t) {
				ModBase.log().error("Unable to dump the entities", t);
				sender.sendMessage(new TextComponentString("Unable to dump the entities: " + t.getMessage()));
			}
			return;
		}
		if (args.length != 1 || !BIOMES.equalsIgnoreCase(args[0]))
			throw new WrongUsageException(getUsage(sender));
		try {
			final File file = dumpBiomes();
			sender.sendMessage(new TextComponentString("Biomes written to " + file.getPath()));
		} catch (final Throwable t) {
			ModBase.log().error("Unable to dump the biomes", t);
			sender.sendMessage(new TextComponentString("Unable to dump the biomes: " + t.getMessage()));
		}
	}

	@Nonnull
	private static File dumpBiomes() throws IOException {
		final Set<String> guessed = guessedBiomes();
		final List<Biome> biomes = new ArrayList<>(ForgeRegistries.BIOMES.getValuesCollection());
		biomes.sort((a, b) -> String.valueOf(a.getRegistryName()).compareTo(String.valueOf(b.getRegistryName())));

		final File folder = new File(ModBase.dataDirectory(), "dumps");
		folder.mkdirs();
		final String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
		final File file = new File(folder, "biomes-" + stamp + ".csv");

		// Per mod: biomes, without types, guessed, with types worked out, without any sound
		final Map<String, int[]> byMod = new TreeMap<>();
		int total = 0;
		try (final PrintWriter out = new PrintWriter(Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8))) {
			out.println("biome,mod,name,types,typesGuessed,typesAdded,typeSources,temperature,rainfall,canRain,snow,highHumidity,topBlock,"
					+ "fillerBlock,trees,extraTreeChance,grass,flowers,deadBushes,cacti,waterlilies,mushrooms,"
					+ "backgroundSounds,spotSounds,fog,dust,aurora,configEntries");
			for (final Biome biome : biomes) {
				final ResourceLocation key = biome.getRegistryName();
				final String id = key == null ? "?" : key.toString();
				final String mod = key == null ? "?" : key.getResourceDomain();
				final BiomeInfo info = BiomeUtil.getBiomeData(biome);
				final Set<BiomeDictionary.Type> types = BiomeDictionary.getTypes(biome);
				final boolean wasGuessed = guessed.contains(id);
				final int sounds = info.getSoundCount();
				final int spots = info.getSpotSoundCount();
				final BiomeDecorator d = biome.decorator;
				final List<Object> row = new ArrayList<>();
				row.add(id);
				row.add(mod);
				row.add(name(biome));
				row.add(types.stream().map(BiomeDictionary.Type::getName).sorted().collect(Collectors.joining(" ")));
				row.add(wasGuessed);
				final BiomeTraits traits = info.getTraits();
				final Set<String> added = traits == null ? Collections.<String>emptySet() : traits.added();
				row.add(String.join(" ", added));
				row.add(traits == null ? "" : traits.describe());
				row.add(biome.getDefaultTemperature());
				row.add(biome.getRainfall());
				row.add(biome.canRain());
				row.add(biome.getEnableSnow());
				row.add(biome.isHighHumidity());
				row.add(block(biome.topBlock));
				row.add(block(biome.fillerBlock));
				row.add(d == null ? "" : d.treesPerChunk);
				row.add(d == null ? "" : d.extraTreeChance);
				row.add(d == null ? "" : d.grassPerChunk);
				row.add(d == null ? "" : d.flowersPerChunk);
				row.add(d == null ? "" : d.deadBushPerChunk);
				row.add(d == null ? "" : d.cactiPerChunk);
				row.add(d == null ? "" : d.waterlilyPerChunk);
				row.add(d == null ? "" : d.mushroomsPerChunk);
				row.add(sounds);
				row.add(spots);
				row.add(info.getHasFog());
				row.add(info.getHasDust());
				row.add(info.getHasAurora());
				row.add(String.join("; ", info.getComments()));
				out.println(row.stream().map(CommandDSDump::csv).collect(Collectors.joining(",")));

				final int[] counts = byMod.computeIfAbsent(mod, k -> new int[5]);
				counts[0]++;
				if (types.isEmpty())
					counts[1]++;
				if (wasGuessed)
					counts[2]++;
				if (!added.isEmpty())
					counts[3]++;
				if (sounds == 0 && spots == 0)
					counts[4]++;
				total++;
			}
		}

		ModBase.log().info("/dsdump biomes: %d biomes written to %s", total, file.getPath());
		ModBase.log().info("  mod: biomes / no types / types guessed by Forge / types worked out by DS / no sounds from DS");
		for (final Map.Entry<String, int[]> e : byMod.entrySet()) {
			final int[] c = e.getValue();
			ModBase.log().info("  %s: %d / %d / %d / %d / %d", e.getKey(), c[0], c[1], c[2], c[3], c[4]);
		}
		return file;
	}

	/**
	 * The biomes Forge had to guess the types of, by registry name, from this session's log
	 */
	@Nonnull
	private static Set<String> guessedBiomes() {
		final Set<String> result = new HashSet<>();
		final File log = new File(Minecraft.getMinecraft().mcDataDir, "logs/latest.log");
		if (!log.exists())
			return result;
		// A line at a time: read whole, a long session's log (hundreds of megabytes in a big pack) was all in memory
		try (Stream<String> lines = Files.lines(log.toPath(), StandardCharsets.ISO_8859_1)) {
			lines.forEach(line -> {
				final Matcher m = GUESSED.matcher(line);
				if (m.find())
					result.add(m.group(1));
			});
		} catch (final IOException | UncheckedIOException e) {
			ModBase.log().warn("Unable to read %s for the biomes Forge guessed: %s", log, e.getMessage());
		}
		return result;
	}

	@Nonnull
	private static String name(@Nonnull final Biome biome) {
		try {
			return biome.getBiomeName();
		} catch (final Throwable t) {
			return "";
		}
	}

	@Nonnull
	private static String block(@Nullable final IBlockState state) {
		if (state == null)
			return "";
		final ResourceLocation key = state.getBlock().getRegistryName();
		return key == null ? state.toString() : key.toString();
	}

	/**
	 * Every item, the class its sounds come from and why (the 26.x line's ItemAudit, written as a file), and the sounds
	 * it makes: taken in hand, swung, used, worn. A per mod count of each class goes to the log, the items of no class
	 * first: those play their own sound or the default click.
	 */
	@Nonnull
	private static File dumpItems() throws IOException {
		final List<Item> items = new ArrayList<>(ForgeRegistries.ITEMS.getValuesCollection());
		items.sort((a, b) -> String.valueOf(a.getRegistryName()).compareTo(String.valueOf(b.getRegistryName())));

		final File folder = new File(ModBase.dataDirectory(), "dumps");
		folder.mkdirs();
		final String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
		final File file = new File(folder, "items-" + stamp + ".csv");

		final Map<String, Map<String, Integer>> byMod = new TreeMap<>();
		int total = 0;
		try (final PrintWriter out = new PrintWriter(Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8))) {
			out.println("item,mod,name,javaClass,itemClass,why,equipSound,swingSound,useSound,armorSound,footArmorSound");
			for (final Item item : items) {
				final ItemStack stack = new ItemStack(item);
				final Classification why = RegistryManager.ITEMS.explain(item);
				final IItemData data = ItemUtils.getItemData(item);
				final String id = String.valueOf(item.getRegistryName());
				final String mod = item.getRegistryName() == null ? "" : item.getRegistryName().getResourceDomain();
				String name;
				try {
					name = stack.getDisplayName();
				} catch (final Throwable t) {
					name = "";
				}
				String armor = "", foot = "";
				if (data instanceof IArmorItemData) {
					armor = String.valueOf(((IArmorItemData) data).getArmorSound(stack));
					foot = String.valueOf(((IArmorItemData) data).getFootArmorSound(stack));
				}
				out.println(String.join(",", csv(id), csv(mod), csv(name), csv(item.getClass().getName()),
						csv(data.getItemClass()), csv(why.reason), csv(soundName(data.getEquipSound(stack))),
						csv(soundName(data.getSwingSound(stack))), csv(soundName(data.getUseSound(stack))), csv(armor),
						csv(foot)));
				byMod.computeIfAbsent(mod, k -> new TreeMap<>()).merge(String.valueOf(data.getItemClass()), 1,
						Integer::sum);
				total++;
			}
		}

		ModBase.log().info("/dsdump items: %d items written to %s", total, file.getPath());
		for (final Map.Entry<String, Map<String, Integer>> e : byMod.entrySet())
			ModBase.log().info("  %s: %s", e.getKey(), e.getValue());
		return file;
	}

	/**
	 * Every entity the game has registered, for writing entity tags and chat lines for a pack's mobs: its id, name and
	 * Java class, the game's class it comes from and the classes between, the mod's entity tags it is in, its effects
	 * and where they came from (its own tags or entities.json entry, or a class it comes from), its footstep variator,
	 * and what its chat lines are keyed by. A per mod count goes to the log: living entities, those with effects, those
	 * with lines.
	 */
	@Nonnull
	private static File dumpEntities() throws IOException {
		final List<ResourceLocation> ids = new ArrayList<>(EntityList.getEntityNameList());
		ids.sort((a, b) -> a.toString().compareTo(b.toString()));

		final File folder = new File(ModBase.dataDirectory(), "dumps");
		folder.mkdirs();
		final String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
		final File file = new File(folder, "entities-" + stamp + ".csv");

		final Map<String, int[]> byMod = new TreeMap<>();
		int total = 0;
		try (final PrintWriter out = new PrintWriter(Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8))) {
			out.println("entity,mod,name,javaClass,gameClass,classesBetween,living,dsTags,effects,effectsFrom,variator,chatLines");
			for (final ResourceLocation id : ids) {
				final Class<? extends Entity> clazz = EntityList.getClass(id);
				if (clazz == null)
					continue;
				final boolean living = EntityLivingBase.class.isAssignableFrom(clazz);
				final EntityEffectInfo info = RegistryManager.EFFECTS.getEffects(clazz);
				final Class<?> from = RegistryManager.EFFECTS.effectsFrom(clazz);
				final List<String> between = new ArrayList<>();
				Class<?> game = clazz.getSuperclass();
				while (game != null && !game.getName().startsWith("net.minecraft.")) {
					between.add(game.getSimpleName());
					game = game.getSuperclass();
				}
				if (clazz.getName().startsWith("net.minecraft."))
					game = clazz;
				final String chat = living ? EntityChatEffect.chatSourceOf(id.toString(), clazz) : null;
				final List<String> row = new ArrayList<>();
				row.add(id.toString());
				row.add(id.getResourceDomain());
				row.add(entityName(id));
				row.add(clazz.getName());
				row.add(game == null ? "" : game.getSimpleName());
				row.add(String.join(" > ", between));
				row.add(String.valueOf(living));
				row.add(String.join(" ", RegistryManager.TAGS.tagsOf(clazz)));
				row.add(info.effects().stream().map(EntityEffectType::getName).sorted().collect(Collectors.joining(" ")));
				row.add(from == null ? "" : from.getSimpleName());
				row.add(info.variator);
				row.add(chat == null ? "" : chat);
				out.println(row.stream().map(CommandDSDump::csv).collect(Collectors.joining(",")));

				final int[] counts = byMod.computeIfAbsent(id.getResourceDomain(), k -> new int[3]);
				if (living) {
					counts[0]++;
					if (!info.effects().isEmpty())
						counts[1]++;
					if (chat != null)
						counts[2]++;
				}
				total++;
			}
		}

		ModBase.log().info("/dsdump entities: %d entities written to %s", total, file.getPath());
		ModBase.log().info("  mod: living entities / with effects from DS / with chat lines");
		for (final Map.Entry<String, int[]> e : byMod.entrySet()) {
			final int[] c = e.getValue();
			ModBase.log().info("  %s: %d / %d / %d", e.getKey(), c[0], c[1], c[2]);
		}
		return file;
	}

	@Nonnull
	private static String entityName(@Nonnull final ResourceLocation id) {
		try {
			final String key = "entity." + EntityList.getTranslationName(id) + ".name";
			return I18n.hasKey(key) ? I18n.format(key) : "";
		} catch (final Throwable t) {
			return "";
		}
	}

	@Nonnull
	private static String soundName(@Nullable final SoundEffect sound) {
		return sound == null ? "" : sound.getSoundName();
	}

	@Nonnull
	private static String csv(@Nullable final Object value) {
		final String s = String.valueOf(value == null ? "" : value);
		if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0)
			return s;
		return '"' + s.replace("\"", "\"\"") + '"';
	}
}
