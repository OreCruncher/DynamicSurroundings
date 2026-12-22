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

package org.orecruncher.dsurround.registry.tags;

import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.blockstate.BlockStateMatcher;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.effect.EntityChat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Block tags, the mod's own, as the 26.x line has (1.12.2 has none of the game's). Laid out as 26.x's:
 * {@code dsurround:effects/floor_squeaks} is defined by every
 * {@code assets/<namespace>/dsconfigs/tags/block/effects/floor_squeaks.json}, in mod jars (the mod's own carries
 * other mods' namespaces) and resource packs, then {@code config/dsurround/configs/<namespace>/tags/block/...}, found
 * as every config file is (ConfigFiles). A namespace that isn't an installed mod's is skipped, but for files a
 * player's resource pack brings. 1.12.2's resource manager can't list a
 * folder, so the files looked for are those of the tags the mod uses ({@link BlockTags}) and of the tags they name.
 * A config file's {@code tags} section ({@code "effects/floor_squeaks": [...]}) adds to them, for players' external
 * config files. Entries:
 * <ul>
 * <li>a block, {@code minecraft:planks}, or some of its states, {@code minecraft:planks[variant=oak]} (as block
 * names are written elsewhere in the config);</li>
 * <li>{@code ore:plankWood}: the blocks of the ore dictionary's items by that name, which picks up mods' blocks
 * (only those with an item, placed as that item places them);</li>
 * <li>{@code #floor_squeaks}: another tag's members.</li>
 * </ul>
 * A tag in several files has all their entries. Members are the block states themselves, so a check is a map and a
 * set lookup.
 * <p>
 * Entity tags the same way, under {@code tags/entity_type/} ({@link EntityTags}; a config file's {@code entityTags}
 * section): entries are entity ids ({@code minecraft:zombie}; one without a namespace is the game's), with
 * {@code minecraft:player} for every player, and {@code #tags}. Members are the entity classes, exactly: a class
 * that comes from a member isn't one (the effects registry has its own rule for those).
 * <p>
 * Biome tags the same way, under {@code tags/worldgen/biome/} ({@link BiomeTags}: {@code is_<type>} for each biome
 * dictionary type; a config file's {@code biomeTags} section): entries are biome ids ({@code minecraft:} when none
 * is named) and {@code #tags}. Members are ids, as the 26.x line matches biomes by id, so a biome met later that
 * wasn't registered (OTG's, BiomeRegistry.resolve) is in a tag by its name. A biome in {@code is_forest} has FOREST,
 * given as its dictionary types are (BiomeHandler, BiomeTraits): loaded before the biome registry. Client only.
 */
@SideOnly(Side.CLIENT)
public final class TagRegistry extends Registry {

	private final Map<String, List<String>> definitions = new TreeMap<>();
	// Replaced whole on a load, as biomeTags: read from the chunk builders (the seasonal tints) and the enhanced sounds'
	// workers (block acoustics)
	private volatile Map<String, Set<IBlockState>> tags = Collections.emptyMap();
	// Block tags the block rules name (blocks.json's "#tag" entries), read beside the mod's own
	private final Set<String> named = new java.util.TreeSet<>();
	private final Map<String, List<String>> entityDefinitions = new TreeMap<>();
	private volatile Map<String, Set<Class<? extends Entity>>> entityTags = Collections.emptyMap();
	private final Map<String, List<String>> biomeDefinitions = new TreeMap<>();
	// Replaced whole on a load: read by the seasonal tints from the chunk builders' threads
	private volatile Map<String, Set<ResourceLocation>> biomeTags = Collections.emptyMap();

	// Where the tag files are found: the game's packs and jars, or the shipped files in a test
	private final Function<Consumer<String>, ConfigFiles.Sources> sources;
	@Nullable
	private final Path folder;

	public TagRegistry() {
		this(GameConfigSources::client,
				ModBase.dataDirectory() == null ? null : ModBase.dataDirectory().toPath().resolve("configs"));
	}

	/**
	 * Tags read from these sources, then the config folder's configs (none if null)
	 */
	public TagRegistry(@Nonnull final Function<Consumer<String>, ConfigFiles.Sources> sources,
			@Nullable final Path folder) {
		super("Tag Registry");
		this.sources = sources;
		this.folder = folder;
	}

	@Override
	protected void preInit() {
		this.definitions.clear();
		this.tags = Collections.emptyMap();
		this.named.clear();
		this.entityDefinitions.clear();
		this.entityTags = Collections.emptyMap();
		this.biomeDefinitions.clear();
		this.biomeTags = Collections.emptyMap();
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		TagResolver.merge(this.definitions, cfg.tags);
		for (final BlockConfig rule : cfg.blocks)
			for (final String entry : rule.blocks)
				if (entry != null && entry.trim().startsWith("#"))
					this.named.add(TagResolver.normalize(entry.trim().substring(1)));
		TagResolver.merge(this.entityDefinitions, cfg.entityTags);
		TagResolver.merge(this.biomeDefinitions, cfg.biomeTags);
	}

	@Override
	protected void postInit() {
		final Consumer<String> problems = message -> ModBase.log().warn("[Tags] %s", message);
		final ConfigFiles.Sources found = this.sources.apply(problems);
		final List<String> blockTags = new ArrayList<>(BlockTags.ALL);
		blockTags.addAll(this.named);
		TagResolver.load(this.definitions, blockTags, new TagFiles(TagResolver.BLOCK, found, this.folder, problems));
		final Map<String, Set<IBlockState>> resolved = TagResolver.resolve(this.definitions, TagRegistry::statesOf,
				ReferenceOpenHashSet::new, msg -> ModBase.log().warn(msg));
		this.tags = new Object2ObjectOpenHashMap<>(resolved);

		final List<String> entityTags = new ArrayList<>(EntityTags.ALL);
		entityTags.addAll(chatTags(found, this.folder));
		TagResolver.load(this.entityDefinitions, entityTags,
				new TagFiles(TagResolver.ENTITY_TYPE, found, this.folder, problems));
		final Map<String, Set<Class<? extends Entity>>> entities = TagResolver.resolve(this.entityDefinitions,
				entry -> entityClassesOf(entry, found::installed), ReferenceOpenHashSet::new, msg -> ModBase.log().warn(msg));
		this.entityTags = new Object2ObjectOpenHashMap<>(entities);

		final List<String> types = new ArrayList<>();
		for (final BiomeDictionary.Type type : BiomeUtil.getBiomeTypes())
			types.add(type.getName());
		Collections.sort(types);
		TagResolver.load(this.biomeDefinitions, BiomeTags.all(types),
				new TagFiles(TagResolver.BIOME, found, this.folder, problems));
		final Map<String, Set<ResourceLocation>> biomes = TagResolver.resolve(this.biomeDefinitions,
				entry -> biomeIdsOf(entry, found::installed), ObjectOpenHashSet::new, msg -> ModBase.log().warn(msg));
		this.biomeTags = new Object2ObjectOpenHashMap<>(biomes);
	}

	@Override
	protected void complete() {
		this.tags.forEach((name, members) -> ModBase.log().info("[%s] %s: %d block states", getName(), name,
				members.size()));
		this.entityTags.forEach((name, members) -> ModBase.log().info("[%s] %s: %d entity types", getName(), name,
				members.size()));
		this.biomeTags.forEach((name, members) -> ModBase.log().info("[%s] %s: %d biomes", getName(), name,
				members.size()));
	}

	/**
	 * Whether an entity class is in an entity tag (a name from {@link EntityTags}, or any other entity tag defined):
	 * the class itself, not one it comes from
	 */
	public boolean is(@Nonnull final String tag, @Nonnull final Class<? extends Entity> entity) {
		final Set<Class<? extends Entity>> members = this.entityTags.get(tag);
		return members != null && members.contains(entity);
	}

	/**
	 * The entity tags an entity class is in, by name, for the diagnostics overlay's entity view
	 */
	@Nonnull
	public List<String> tagsOf(@Nonnull final Class<? extends Entity> entity) {
		final List<String> result = new ArrayList<>();
		this.entityTags.forEach((name, members) -> {
			if (members.contains(entity))
				result.add(name);
		});
		Collections.sort(result);
		return result;
	}

	/**
	 * Whether a biome, by its id, is in a biome tag ({@link BiomeTags})
	 */
	public boolean is(@Nonnull final String tag, @Nonnull final ResourceLocation biome) {
		final Set<ResourceLocation> members = this.biomeTags.get(tag);
		return members != null && members.contains(biome);
	}

	/**
	 * The biome tags a biome is in, by name
	 */
	@Nonnull
	public List<String> tagsOf(@Nonnull final ResourceLocation biome) {
		final List<String> result = new ArrayList<>();
		this.biomeTags.forEach((name, members) -> {
			if (members.contains(biome))
				result.add(name);
		});
		Collections.sort(result);
		return result;
	}

	/**
	 * Whether a block state is in a tag (a name from {@link BlockTags})
	 */
	public boolean is(@Nonnull final String tag, @Nonnull final IBlockState state) {
		final Set<IBlockState> members = this.tags.get(tag);
		return members != null && members.contains(state);
	}

	/**
	 * A block tag's states (a name from {@link BlockTags}, or one a block rule names; without a namespace,
	 * {@code dsurround:}), or null for a tag nothing defines
	 */
	@Nullable
	public Set<IBlockState> statesOfTag(@Nonnull final String tag) {
		final Set<IBlockState> members = this.tags.get(TagResolver.normalize(tag));
		return members == null ? null : Collections.unmodifiableSet(members);
	}

	/**
	 * The tags a block state is in, by name, for the diagnostics overlay's block view
	 */
	@Nonnull
	public List<String> tagsOf(@Nonnull final IBlockState state) {
		final List<String> result = new ArrayList<>();
		this.tags.forEach((name, members) -> {
			if (members.contains(state))
				result.add(name);
		});
		Collections.sort(result);
		return result;
	}

	/**
	 * The entity tags entity_chat.json's keys name ("#mypack:goblins"), as the block rules' "#tag" entries are named:
	 * a pack's tag named only there, and not in entityTags, was never read, and its mobs said nothing. Its problems
	 * are the chat loader's to report
	 */
	@Nonnull
	static List<String> chatTags(@Nonnull final ConfigFiles.Sources found, @Nullable final Path folder) {
		final Consumer<String> quiet = message -> {
		};
		final List<String> names = new ArrayList<>();
		for (final ConfigFile file : ConfigFiles.find(EntityChat.FILE_NAME, found, folder, quiet)) {
			final JsonElement content = ConfigReader.parse(file, quiet);
			if (content instanceof JsonObject)
				for (final Map.Entry<String, JsonElement> entry : ((JsonObject) content).entrySet()) {
					final String key = entry.getKey().trim();
					if (key.startsWith("#") && key.length() > 1)
						names.add(TagResolver.normalize(key.substring(1)));
				}
		}
		return names;
	}

	/**
	 * Reads a tag's files where every config file is found (ConfigFiles: ours first, then each namespace
	 * alphabetically, from the lowest pack up, an uninstalled mod's only from a player's pack; then the player's
	 * config/dsurround/configs): it had a finder of its own, which never read the config folder
	 */
	private static final class TagFiles implements Function<String, List<String>> {

		private final String kind;
		private final ConfigFiles.Sources sources;
		@Nullable
		private final Path folder;
		private final Consumer<String> problems;

		TagFiles(@Nonnull final String kind, @Nonnull final ConfigFiles.Sources sources, @Nullable final Path folder,
				@Nonnull final Consumer<String> problems) {
			this.kind = kind;
			this.sources = sources;
			this.folder = folder;
			this.problems = problems;
		}

		@Override
		@Nonnull
		public List<String> apply(@Nonnull final String tag) {
			// The path within dsconfigs, which ConfigFiles adds
			final String path = TagResolver.filePath(this.kind, tag).substring(ConfigFiles.FOLDER.length() + 1);
			final List<String> entries = new ArrayList<>();
			for (final ConfigFile file : ConfigFiles.find(path, this.sources, this.folder, this.problems)) {
				try (final Reader reader = new StringReader(file.text())) {
					entries.addAll(TagResolver.parseFile(reader));
				} catch (final Throwable t) {
					this.problems.accept(String.format("Tag file %s from %s is not read: %s", path, file.source(),
							t.getMessage()));
				}
			}
			return entries;
		}
	}

	/**
	 * The entity classes an entity tag entry names: the game's or a mod's entity by id ({@code minecraft:} when it
	 * names no namespace), or every player for {@code minecraft:player}; none for an id nothing has (logged, but
	 * quietly for a mod that isn't installed: a pack's tag may name mods it doesn't have)
	 *
	 * @param installed whether a namespace is an installed mod's, as the config files are found (the sources': Forge's
	 *                  loader is asked in game, and isn't there in the tests)
	 */
	@Nonnull
	public static Collection<Class<? extends Entity>> entityClassesOf(@Nonnull final String entry,
			@Nonnull final Predicate<String> installed) {
		final String id = entityId(entry);
		if (PLAYER.equals(id))
			return Collections.singletonList(EntityPlayer.class);
		final Class<? extends Entity> type = EntityList.getClass(new ResourceLocation(id));
		if (type != null)
			return Collections.singletonList(type);
		final String namespace = id.substring(0, id.indexOf(':'));
		if ("minecraft".equals(namespace) || installed.test(namespace))
			ModBase.log().warn("[Tags] '%s' in an entity tag is not an entity", entry);
		else
			ModBase.log().debug("[Tags] '%s' in an entity tag is from %s, not installed", entry, namespace);
		return Collections.emptyList();
	}

	private static final String PLAYER = "minecraft:player";

	/**
	 * The biome a biome tag entry names, by id ({@code minecraft:} when it names no namespace). An id the biome
	 * registry doesn't have is kept, as a mod can make biomes it never registers (OTG), but logged; one of a mod that
	 * isn't installed is left out, quietly (a pack's tag may name mods it doesn't have)
	 *
	 * @param installed whether a namespace is an installed mod's (see {@link #entityClassesOf})
	 */
	@Nonnull
	public static Collection<ResourceLocation> biomeIdsOf(@Nonnull final String entry,
			@Nonnull final Predicate<String> installed) {
		final ResourceLocation id = new ResourceLocation(entityId(entry));
		if (Biome.REGISTRY.containsKey(id))
			return Collections.singletonList(id);
		final String namespace = id.getResourceDomain();
		if ("minecraft".equals(namespace) || installed.test(namespace)) {
			ModBase.log().warn("[Tags] '%s' in a biome tag is not a registered biome (kept, for one made later)", entry);
			return Collections.singletonList(id);
		}
		ModBase.log().debug("[Tags] '%s' in a biome tag is from %s, not installed", entry, namespace);
		return Collections.emptyList();
	}

	/**
	 * An entity or biome tag entry as an id: lower case, the game's namespace when it names none
	 */
	@Nonnull
	static String entityId(@Nonnull final String entry) {
		final String id = entry.trim().toLowerCase(Locale.ROOT);
		return id.indexOf(':') < 0 ? "minecraft:" + id : id;
	}

	/**
	 * The block states a config entry names: a block as written elsewhere in the configs (with states) or
	 * {@code ore:<name>}; none, with the reason logged, for an entry that names nothing
	 */
	@Nonnull
	public static Collection<IBlockState> statesOf(@Nonnull final String entry) {
		if (entry.startsWith("ore:"))
			return oreStates(entry.substring(4));
		final BlockStateMatcher matcher = BlockStateMatcher.create(entry);
		if (matcher == null) {
			// The matcher has said why
			return Collections.emptyList();
		}
		return matcher.asBlockStates();
	}

	/**
	 * The block states the ore dictionary's items by a name place: every state of a block whose item has no
	 * subtypes, or is listed for all of them; otherwise those that drop the listed one
	 */
	@Nonnull
	private static Collection<IBlockState> oreStates(@Nonnull final String name) {
		final List<IBlockState> result = new ArrayList<>();
		for (final ItemStack stack : OreDictionary.getOres(name, false)) {
			final Block block = Block.getBlockFromItem(stack.getItem());
			if (block == Blocks.AIR)
				continue;
			final List<IBlockState> states = block.getBlockState().getValidStates();
			if (!stack.getHasSubtypes() || stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
				result.addAll(states);
				continue;
			}
			final int meta = stack.getItem().getMetadata(stack);
			for (final IBlockState state : states) {
				try {
					if (block.damageDropped(state) == meta)
						result.add(state);
				} catch (final Throwable t) {
					ModBase.log().warn("Unable to match the states of %s to ore dictionary entry %s", block, name);
					break;
				}
			}
		}
		return result;
	}
}
