// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/ThinnedLeaves.java @ bfd6bb0f08
// 26.x not taken: 6dab5682bf its sprite loader and section compiler hooks: 1.12.2 registers the copies as the block atlas is loaded (MixinTextureMap, Forge's custom sprite loaders) and swaps the model as BlockRendererDispatcher draws a block (MixinBlockRendererDispatcher); quads have no layer, so the block's layer (cutout) decides
// 26.x not taken: df1d939951 its section build samples for /dsprofile: 1.12.2's recordings have no section build events
// 26.x not taken: 0455e50f its copies are newer Minecraft's NativeImages and section layers: here TextureAtlasSprites made as the block atlas stitches (ThinnedSprite)
// 26.x not taken: bfd6bb0f the lists were capped here already (MOST_LISTS), a build's blocks let go as the next starts (meshing), and the copies are made at the stitch, not per thinning
// 26.x not taken: 6c95c9ea the layer is read from the build itself (MinecraftForgeClient.getRenderLayer): Fast leaves are built solid and never thin

package org.orecruncher.dsurround.effects.seasons;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.lang3.tuple.Pair;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Leaves thinning out in late autumn and winter (see {@link LeafThinning} for how bare, and when). Each leaf texture in
 * the block atlas gets thinned copies as the atlas is loaded (MixinTextureMap: Forge's custom sprite loaders, made from
 * the original's pixels), and as a chunk is built a leaf block's model is swapped (MixinBlockRendererDispatcher) for
 * one whose quads are drawn with the copy its patch calls for. The game's own leaf textures stay as they are, so items,
 * particles and anything drawn outside a chunk keep their leaves.
 * <p>
 * The model is swapped where BlockRendererDispatcher hands it to the block model renderer, so vanilla's renderer and
 * Forge's light pipeline both draw the thinned quads, and mods' plain leaves too. Leaves drawn in the solid layer (Fast
 * graphics) don't thin: there is nothing under a hole. Leaf textures are known by name ({@code leaves} in their path),
 * with gaps in them and no translucent pixels. Whether a block's leaves thin at all is {@link SeasonalTints}' to say:
 * leaves (by material), not evergreen, in a biome with seasons.
 */
@SideOnly(Side.CLIENT)
public final class ThinnedLeaves {

    /**
     * The stage of a leaf block left out altogether: its leaf quads aren't drawn
     */
    public static final int REMOVED = LeafThinning.STAGES + 1;

    private static final String NAMESPACE = "dsurround";
    private static final String FOLDER = "blocks/thinned/";
    // The block atlas' base path (the item and other atlases have their own)
    private static final String BLOCK_ATLAS = "textures";

    /**
     * The block being built on this thread: set as its model is handed over, cleared once it is drawn
     */
    private static final class Meshing {
        boolean active;
        int x, y, z;
        @Nullable
        IBlockAccess blocks;
        final BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();
        // A model's quad list as each stage draws it, for the atlas it was made with: found by the quads in it, as
        // multipart and many mods' models make a new list each time (by the list, the map grew every chunk built)
        final ListsByContent<BakedQuad, List<BakedQuad>[]> lists = new ListsByContent<>(MOST_LISTS);
        int generation = -1;
        final Thinned model = new Thinned();
        // The renderBlock calls under way on this thread, one entry each: what the outer one had noted (an Outer), or
        // NOTHING. A model drawing another block from inside its own (a mod's) would otherwise leave the outer leaf's
        // wrapper emptied mid-draw
        final ArrayDeque<Object> calls = new ArrayDeque<>();

        void clear() {
            this.active = false;
            this.blocks = null;
            this.model.set(null, 0, null);
        }
    }

    // A renderBlock call with nothing of an outer one's to give back
    private static final Object NOTHING = new Object();

    /**
     * What a renderBlock had noted, kept while a block drawn from inside it is built
     */
    private static final class Outer {
        final boolean active;
        final int x, y, z;
        @Nullable
        final IBlockAccess blocks;
        @Nullable
        final IBakedModel model;
        final int stage;
        @Nullable
        final Meshing meshing;

        Outer(Meshing from) {
            this.active = from.active;
            this.x = from.x;
            this.y = from.y;
            this.z = from.z;
            this.blocks = from.blocks;
            this.model = from.model.model;
            this.stage = from.model.stage;
            this.meshing = from.model.meshing;
        }

        void restore(Meshing to) {
            to.active = this.active;
            to.x = this.x;
            to.y = this.y;
            to.z = this.z;
            to.blocks = this.blocks;
            to.model.set(this.model, this.stage, this.meshing);
        }
    }

    // The most quad lists a thread keeps, against models making new quads each time (a pack's leaf blocks' models
    // with their variants come to a few hundred)
    static final int MOST_LISTS = 4096;

    // The most calls kept: deeper than any real nesting, so what is left is calls a throw cut short
    private static final int MOST_NESTED = 8;

    private static final ThreadLocal<Meshing> MESHING = ThreadLocal.withInitial(Meshing::new);

    // Each leaf texture's thinned copies by name, registered as the atlas loads, and then each leaf sprite's copies in
    // the atlas, by the sprite itself (identity: the models' quads hold these very sprites)
    @Lifetime(value = Lifetime.Scope.GAME, note = "replaced as the block atlas loads")
    private static volatile Map<String, ResourceLocation[]> stitching = Collections.emptyMap();
    @Lifetime(value = Lifetime.Scope.GAME, note = "replaced as the block atlas loads")
    private static volatile Map<TextureAtlasSprite, TextureAtlasSprite[]> sprites = Collections.emptyMap();
    private static volatile int generation;

    private ThinnedLeaves() {
    }

    /**
     * Whether the block atlas has thinned leaves
     */
    public static boolean available() {
        return !sprites.isEmpty();
    }

    // ---- Loading the block atlas ------------------------------------------------------------------------------

    /**
     * From MixinTextureMap, once every sprite of an atlas is registered and before any is loaded: for the block atlas,
     * each leaf texture's thinned copies registered too, each loaded from the original's pixels
     */
    public static void register(TextureMap map, Map<String, TextureAtlasSprite> registered) {
        if (!BLOCK_ATLAS.equals(map.getBasePath()))
            return;
        Map<String, ResourceLocation[]> names = new HashMap<>();
        try {
            for (String name : new ArrayList<>(registered.keySet())) {
                var location = new ResourceLocation(name);
                if (!location.getResourcePath().contains("leaves") || location.getResourcePath().startsWith(FOLDER))
                    continue;
                var copies = new ResourceLocation[LeafThinning.STAGES];
                for (int stage = 1; stage <= LeafThinning.STAGES; stage++) {
                    copies[stage - 1] = copyName(location, stage);
                    map.setTextureEntry(new ThinnedSprite(copies[stage - 1].toString(), location, stage));
                }
                names.put(name, copies);
            }
        } catch (RuntimeException e) {
            ModBase.log().error("Unable to add thinned leaves to the block atlas", e);
        }
        stitching = names;
    }

    /**
     * Once the block atlas is stitched: which sprites are each leaf sprite's thinned copies
     */
    @SubscribeEvent
    public static void stitched(TextureStitchEvent.Post event) {
        var map = event.getMap();
        if (!BLOCK_ATLAS.equals(map.getBasePath()))
            return;
        var missing = map.getMissingSprite();
        var found = new IdentityHashMap<TextureAtlasSprite, TextureAtlasSprite[]>();
        stitching.forEach((name, copyNames) -> {
            var sprite = map.getTextureExtry(name);
            if (sprite == null || sprite == missing)
                return;
            var copies = new TextureAtlasSprite[copyNames.length];
            for (int i = 0; i < copyNames.length; i++) {
                copies[i] = map.getTextureExtry(copyNames[i].toString());
                if (copies[i] == null || copies[i] == missing || !(copies[i] instanceof ThinnedSprite) || !((ThinnedSprite) copies[i]).made)
                    return;
            }
            found.put(sprite, copies);
        });
        stitching = Collections.emptyMap();
        sprites = found;
        generation++;
        ModBase.log().info("Thinned leaves made for %d leaf textures", found.size());
    }

    static ResourceLocation copyName(ResourceLocation name, int stage) {
        return new ResourceLocation(NAMESPACE, FOLDER + name.getResourceDomain() + "/" + name.getResourcePath() + "_" + stage);
    }

    /**
     * A thinned copy of a leaf texture, made from the original's pixels once it is loaded: not stitched at all where
     * the original isn't a leaf texture with gaps (animated, translucent, or solid)
     */
    private static final class ThinnedSprite extends TextureAtlasSprite {
        private final ResourceLocation original;
        private final int stage;
        boolean made;

        ThinnedSprite(String name, ResourceLocation original, int stage) {
            super(name);
            this.original = original;
            this.stage = stage;
        }

        @Override
        public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
            return true;
        }

        @Override
        public Collection<ResourceLocation> getDependencies() {
            return Collections.singletonList(this.original);
        }

        /**
         * Forge's: false to be stitched
         */
        @Override
        public boolean load(IResourceManager manager, ResourceLocation location, Function<ResourceLocation, TextureAtlasSprite> textureGetter) {
            this.made = false;
            try {
                var source = textureGetter.apply(this.original);
                if (source == null || source.getFrameCount() != 1 || source.hasAnimationMetadata())
                    return true;
                int width = source.getIconWidth();
                int height = source.getIconHeight();
                var levels = source.getFrameTextureData(0);
                if (levels == null || levels.length == 0 || levels[0] == null || levels[0].length != width * height)
                    return true;
                var pixels = levels[0];
                if (!isLeafTexture(pixels))
                    return true;
                int[] drops = LeafThinning.dropStages(pixels, width, height, this.original.hashCode());
                var copy = pixels.clone();
                for (int i = 0; i < drops.length; i++)
                    if (drops[i] != 0 && drops[i] <= this.stage)
                        copy[i] = 0;
                this.width = width;
                this.height = height;
                this.framesTextureData.clear();
                // As many levels as the original's (the atlas' mipmap levels, the rest made from the first)
                var frame = new int[levels.length][];
                frame[0] = copy;
                this.framesTextureData.add(frame);
                this.made = true;
                return false;
            } catch (RuntimeException e) {
                ModBase.log().error(String.format("Unable to make thinned leaves of %s", this.original), e);
                return true;
            }
        }
    }

    /**
     * A texture with gaps (some pixels clear) and nothing in between (no translucent pixels)
     */
    static boolean isLeafTexture(int[] argb) {
        boolean gaps = false;
        for (int pixel : argb) {
            int alpha = pixel >>> 24;
            if (alpha == 0)
                gaps = true;
            else if (alpha != 255)
                return false;
        }
        return gaps;
    }

    // ---- Building chunks --------------------------------------------------------------------------------------

    /**
     * From MixinBlockRendererDispatcher, the model a block of a chunk being built is drawn with: a leaf block's
     * thinned, as its season draws it. Every block built in any layer is noted as the one being built, for
     * {@link #shade}
     */
    public static IBakedModel model(IBlockAccess blocks, IBakedModel model, IBlockState state, BlockPos pos) {
        var look = SeasonalTints.look();
        if (!look.thinning())
            return model;
        var layer = MinecraftForgeClient.getRenderLayer();
        // Not outside a chunk build
        if (layer == null)
            return model;
        // Every block built is noted, whatever its layer, for the shade of the leaves beside it: a solid trunk inside
        // a bare crown is lit as the crown thins
        var meshing = MESHING.get();
        meshing.active = true;
        meshing.blocks = blocks;
        meshing.x = pos.getX();
        meshing.y = pos.getY();
        meshing.z = pos.getZ();
        // Only leaves in a cutout layer thin (Fast leaves are solid: there is nothing under a hole)
        if (layer != BlockRenderLayer.CUTOUT && layer != BlockRenderLayer.CUTOUT_MIPPED || sprites.isEmpty())
            return model;
        var clean = state instanceof IExtendedBlockState ? ((IExtendedBlockState) state).getClean() : state;
        // Any leaf block that can thin, bare or not now: the record holds for any place in the year
        if (SeasonalTints.isTurningLeaves(clean))
            SeasonalSections.touched(meshing.x, meshing.y, meshing.z);
        int stage = SeasonalTints.thinningStage(look, blocks, clean, meshing.x, meshing.y, meshing.z, meshing.scratch);
        if (stage == 0)
            return model;
        int current = generation;
        if (meshing.generation != current) {
            meshing.lists.clear();
            meshing.generation = current;
        }
        meshing.model.set(model, stage, meshing);
        return meshing.model;
    }

    /**
     * From MixinBlockRendererDispatcher, as a block is to be drawn: inside another's drawing (the same blocks), what
     * that one noted is kept for it
     */
    public static void meshing(IBlockAccess blocks) {
        var meshing = MESHING.get();
        // Calls whose RETURN never came (a draw threw and something caught it) noted another build's blocks: they
        // aren't drawing around this one. Start over, rather than keep that build's chunk cache, and its world
        if (!meshing.calls.isEmpty() && (meshing.blocks != null && meshing.blocks != blocks
                || meshing.calls.size() >= MOST_NESTED)) {
            meshing.calls.clear();
            meshing.clear();
        }
        meshing.calls.push(meshing.active && meshing.blocks == blocks ? new Outer(meshing) : NOTHING);
    }

    /**
     * From MixinBlockRendererDispatcher, once the block is drawn
     */
    public static void meshed() {
        var meshing = MESHING.get();
        var outer = meshing.calls.pollFirst();
        if (outer instanceof Outer)
            ((Outer) outer).restore(meshing);
        else
            meshing.clear();
    }

    /**
     * From MixinBlock: how much a leaf block shades the corners of the block being built beside it (the game's ambient
     * occlusion: 0.2 for a full block, 1 for none), lighter as it thins. The leaf block's own position isn't known
     * there, so its patch is taken as the block being built's, the one beside it (a patch is some five blocks across)
     */
    public static float shade(IBlockState state, float shade) {
        if (shade >= 1F || !SeasonalTints.look().thinning())
            return shade;
        var meshing = MESHING.get();
        if (!meshing.active || meshing.blocks == null)
            return shade;
        // The block being built is shaded by leaves that can thin, perhaps from the next section
        if (SeasonalTints.isTurningLeaves(state))
            SeasonalSections.touched(meshing.x, meshing.y, meshing.z);
        return SeasonalTints.shadeBrightness(state, meshing.blocks, meshing.scratch.setPos(meshing.x, meshing.y, meshing.z), shade);
    }

    private static List<BakedQuad> quads(List<BakedQuad> quads, int stage, Meshing meshing) {
        if (quads.isEmpty())
            return quads;
        var byStage = meshing.lists.get(quads, ThinnedLeaves::thinnedLists);
        return byStage[stage - 1];
    }

    @SuppressWarnings("unchecked")
    private static List<BakedQuad>[] thinnedLists(List<BakedQuad> quads) {
        var copies = sprites;
        var result = (List<BakedQuad>[]) new List[REMOVED];
        for (int stage = 1; stage <= REMOVED; stage++) {
            List<BakedQuad> list = new ArrayList<>(quads.size());
            boolean changed = false;
            for (var quad : quads) {
                var thinned = copies.get(quad.getSprite());
                if (thinned == null) {
                    list.add(quad);
                    continue;
                }
                changed = true;
                // A block left out loses its leaves, and keeps anything else its model has (a mod's fruit)
                if (stage < REMOVED)
                    list.add(withSprite(quad, thinned[stage - 1]));
            }
            result[stage - 1] = changed ? Collections.unmodifiableList(list) : quads;
        }
        return result;
    }

    /**
     * The quad drawn with another sprite of the same size, the same part of it
     */
    static BakedQuad withSprite(BakedQuad quad, TextureAtlasSprite to) {
        var from = quad.getSprite();
        VertexFormat format = quad.getFormat();
        int[] data = quad.getVertexData().clone();
        int stride = format.getIntegerSize();
        int uv = format.getUvOffsetById(0) / 4;
        float du = from.getMaxU() - from.getMinU();
        float dv = from.getMaxV() - from.getMinV();
        for (int v = 0; v < 4; v++) {
            int i = v * stride + uv;
            float u = (Float.intBitsToFloat(data[i]) - from.getMinU()) / du;
            float w = (Float.intBitsToFloat(data[i + 1]) - from.getMinV()) / dv;
            data[i] = Float.floatToRawIntBits(to.getMinU() + u * (to.getMaxU() - to.getMinU()));
            data[i + 1] = Float.floatToRawIntBits(to.getMinV() + w * (to.getMaxV() - to.getMinV()));
        }
        return new BakedQuad(data, quad.getTintIndex(), quad.getFace(), to, quad.shouldApplyDiffuseLighting(), format);
    }

    /**
     * A leaf block's model as its stage draws it: the model's own, with the leaf quads thinned or left out. One a
     * thread, set for each block drawn
     */
    private static final class Thinned implements IBakedModel {
        @Nullable
        private IBakedModel model;
        private int stage;
        @Nullable
        private Meshing meshing;

        void set(@Nullable IBakedModel model, int stage, @Nullable Meshing meshing) {
            this.model = model;
            this.stage = stage;
            this.meshing = meshing;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            var quads = this.model.getQuads(state, side, rand);
            return this.meshing == null ? quads : quads(quads, this.stage, this.meshing);
        }

        @Override
        public boolean isAmbientOcclusion() {
            return this.model.isAmbientOcclusion();
        }

        @Override
        public boolean isAmbientOcclusion(IBlockState state) {
            return this.model.isAmbientOcclusion(state);
        }

        @Override
        public boolean isGui3d() {
            return this.model.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return this.model.isBuiltInRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return this.model.getParticleTexture();
        }

        @Override
        @SuppressWarnings("deprecation")
        public ItemCameraTransforms getItemCameraTransforms() {
            return this.model.getItemCameraTransforms();
        }

        @Override
        public ItemOverrideList getOverrides() {
            return this.model.getOverrides();
        }

        @Override
        public Pair<? extends IBakedModel, Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
            return this.model.handlePerspective(type);
        }
    }
}
