// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/ShoreFoam.java @ d3c3c35165
// 26.x not taken: 3ec0ad5e9e the names missing are newer Minecraft's (Camera, ClientLevel, Heightmap, sprites): this is that port, in 1.12.2's

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.FoamPatch;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;

/**
 * A patch of foam at the front of a wave on a beach: it slides up over the water's edge and onto the shore, then back,
 * fading as it goes, lying on whatever is under it. Unlike {@link WaterFoam} it isn't carried by the water, and it can
 * cross dry ground. Flat, as foam is.
 * <p>
 * Not one of the game's particles, as 26.x's is: 1.12.2 draws those before the water, which covered the half of a
 * wave out on it. Drawn after the water by {@link org.orecruncher.dsurround.client.fx.particle.FoamPatches}, with the
 * waterfalls' foam, whose sprites it shares.
 */
public class ShoreFoam implements FoamPatch {

    // How far above what it lies on, so it isn't hidden by it
    private static final double LIFT = 0.03D;
    // How quickly it settles to the height of what is under it
    private static final double SETTLE = 0.2D;
    // How far the ground can rise above the water it started on before it stops at it, in blocks: enough for a shore
    // level with the water, and no block higher
    private static final double MAX_RISE = 0.5D;
    // How far toward white the biome's water color is shifted
    private static final float WHITENESS = 0.9F;
    private static final float PEAK_ALPHA = 0.8F;

    private final World level;
    private final double startX, startZ, startY;
    private final double reachX, reachZ;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final int lifetime;
    private final float quadSize;
    private final float cos, sin;
    private final int sprite;
    private final float rCol, gCol, bCol;
    private double xo, yo, zo;
    private double x, y, z;
    private int age;
    private boolean removed;
    private int light;
    private float fade, oFade;
    // The furthest it can go, 0 to 1 of its reach: lowered if it comes to a rise
    private float furthest = 1F;
    private float along;

    /**
     * @param surfaceY the surface of the water where it starts
     * @param dirX     the way up the shore, along X, as part of a unit vector
     * @param dirZ     along Z
     * @param reach    how far up the shore it goes, in blocks
     * @param lifetime how long the wave takes, up and back, in ticks
     * @param scale    on the patch's size
     */
    public static ShoreFoam create(World level, double x, double surfaceY, double z, double dirX, double dirZ, double reach,
                                   int lifetime, float scale, RandomSource random) {
        return new ShoreFoam(level, x, surfaceY, z, dirX, dirZ, reach, lifetime, scale, random);
    }

    private ShoreFoam(World level, double x, double y, double z, double dirX, double dirZ, double reach, int lifetime,
                      float scale, RandomSource random) {
        this.level = level;
        this.x = this.xo = x;
        this.y = this.yo = y + LIFT;
        this.z = this.zo = z;
        this.startX = x;
        this.startZ = z;
        this.startY = y;
        this.reachX = dirX * reach;
        this.reachZ = dirZ * reach;
        this.lifetime = lifetime;
        this.sprite = random.nextInt(WaterFoam.SPRITES);
        this.quadSize = (0.2F + random.nextFloat() * 0.2F) * scale;
        // Turned by a roll of its own in its plane, or every patch along a shore faces the same way
        float roll = random.nextFloat() * Mth.TWO_PI;
        this.cos = Mth.cos(roll);
        this.sin = Mth.sin(roll);

        Color biomeColor = BiomeUtil.getColorForLiquid(level, new BlockPos(x, y, z));
        this.rCol = Mth.lerp(WHITENESS, biomeColor.red, 1F);
        this.gCol = Mth.lerp(WHITENESS, biomeColor.green, 1F);
        this.bCol = Mth.lerp(WHITENESS, biomeColor.blue, 1F);
        this.light = WaterLight.surface(new BlockPos(x, y, z));
    }

    @Override
    public World world() {
        return this.level;
    }

    @Override
    public boolean isAlive() {
        return !this.removed;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        this.oFade = this.fade;
        if (this.age++ >= this.lifetime) {
            this.removed = true;
            return;
        }

        float life = (float) this.age / this.lifetime;
        this.fade = alphaAt(life);
        float next = Math.min(reachAt(life), this.furthest);
        double x = this.startX + this.reachX * next;
        double z = this.startZ + this.reachZ * next;
        double ground = this.groundAt(x, z);
        if (ground > this.startY + MAX_RISE) {
            // A rise: it goes no further up the shore, and waits there to go back
            this.furthest = this.along;
            next = Math.min(next, this.along);
            x = this.startX + this.reachX * next;
            z = this.startZ + this.reachZ * next;
            ground = this.groundAt(x, z);
        }
        this.along = next;
        this.x = x;
        this.y = Mth.lerp(SETTLE, this.y, ground + LIFT);
        this.z = z;
        // Lit as the surface it lies on, water's or the shore's
        this.light = WaterLight.surface(this.probe.setPos(this.x, this.y, this.z));
    }

    /**
     * The height of what foam lies on here: the water's surface, or the top of the ground (a snow layer's, a slab's)
     */
    private double groundAt(double x, double z) {
        this.probe.setPos(Mth.floor(x), 0, Mth.floor(z));
        int top = this.level.getPrecipitationHeight(this.probe).getY() - 1;
        this.probe.setY(top);
        IBlockState state = this.level.getBlockState(this.probe);
        if (state.getMaterial().isLiquid()) {
            double water = WaterFoam.fluidHeight(this.level, this.probe, state);
            return top + (Double.isNaN(water) ? 1D : water);
        }
        AxisAlignedBB box = state.getBoundingBox(this.level, this.probe);
        return top + (state.getMaterial() == Material.AIR ? 0D : box.maxY);
    }

    @Override
    public void render(QuadWriter quads, float partialTick, double camX, double camY, double camZ) {
        float alpha = Mth.lerp(partialTick, this.oFade, this.fade) * PEAK_ALPHA;
        double px = Mth.lerp(partialTick, this.xo, this.x) - camX;
        double py = Mth.lerp(partialTick, this.yo, this.y) - camY;
        double pz = Mth.lerp(partialTick, this.zo, this.z) - camZ;
        if (FoamPatches.isBehind(px, py, pz))
            return;
        float u0 = (float) this.sprite / WaterFoam.SPRITES;
        float u1 = (this.sprite + 1F) / WaterFoam.SPRITES;
        // Written with a QuadWriter: element by element, a storm's beach of patches cost 0.5 ms a frame
        int color = QuadWriter.color(this.rCol, this.gCol, this.bCol, alpha);
        int light = QuadWriter.packedLight(this.light);
        this.vertex(quads, px, py, pz, 1F, -1F, u1, 1F, color, light);
        this.vertex(quads, px, py, pz, 1F, 1F, u1, 0F, color, light);
        this.vertex(quads, px, py, pz, -1F, 1F, u0, 0F, color, light);
        this.vertex(quads, px, py, pz, -1F, -1F, u0, 1F, color, light);
    }

    private void vertex(QuadWriter quads, double px, double py, double pz, float cx, float cz, float u, float v,
                        int color, int light) {
        double ox = (cx * this.cos - cz * this.sin) * this.quadSize;
        double oz = (cx * this.sin + cz * this.cos) * this.quadSize;
        quads.vertex((float) (px + ox), (float) py, (float) (pz + oz), u, v, color, light);
    }

    /**
     * How far up the shore it is, 0 to 1, a share of the way through its life: quickly up, slowing to the top, and back
     */
    static float reachAt(float life) {
        return Mth.sin(Mth.PI * Math.min(1F, life));
    }

    /**
     * How strong it is a share of the way through its life: in gradually as it rolls in, thinning from the top of the
     * wave on
     */
    static float alphaAt(float life) {
        return Math.min(1F, life * 2.5F) * (1F - life * life);
    }
}
