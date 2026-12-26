// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/PrecipitationRenderer.java @ fca3d872e7

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Draws a {@link PrecipitationField}: rain as thin streaks along the way each drop falls, turned toward the camera,
 * and snow as flakes facing it, turning slowly as they fall. The streaks are a plain color that fades out toward their
 * tail; the flakes are cut from the game's own snow texture ({@link Snowflakes}). Both are lit by the lightmap and
 * fogged, like vanilla's weather. Ported from the 26.x line's PrecipitationRenderer, whose math this keeps: the rain
 * and snow are written in one pass over the drops into two buffers of their own, rain drawn untextured, then snow with
 * the snow texture. Written straight into memory in the particle vertex format rather than through BufferBuilder's
 * calls, which cost more than the math for thousands of quads, and handed to the tessellator in one copy. Render
 * thread only.
 */
@SideOnly(Side.CLIENT)
public final class DropRenderer {

    // A rain streak's length, half width and alpha: for the smallest drop, and how much more for the largest
    static final float RAIN_MIN_LENGTH = 0.35F;
    static final float RAIN_LENGTH_RANGE = 0.65F;
    static final float RAIN_MIN_HALF_WIDTH = 0.015F;
    static final float RAIN_HALF_WIDTH_RANGE = 0.015F;
    static final float RAIN_MIN_ALPHA = 0.25F;
    static final float RAIN_ALPHA_RANGE = 0.25F;
    // A flake's half size: the smallest, and how much more the largest is. Most are small (see snowSize).
    static final float SNOW_MIN_HALF_SIZE = 0.05F;
    static final float SNOW_HALF_SIZE_RANGE = 0.07F;
    static final float SNOW_ALPHA = 0.9F;
    // How fast a flake turns, as a fraction of how fast it sways: about half a turn a second
    static final float SNOW_SPIN = 0.25F;
    // A puff of dust's half size: the smallest, and how much more the largest is
    static final float DUST_MIN_HALF_SIZE = 0.5F;
    static final float DUST_HALF_SIZE_RANGE = 0.6F;
    // Faint: the air fills with many overlapping puffs
    static final float DUST_ALPHA = 0.22F;
    // Dust is paler than the ground it is blown from: this fraction of the way to white
    static final float DUST_PALENESS = 0.25F;
    // How fast a puff turns, as a fraction of how fast it rises and falls
    static final float DUST_SPIN = 0.1F;
    /**
     * Puffs nearer the camera's eye than this, in blocks, are not drawn, and fade in over {@link #DUST_NEAR_FADE}
     * beyond it. A puff close by covers much of the screen: in a storm the 26.x line found those within 2 blocks about a
     * quarter of the dust's drawing, for a haze the desert fog already gives. Fading them also keeps big blobs from
     * sliding across the view.
     */
    static final float DUST_NEAR_HIDDEN = 2F;
    static final float DUST_NEAR_FADE = 1.5F;
    /**
     * How far in front of what is behind it, in blocks, a puff is at full strength, drawn soft: puffs low over the
     * ground, partly in it as they rise over a rise, blend in rather than cutting into it
     */
    public static final float DUST_SOFT_DISTANCE = 1.5F;
    // The dust sprites, side by side in their texture (the world actors' puffs use them too)
    private static final int DUST_SPRITES = 3;
    // A mote's half size: the smallest, and how much more the largest is. The sheets' grains were a pixel of a 64-pixel
    // wide sheet a block across: about 0.016 blocks.
    static final float MOTE_MIN_HALF_SIZE = 0.006F;
    static final float MOTE_HALF_SIZE_RANGE = 0.006F;
    static final float MOTE_ALPHA = 0.9F;
    // Motes nearer the camera's eye than this are not drawn, and fade in over the next
    static final float MOTE_NEAR_HIDDEN = 0.2F;
    static final float MOTE_NEAR_FADE = 0.3F;
    /**
     * How far behind the camera a drop can be and still reach into view, beyond the length of the longest streak or
     * the largest flake's half size: room to spare
     */
    static final float BEHIND_SPARE = 0.9F;
    /**
     * Rain and snow far off are thinned out: all are drawn out to this share of the way to the edge of the cylinder,
     * then a share falling off steadily to {@link #THIN_KEEP_AT_EDGE} at the edge
     */
    static final float THIN_FROM_SHARE = 1F / 3F;
    static final float THIN_KEEP_AT_EDGE = 0.2F;
    // A drop being left out, or let back in, as the camera moves fades over this much of the share, rather than popping
    static final float THIN_FADE = 0.1F;
    // Drops this close to the cylinder's edge fade out, so they don't vanish all at once as the camera moves
    static final float EDGE_FADE = 2F;

    // The particle format: position (3 floats), texture (2 floats), color (4 bytes), lightmap (2 shorts), in ints
    private static final int VERTEX_INTS = 7;
    private static final int QUAD_INTS = VERTEX_INTS * 4;
    private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

    /**
     * Quads written into memory, to be handed to the tessellator. The drops' own rather than a QuadWriter: thousands
     * of them a frame, and through a QuadWriter (either way it was tried, into a direct buffer or an array copied over)
     * building them took 13-38% more CPU in game, back to back with this (2026-12-03, particle weather's plains and
     * tundra with the drops built on the CPU), though the QuadWriter's writing alone measured as fast or faster
     */
    public static final class Quads {
        private static final int FIRST_BYTES = QUAD_INTS * 4 * 1024;

        private ByteBuffer bytes = GLAllocation.createDirectByteBuffer(FIRST_BYTES);
        private IntBuffer ints = this.bytes.asIntBuffer();
        private int at;
        // Grains left out of the last build of motes (diagnostics)
        private int skipped;

        /**
         * Lets go of the room grown for the heaviest storm seen, and of what was written: grown again by the next
         * build that needs it
         */
        public void release() {
            if (this.bytes.capacity() > FIRST_BYTES) {
                this.bytes = GLAllocation.createDirectByteBuffer(FIRST_BYTES);
                this.ints = this.bytes.asIntBuffer();
            }
            this.at = 0;
            this.skipped = 0;
        }

        void begin(final int most) {
            final int needed = most * QUAD_INTS * 4;
            if (this.bytes.capacity() < needed) {
                this.bytes = GLAllocation.createDirectByteBuffer(Math.max(needed, this.bytes.capacity() * 3 / 2));
                this.ints = this.bytes.asIntBuffer();
            }
            this.at = 0;
            this.skipped = 0;
        }

        public int count() {
            return this.at / QUAD_INTS;
        }

        /**
         * What has been written, as ints (for tests)
         */
        int[] written() {
            final int[] copy = new int[this.at];
            for (int i = 0; i < copy.length; i++)
                copy[i] = this.ints.get(i);
            return copy;
        }

        void vertex(final float x, final float y, final float z, final float u, final float v, final int color,
                final int light) {
            final IntBuffer b = this.ints;
            final int i = this.at;
            b.put(i, Float.floatToRawIntBits(x));
            b.put(i + 1, Float.floatToRawIntBits(y));
            b.put(i + 2, Float.floatToRawIntBits(z));
            b.put(i + 3, Float.floatToRawIntBits(u));
            b.put(i + 4, Float.floatToRawIntBits(v));
            b.put(i + 5, color);
            b.put(i + 6, light);
            this.at = i + VERTEX_INTS;
        }

        /**
         * Draws the quads with what is bound and set, straight from their buffer: its vertex arrays set up as the
         * tessellator sets up its own (Forge's preDraw and postDraw), without copying them into the tessellator's first
         * (a mote storm's 28,000 grains are 3 MB a frame)
         */
        public void draw() {
            if (this.at == 0)
                return;
            final VertexFormat format = DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP;
            final int stride = format.getNextOffset();
            final List<VertexFormatElement> elements = format.getElements();
            this.bytes.limit(this.at * 4);
            for (int i = 0; i < elements.size(); i++)
                ForgeHooksClient.preDraw(elements.get(i).getUsage(), format, i, stride, this.bytes);
            GlStateManager.glDrawArrays(GL11.GL_QUADS, 0, this.count() * 4);
            for (int i = 0; i < elements.size(); i++)
                ForgeHooksClient.postDraw(elements.get(i).getUsage(), format, i, stride, this.bytes);
            this.bytes.clear();
        }
    }

    /**
     * A color as the vertex format holds it: red, green, blue and alpha bytes, in that order in memory
     */
    static int color(final float red, final float green, final float blue, final float alpha) {
        final int r = (int) (red * 255F) & 0xFF;
        final int g = (int) (green * 255F) & 0xFF;
        final int b = (int) (blue * 255F) & 0xFF;
        final int a = (int) (Mth.clamp(alpha, 0F, 1F) * 255F) & 0xFF;
        return LITTLE_ENDIAN ? a << 24 | b << 16 | g << 8 | r : r << 24 | g << 16 | b << 8 | a;
    }

    /**
     * Packed light as the vertex format holds it: block light's short, then sky light's (as BufferBuilder.lightmap
     * writes them), which on a little-endian machine is the packed light as it is
     */
    static int light(final int packed) {
        return LITTLE_ENDIAN ? packed : (packed & 0xFFFF) << 16 | packed >>> 16;
    }

    /**
     * Where the camera is and which way it faces, for building the drops
     */
    public static final class View {
        public final double x, y, z;
        // The camera's left and up, as particles are turned, and the way it looks
        final float leftX, leftY, leftZ, upX, upY, upZ, lookX, lookY, lookZ;
        // How far behind the position the camera can be (third person), so drops between are kept
        final float behind;
        // How wide a pixel is, in blocks, a block from the camera; 0 if not known
        final float pixel;
        // Where the camera's eye is, relative to the position: 1.12.2 draws relative to the viewer's feet, where the
        // 26.x line draws relative to the camera, so what faces the camera or fades with distance measures from here
        final float eyeX, eyeY, eyeZ;
        // The edges of the view, to leave out what is past them; null to leave out only what is behind
        @Nullable
        final ViewSides sides;

        public View(final double x, final double y, final double z, final float leftX, final float leftY, final float leftZ,
                final float upX, final float upY, final float upZ, final float behind) {
            this(x, y, z, leftX, leftY, leftZ, upX, upY, upZ, behind, null);
        }

        /**
         * @param sides the edges of the view the world is drawn with ({@link ViewSides#ofDrawing}); null to leave out only
         *              what is behind
         */
        public View(final double x, final double y, final double z, final float leftX, final float leftY, final float leftZ,
                final float upX, final float upY, final float upZ, final float behind, @Nullable final ViewSides sides) {
            this(x, y, z, leftX, leftY, leftZ, upX, upY, upZ, behind, sides, 0F, 0F, 0F);
        }

        /**
         * @param eyeX where the camera's eye is, relative to the position (the viewer's feet in 1.12.2)
         */
        public View(final double x, final double y, final double z, final float leftX, final float leftY, final float leftZ,
                final float upX, final float upY, final float upZ, final float behind, @Nullable final ViewSides sides,
                final float eyeX, final float eyeY, final float eyeZ) {
            this(x, y, z, leftX, leftY, leftZ, upX, upY, upZ, behind, sides, eyeX, eyeY, eyeZ, 0F);
        }

        /**
         * @param pixel how wide a pixel is, in blocks, a block from the camera: grains of dust smaller than half of one
         *              where they are are left out; 0 to leave none out
         */
        public View(final double x, final double y, final double z, final float leftX, final float leftY, final float leftZ,
                final float upX, final float upY, final float upZ, final float behind, @Nullable final ViewSides sides,
                final float eyeX, final float eyeY, final float eyeZ, final float pixel) {
            this.pixel = pixel;
            this.eyeX = eyeX;
            this.eyeY = eyeY;
            this.eyeZ = eyeZ;
            this.x = x;
            this.y = y;
            this.z = z;
            this.leftX = leftX;
            this.leftY = leftY;
            this.leftZ = leftZ;
            this.upX = upX;
            this.upY = upY;
            this.upZ = upZ;
            // Left across up is forward
            this.lookX = leftY * upZ - leftZ * upY;
            this.lookY = leftZ * upX - leftX * upZ;
            this.lookZ = leftX * upY - leftY * upX;
            this.behind = behind;
            this.sides = sides;
        }

        /**
         * Whether another view is from the same camera, placed and turned alike (the edges of the view follow from
         * them)
         */
        boolean sameCamera(@Nonnull final View other) {
            return this.x == other.x && this.y == other.y && this.z == other.z && this.leftX == other.leftX
                    && this.leftY == other.leftY && this.leftZ == other.leftZ && this.upX == other.upX
                    && this.upY == other.upY && this.upZ == other.upZ && this.eyeX == other.eyeX
                    && this.eyeY == other.eyeY && this.eyeZ == other.eyeZ && this.behind == other.behind
                    && this.pixel == other.pixel;
        }

        /**
         * Whether anything of a drop, relative to the position, can be in view: it reaches no further than
         * {@code margin} from where it is
         */
        boolean sees(final float px, final float py, final float pz, final float margin) {
            return px * this.lookX + py * this.lookY + pz * this.lookZ >= -(margin + this.behind)
                    && (this.sides == null || this.sides.contain(px, py, pz, margin));
        }
    }

    private DropRenderer() {
    }

    /**
     * Writes the falling rain into {@code rain} and the snow into {@code snow}, around the camera. Positions are
     * relative to it, as vanilla's weather draws.
     *
     * @param snowflakes the flakes of the snow texture; empty to draw plain flakes (untextured, with the rain)
     * @param largest    the largest of them, in pixels: the others are drawn in proportion
     * @param scales     how big rain and snow are drawn
     * @param rainColor  the rain's color
     */
    public static void build(@Nonnull final PrecipitationField field, @Nonnull final Quads rain, @Nonnull final Quads snow,
            @Nonnull final View view, final float partialTick, @Nonnull final List<Snowflakes.Flake> snowflakes,
            final int largest, @Nonnull final DropScales scales, @Nonnull final RainColor rainColor) {
        final PrecipitationField.Drops d = field.drops();
        final int falling = d.count - d.dustCount;
        rain.begin(falling);
        snow.begin(falling);
        if (falling <= 0)
            return;

        float radius = field.radius();
        final float margin = behindMargin(scales);
        // How much further each snowflake has turned since its last tick: the same for all, so worked out once
        float snowTurn = partialTick * PrecipitationField.SNOW_SWAY_RATE * SNOW_SPIN;
        float snowCos = Mth.cos(snowTurn), snowSin = Mth.sin(snowTurn);
        final float rainRed = rainColor.red, rainGreen = rainColor.green, rainBlue = rainColor.blue;
        // A streak's tail is clear
        final int rainTail = color(rainRed, rainGreen, rainBlue, 0F);
        final int white = color(1F, 1F, 1F, 1F) & (LITTLE_ENDIAN ? 0x00FFFFFF : 0xFFFFFF00);

        final PackedDrops packed = field.packed(view.x, view.y, view.z);
        float[] r = packed.data;
        final float offsetX = (float) (packed.anchorX - view.x);
        final float offsetY = (float) (packed.anchorY - view.y);
        final float offsetZ = (float) (packed.anchorZ - view.z);
        final int end = packed.solid * PackedDrops.STRIDE;

        for (int at = 0; at < end; at += PackedDrops.STRIDE) {
            float x = r[at + PackedDrops.PREV_X] + partialTick * r[at + PackedDrops.MOVE_X] + offsetX;
            float y = r[at + PackedDrops.PREV_Y] + partialTick * r[at + PackedDrops.MOVE_Y] + offsetY;
            float z = r[at + PackedDrops.PREV_Z] + partialTick * r[at + PackedDrops.MOVE_Z] + offsetZ;
            if (!view.sees(x, y, z, margin))
                continue;
            byte kind = (byte) r[at + PackedDrops.KIND];
            float distance = Mth.sqrt(x * x + z * z);
            float fade = PrecipitationField.fade(kind, r[at + PackedDrops.AGE], r[at + PackedDrops.LIFETIME],
                    r[at + PackedDrops.COVERED], partialTick) * Mth.clamp((radius - distance) / EDGE_FADE, 0F, 1F)
                    * thinned(r[at + PackedDrops.THINNING], distance, radius);
            if (fade <= 0F)
                continue;
            final int light = light((int) r[at + PackedDrops.LIGHT]);
            float size = r[at + PackedDrops.SIZE];

            if (kind == PrecipitationField.SNOW) {
                final int alpha = (int) (SNOW_ALPHA * fade * 255F) & 0xFF;
                final int c = LITTLE_ENDIAN ? white | alpha << 24 : white | alpha;
                float spinCos = r[at + PackedDrops.A], spinSin = r[at + PackedDrops.B];
                float cos = spinCos * snowCos - spinSin * snowSin;
                float sin = spinSin * snowCos + spinCos * snowSin;
                float half = (SNOW_MIN_HALF_SIZE + SNOW_HALF_SIZE_RANGE * size) * scales.snow;
                if (snowflakes.isEmpty()) {
                    // Plain flakes, drawn untextured with the rain
                    billboard(rain, view, x, y, z, cos, sin, half, 0F, 0F, 0F, 0F, c, light);
                } else {
                    // A flake of a pixel is drawn smaller than one of three, in proportion
                    final Snowflakes.Flake flake = snowflakes
                            .get(PackedDrops.variant(r[at + PackedDrops.PICK], snowflakes.size()));
                    half *= flake.size / (float) largest;
                    billboard(snow, view, x, y, z, cos, sin, half, flake.u0, flake.v0, flake.u1, flake.v1, c, light);
                }
            } else {
                final float length = rainLength(size, scales.rain);
                final float halfWidth = rainHalfWidth(size, scales.rain);
                // Along the way the drop is moving, its tail trailing up and upwind, turned about its own length to
                // face the camera
                float vx = r[at + PackedDrops.A], vy = r[at + PackedDrops.B], vz = r[at + PackedDrops.C];
                // Across the streak: square to both its length and the line to the camera's eye
                final float ex = x - view.eyeX, ey = y - view.eyeY, ez = z - view.eyeZ;
                float sx = vy * ez - vz * ey, sy = vz * ex - vx * ez, sz = vx * ey - vy * ex;
                float across = sx * sx + sy * sy + sz * sz;
                if (across > 1.0E-6F) {
                    final float scale = halfWidth / Mth.sqrt(across);
                    sx *= scale;
                    sy *= scale;
                    sz *= scale;
                } else {
                    // Looking straight along the streak, where any turn will do
                    sx = view.leftX * halfWidth;
                    sy = view.leftY * halfWidth;
                    sz = view.leftZ * halfWidth;
                }
                float tx = x - vx * length, ty = y - vy * length, tz = z - vz * length;
                float a = (RAIN_MIN_ALPHA + RAIN_ALPHA_RANGE * size) * fade;
                final int head = color(rainRed, rainGreen, rainBlue, a);
                rain.vertex(x - sx, y - sy, z - sz, 0F, 0F, head, light);
                rain.vertex(tx - sx, ty - sy, tz - sz, 0F, 0F, rainTail, light);
                rain.vertex(tx + sx, ty + sy, tz + sz, 0F, 0F, rainTail, light);
                rain.vertex(x + sx, y + sy, z + sz, 0F, 0F, head, light);
            }
        }
    }

    /**
     * Writes the snow flecks into {@code quads}, around the camera, to be drawn as the falling snow is (the snow texture
     * bound, or untextured if {@code snowflakes} is empty). Each lies flat on the face it landed on, the top of a block
     * or a side it was blown into, as the flake it fell as, at the flake's size, fading and shrinking as it melts.
     *
     * @param snowflakes the flakes of the snow texture; empty to draw plain flecks
     * @param largest    the largest of them, in pixels: the others are drawn in proportion
     * @param scale      how big snow is drawn: the flecks are the flakes they fell as
     */
    public static void build(@Nonnull final SnowFlecks flecks, @Nonnull final Quads quads, @Nonnull final View view,
            final float partialTick, @Nonnull final List<Snowflakes.Flake> snowflakes, final int largest,
            final float scale) {
        quads.begin(flecks.count);
        // As far as the largest fleck's corners reach
        final float reach = (SNOW_MIN_HALF_SIZE + SNOW_HALF_SIZE_RANGE) * scale * SQRT_OF_TWO;
        for (int i = 0; i < flecks.count; i++) {
            float remaining = flecks.remaining(i, partialTick);
            if (remaining <= 0F)
                continue;
            final float x = (float) (flecks.x[i] - view.x);
            final float y = (float) (flecks.y[i] - view.y);
            final float z = (float) (flecks.z[i] - view.z);
            if (!view.sees(x, y, z, reach))
                continue;
            float half = (SNOW_MIN_HALF_SIZE + SNOW_HALF_SIZE_RANGE * flecks.size[i]) * scale
                    * SnowFlecks.sizeFor(remaining);
            float u0 = 0F, v0 = 0F, u1 = 0F, v1 = 0F;
            if (!snowflakes.isEmpty()) {
                final Snowflakes.Flake flake = snowflakes.get(PackedDrops.variant(flecks.variant[i], snowflakes.size()));
                half *= flake.size / (float) largest;
                u0 = flake.u0;
                v0 = flake.v0;
                u1 = flake.u1;
                v1 = flake.v1;
            }
            final int color = color(1F, 1F, 1F, SNOW_ALPHA * remaining);
            final int light = light(flecks.light[i]);
            // The corners, each a quarter turn from the last, as far out as a falling flake's (see billboard), in the
            // plane of the face it lies on
            final float corner = half * SQRT_OF_TWO;
            float cu = flecks.turnCos[i] * corner, cv = flecks.turnSin[i] * corner;
            byte face = flecks.face[i];
            fleckCorner(quads, face, x, y, z, cu, cv, u0, v0, color, light);
            fleckCorner(quads, face, x, y, z, -cv, cu, u0, v1, color, light);
            fleckCorner(quads, face, x, y, z, -cu, -cv, u1, v1, color, light);
            fleckCorner(quads, face, x, y, z, cv, -cu, u1, v0, color, light);
        }
    }

    private static final float SQRT_OF_TWO = (float) Math.sqrt(2D);

    /**
     * Writes the damp spots into {@code quads}, around the camera, to be drawn with the damp spot texture bound and a
     * blend that darkens the ground by the spot's alpha, so its color plays no part. The fog then can't fade them as it
     * fades a color, so the alpha is faded here, as the 26.x line's shader does: a spot deep in the fog darkens the
     * fogged ground less, until it is lost in it.
     *
     * @param fogStart where the fog starts, in blocks from the camera
     * @param fogEnd   where it is full; no further than {@code fogStart} for no fog
     */
    public static void build(@Nonnull final DampSpots spots, @Nonnull final Quads quads, @Nonnull final View view,
            final float partialTick, final float fogStart, final float fogEnd) {
        quads.begin(spots.count);
        final boolean fogged = fogEnd > fogStart;
        final int light = light(0xF000F0);
        for (int i = 0; i < spots.count; i++) {
            float a = spots.darkness(i, partialTick);
            if (a <= 0F)
                continue;
            final float x = (float) (spots.x[i] - view.x);
            final float y = (float) (spots.y[i] - view.y);
            final float z = (float) (spots.z[i] - view.z);
            // The corners, each a quarter turn from the last
            final float cx = spots.cornerX[i], cz = spots.cornerZ[i];
            if (!view.sees(x, y, z, Mth.sqrt(cx * cx + cz * cz)))
                continue;
            if (fogged) {
                // As GL's fog, from the eye
                final float ex = x - view.eyeX, ey = y - view.eyeY, ez = z - view.eyeZ;
                a *= 1F - smoothstep((Mth.sqrt(ex * ex + ey * ey + ez * ez) - fogStart) / (fogEnd - fogStart));
                if (a <= 0F)
                    continue;
            }
            final int color = color(1F, 1F, 1F, a);
            quads.vertex(x + cx, y, z + cz, 0F, 0F, color, light);
            quads.vertex(x - cz, y, z + cx, 0F, 1F, color, light);
            quads.vertex(x - cx, y, z - cz, 1F, 1F, color, light);
            quads.vertex(x + cz, y, z - cx, 1F, 0F, color, light);
        }
    }

    /**
     * GLSL's smoothstep from 0 to 1
     */
    static float smoothstep(final float t) {
        final float c = Mth.clamp(t, 0F, 1F);
        return c * c * (3F - 2F * c);
    }

    /**
     * Adds a corner of a fleck lying on a face, offset from its center by (u, v) in the plane of the face: x and z on
     * the top of a block, z and y on a west or east side, x and y on a north or south side
     */
    private static void fleckCorner(final Quads quads, final byte face, final float x, final float y, final float z,
            final float u, final float v, final float texU, final float texV, final int color, final int light) {
        switch (face) {
        case SnowFlecks.FACE_WEST:
        case SnowFlecks.FACE_EAST:
            quads.vertex(x, y + v, z + u, texU, texV, color, light);
            break;
        case SnowFlecks.FACE_NORTH:
        case SnowFlecks.FACE_SOUTH:
            quads.vertex(x + u, y + v, z, texU, texV, color, light);
            break;
        default:
            quads.vertex(x + u, y, z + v, texU, texV, color, light);
        }
    }

    /**
     * The share of the rain and snow drawn at a distance from the camera, horizontally: all of it near, falling off
     * steadily to {@link #THIN_KEEP_AT_EDGE} at the edge of the cylinder
     */
    static float shareDrawn(final float distance, final float radius) {
        final float from = radius * THIN_FROM_SHARE;
        final float across = Mth.clamp((distance - from) / (radius - from), 0F, 1F);
        return 1F + (THIN_KEEP_AT_EDGE - 1F) * across;
    }

    /**
     * How much of a drop is drawn at a distance, 0 to 1: drops whose fixed random number is under the share drawn
     * there are drawn whole, those over it not at all, and those near it fade
     */
    static float thinned(final float thinning, final float distance, final float radius) {
        return Mth.clamp((shareDrawn(distance, radius) - thinning) / THIN_FADE + 1F, 0F, 1F);
    }

    /**
     * A rain streak's length, for a drop of the given size, 0 to 1, drawn at the given scale
     */
    static float rainLength(final float dropSize, final float scale) {
        return (RAIN_MIN_LENGTH + RAIN_LENGTH_RANGE * dropSize) * scale;
    }

    /**
     * A rain streak's half width, for a drop of the given size, 0 to 1, drawn at the given scale. Smaller than usual
     * is shown by the streak being shorter only: thinner, a streak a few blocks off is under a pixel wide and
     * flickers. Larger widens it less than it lengthens it, so a big streak doesn't look like a rod.
     */
    static float rainHalfWidth(final float dropSize, final float scale) {
        return (RAIN_MIN_HALF_WIDTH + RAIN_HALF_WIDTH_RANGE * dropSize) * Mth.sqrt(Math.max(scale, 1F));
    }

    /**
     * How far behind the camera a drop can be and still reach into view, at the given scales: the larger of a
     * streak's length and a flake's half size, with room to spare. Drops further behind are not drawn.
     */
    static float behindMargin(@Nonnull final DropScales scales) {
        final float rain = rainLength(1F, scales.rain);
        final float snow = (SNOW_MIN_HALF_SIZE + SNOW_HALF_SIZE_RANGE) * scales.snow;
        return Math.max(rain, snow) + BEHIND_SPARE;
    }

    /**
     * How far behind the camera dust can be and still reach into view: a puff's largest half size, or a mote's
     * cluster, with room to spare
     */
    static float dustBehindMargin() {
        return Math.max(DUST_MIN_HALF_SIZE + DUST_HALF_SIZE_RANGE, DustMotes.CLUSTER_RADIUS) + BEHIND_SPARE;
    }

    /**
     * A mote's half size, for a mote of the given size, 0 to 1
     */
    /**
     * How far a mote's grain can be from it: the corner of its cluster's cube
     */
    static final float CLUSTER_REACH = DustMotes.CLUSTER_RADIUS * 1.7321F;

    /**
     * Never stops a build part way (see {@link #buildMotes(PrecipitationField, Quads, View, float, int, int, BooleanSupplier)})
     */
    static final BooleanSupplier NEVER = () -> false;

    // How many motes are written between asking whether to stop
    private static final int STOP_EVERY = 64;

    /**
     * Grains of dust motes left out of the last build for being under half a pixel (diagnostics)
     */
    public static int skippedGrains(@Nonnull final Quads quads) {
        return quads.skipped;
    }

    static float moteHalfSize(final float size) {
        return MOTE_MIN_HALF_SIZE + MOTE_HALF_SIZE_RANGE * size;
    }

    /**
     * How much of a mote is drawn for being near the camera's eye, relative to which it is: none inside
     * {@link #MOTE_NEAR_HIDDEN}, all of it {@link #MOTE_NEAR_FADE} further out
     */
    static float moteNearFade(final float x, final float y, final float z) {
        return Mth.clamp((Mth.sqrt(x * x + y * y + z * z) - MOTE_NEAR_HIDDEN) / MOTE_NEAR_FADE, 0F, 1F);
    }

    /**
     * How much of a puff of dust is drawn for being near the camera's eye, relative to which it is: none inside
     * {@link #DUST_NEAR_HIDDEN}, all of it {@link #DUST_NEAR_FADE} further out
     */
    static float dustNearFade(final float x, final float y, final float z) {
        return Mth.clamp((Mth.sqrt(x * x + y * y + z * z) - DUST_NEAR_HIDDEN) / DUST_NEAR_FADE, 0F, 1F);
    }

    /**
     * Writes the motes of dust blowing into {@code quads}, around the camera, each a cluster of
     * {@link DustMotes#GRAINS} square grains facing it, in shades of its dust's color: drawn untextured, as the rain
     * is. Where the graphics card can, the GPU makes them instead, from a record a mote uploaded once a tick
     * ({@link GpuMotes}, shaders/motes.vert, which follows this step for step); here they are built off the render
     * thread as a rule ({@link DustQuads}). Uploading 64 vertices a mote each tick, OpenGL 2.1's way, would cost more
     * than writing them. Thread safe: it writes only {@code quads}.
     */
    public static void buildMotes(@Nonnull final PrecipitationField field, @Nonnull final Quads quads,
            @Nonnull final View view, final float partialTick) {
        buildMotes(field, quads, view, partialTick, 0, 1);
    }

    /**
     * Writes one share of the motes, the {@code share}th of {@code shares} as they are packed, as
     * {@link #buildMotes(PrecipitationField, Quads, View, float)} writes them all: for building them on several threads
     */
    public static void buildMotes(@Nonnull final PrecipitationField field, @Nonnull final Quads quads,
            @Nonnull final View view, final float partialTick, final int share, final int shares) {
        buildMotes(field, quads, view, partialTick, share, shares, NEVER);
    }

    /**
     * The same, stopped part way once {@code stop} says so
     *
     * @param stop asked every few dozen motes: once true, the build stops where it is, its quads unfinished and not to be
     *             drawn (a share the render thread has written itself, or a frame given up)
     */
    public static void buildMotes(@Nonnull final PrecipitationField field, @Nonnull final Quads quads,
            @Nonnull final View view, final float partialTick, final int share, final int shares,
            @Nonnull final BooleanSupplier stop) {
        final PrecipitationField.Drops d = field.drops();
        if (d.moteCount <= 0) {
            quads.begin(0);
            return;
        }
        final float radius = field.radius();
        final float margin = dustBehindMargin();
        final PackedDrops packed = field.packed(view.x, view.y, view.z);
        final float[] r = packed.data;
        final float offsetX = (float) (packed.anchorX - view.x);
        final float offsetY = (float) (packed.anchorY - view.y);
        final float offsetZ = (float) (packed.anchorZ - view.z);
        final int first = packed.solid + (int) ((long) packed.motes * share / shares);
        final int last = packed.solid + (int) ((long) packed.motes * (share + 1) / shares);
        quads.begin((last - first) * DustMotes.GRAINS);
        final int end = last * PackedDrops.STRIDE;
        final int[] shades = new int[DustMotes.SHADES.length];
        int skipped = 0;
        int untilAsked = 0;
        for (int at = first * PackedDrops.STRIDE; at < end; at += PackedDrops.STRIDE) {
            if (--untilAsked <= 0) {
                if (stop.getAsBoolean())
                    return;
                untilAsked = STOP_EVERY;
            }
            final float x = r[at + PackedDrops.PREV_X] + partialTick * r[at + PackedDrops.MOVE_X] + offsetX;
            final float y = r[at + PackedDrops.PREV_Y] + partialTick * r[at + PackedDrops.MOVE_Y] + offsetY;
            final float z = r[at + PackedDrops.PREV_Z] + partialTick * r[at + PackedDrops.MOVE_Z] + offsetZ;
            if (!view.sees(x, y, z, margin))
                continue;
            // Far motes are not thinned out, as rain and snow are: their numbers are the storm's density (those close
            // by are left out grain by grain, below)
            final float fade = PrecipitationField.fade(PrecipitationField.MOTE, r[at + PackedDrops.AGE],
                    r[at + PackedDrops.LIFETIME], r[at + PackedDrops.COVERED], partialTick)
                    * Mth.clamp((radius - Mth.sqrt(x * x + z * z)) / EDGE_FADE, 0F, 1F);
            if (fade <= 0F)
                continue;
            final int light = light((int) r[at + PackedDrops.LIGHT]);
            final int ground = (int) r[at + PackedDrops.D];
            final float red = ((ground >> 16) & 0xFF) / 255F, green = ((ground >> 8) & 0xFF) / 255F,
                    blue = (ground & 0xFF) / 255F;
            final int seed = DustMotes.seed(r[at + PackedDrops.THINNING]);
            final float a = MOTE_ALPHA * fade;
            // Its shades' colors, once for the mote rather than for each grain
            for (int shade = 0; shade < shades.length; shade++) {
                final float[] m = DustMotes.SHADES[shade];
                shades[shade] = color(red * m[0], green * m[1], blue * m[2], a);
            }
            // Only a mote whose cluster reaches near the eye fades grain by grain
            final float ex = x - view.eyeX, ey = y - view.eyeY, ez = z - view.eyeZ;
            final float distance = Mth.sqrt(ex * ex + ey * ey + ez * ez);
            final boolean nearEye = distance < MOTE_NEAR_HIDDEN + MOTE_NEAR_FADE + CLUSTER_REACH;
            // Grains under half a pixel across where the mote is are left out: they would rarely cover a pixel's
            // center, so hardly show
            final float smallest = view.pixel * Math.max(0F, distance - CLUSTER_REACH) * 0.25F;
            // Its grains: square, facing the camera, upright, each where its hash puts it, in its own shade
            for (int grain = 0; grain < DustMotes.GRAINS; grain++) {
                final float half = moteHalfSize(DustMotes.unit(DustMotes.hash(seed, grain, 4)));
                if (half < smallest) {
                    skipped++;
                    continue;
                }
                final float gx = x + DustMotes.offset(DustMotes.hash(seed, grain, 0));
                final float gy = y + DustMotes.offset(DustMotes.hash(seed, grain, 1));
                final float gz = z + DustMotes.offset(DustMotes.hash(seed, grain, 2));
                final int shade = DustMotes.shadeFor(DustMotes.hash(seed, grain, 3));
                int color = shades[shade];
                if (nearEye) {
                    final float near = moteNearFade(gx - view.eyeX, gy - view.eyeY, gz - view.eyeZ);
                    if (near <= 0F)
                        continue;
                    if (near < 1F) {
                        final float[] m = DustMotes.SHADES[shade];
                        color = color(red * m[0], green * m[1], blue * m[2], a * near);
                    }
                }
                billboard(quads, view, gx, gy, gz, 1F, 0F, half, 0F, 0F, 0F, 0F, color, light);
            }
        }
        quads.skipped = skipped;
    }

    /**
     * Writes the puffs of dust blowing into {@code quads}, around the camera: large faint puffs, paler than the ground
     * they were blown from, turning slowly as they rise and fall, from the dust sprites (textures/particles/dust.png,
     * side by side), to be drawn soft
     */
    public static void buildDust(@Nonnull final PrecipitationField field, @Nonnull final Quads quads,
            @Nonnull final View view, final float partialTick) {
        final PrecipitationField.Drops d = field.drops();
        quads.begin(d.dustCount);
        if (d.dustCount <= 0)
            return;
        final float radius = field.radius();
        final float margin = dustBehindMargin();
        // How much further each puff has turned since its last tick: the same for all, so worked out once
        final float turn = partialTick * PrecipitationField.DUST_TURBULENCE_RATE * DUST_SPIN;
        final float turnCos = Mth.cos(turn), turnSin = Mth.sin(turn);
        final PackedDrops packed = field.packed(view.x, view.y, view.z);
        final float[] r = packed.data;
        final float offsetX = (float) (packed.anchorX - view.x);
        final float offsetY = (float) (packed.anchorY - view.y);
        final float offsetZ = (float) (packed.anchorZ - view.z);
        final int first = packed.solid + packed.motes;
        final int end = (first + packed.dust) * PackedDrops.STRIDE;
        for (int at = first * PackedDrops.STRIDE; at < end; at += PackedDrops.STRIDE) {
            final float x = r[at + PackedDrops.PREV_X] + partialTick * r[at + PackedDrops.MOVE_X] + offsetX;
            final float y = r[at + PackedDrops.PREV_Y] + partialTick * r[at + PackedDrops.MOVE_Y] + offsetY;
            final float z = r[at + PackedDrops.PREV_Z] + partialTick * r[at + PackedDrops.MOVE_Z] + offsetZ;
            if (!view.sees(x, y, z, margin))
                continue;
            final float fade = PrecipitationField.fade(PrecipitationField.DUST, r[at + PackedDrops.AGE],
                    r[at + PackedDrops.LIFETIME], r[at + PackedDrops.COVERED], partialTick)
                    * Mth.clamp((radius - Mth.sqrt(x * x + z * z)) / EDGE_FADE, 0F, 1F)
                    * dustNearFade(x - view.eyeX, y - view.eyeY, z - view.eyeZ);
            if (fade <= 0F)
                continue;
            final int sprite = PackedDrops.variant(r[at + PackedDrops.PICK], DUST_SPRITES);
            final float u0 = sprite / (float) DUST_SPRITES, u1 = (sprite + 1) / (float) DUST_SPRITES;
            final float half = DUST_MIN_HALF_SIZE + DUST_HALF_SIZE_RANGE * r[at + PackedDrops.SIZE];
            final float spinCos = r[at + PackedDrops.A], spinSin = r[at + PackedDrops.B];
            final float cos = spinCos * turnCos - spinSin * turnSin;
            final float sin = spinSin * turnCos + spinCos * turnSin;
            final int c = (int) r[at + PackedDrops.C];
            final float red = pale(((c >> 16) & 0xFF) / 255F), green = pale(((c >> 8) & 0xFF) / 255F),
                    blue = pale((c & 0xFF) / 255F);
            billboard(quads, view, x, y, z, cos, sin, half, u0, 0F, u1, 1F, color(red, green, blue, DUST_ALPHA * fade),
                    light((int) r[at + PackedDrops.LIGHT]));
        }
    }

    // A channel of the dust's color, DUST_PALENESS of the way to white
    private static float pale(final float channel) {
        return channel + (1F - channel) * DUST_PALENESS;
    }

    /**
     * A textured square facing the camera, turned in its plane by the angle whose cos and sin are given
     */
    private static void billboard(final Quads quads, final View view, final float x, final float y, final float z,
            final float turnCos, final float turnSin, final float halfSize, final float u0, final float v0,
            final float u1, final float v1, final int color, final int light) {
        final float cos = turnCos * halfSize, sin = turnSin * halfSize;
        final float ax = view.leftX * cos + view.upX * sin, ay = view.leftY * cos + view.upY * sin,
                az = view.leftZ * cos + view.upZ * sin;
        final float bx = view.upX * cos - view.leftX * sin, by = view.upY * cos - view.leftY * sin,
                bz = view.upZ * cos - view.leftZ * sin;
        quads.vertex(x - ax - bx, y - ay - by, z - az - bz, u1, v1, color, light);
        quads.vertex(x - ax + bx, y - ay + by, z - az + bz, u1, v0, color, light);
        quads.vertex(x + ax + bx, y + ay + by, z + az + bz, u0, v0, color, light);
        quads.vertex(x + ax - bx, y + ay - by, z + az - bz, u0, v1, color, light);
    }
}
