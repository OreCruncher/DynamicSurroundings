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

package org.orecruncher.dsurround.client.renderer.weather;

import java.util.Random;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.client.weather.compat.RandomThings;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class StormRenderer {

	private static final double[] RAIN_X_COORDS = new double[1024];
	private static final double[] RAIN_Y_COORDS = new double[1024];

	static {
		for (int i = 0; i < 32; ++i) {
			for (int j = 0; j < 32; ++j) {
				final double f2 = j - 16;
				final double f3 = i - 16;
				final double f4 = MathHelper.sqrt(f2 * f2 + f3 * f3);
				RAIN_X_COORDS[i << 5 | j] = (-f3 / f4) * 0.5D;
				RAIN_Y_COORDS[i << 5 | j] = (f2 / f4) * 0.5D;
			}
		}
	}

	private final Random random = new XorShiftRandom();
	private final BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();

	/**
	 * What falls in each column around the player, and where, looked up once a tick rather than every frame: the
	 * precipitation height, biome, type and light only change with the world, which changes on the tick. Looking them
	 * up every frame made about 12 MB of BlockPos a second in a storm (the chunk cache's precipitation height).
	 */
	private static final class Columns {
		static final int MAX_RANGE = 10;
		static final int SIDE = MAX_RANGE * 2 + 1;

		final PrecipitationType[] type = new PrecipitationType[SIDE * SIDE];
		final BiomeInfo[] biome = new BiomeInfo[SIDE * SIDE];
		final int[] bottom = new int[SIDE * SIDE];
		final int[] top = new int[SIDE * SIDE];
		final int[] light = new int[SIDE * SIDE];

		// What the columns were looked up for: the tick, the world, where the player and camera were, the range
		int tick = Integer.MIN_VALUE;
		World world;
		int playerX, playerY, playerZ, cameraY, range;

		boolean isFor(final int tick, final World world, final BlockPos player, final int cameraY, final int range) {
			return this.tick == tick && this.world == world && this.playerX == player.getX()
					&& this.playerY == player.getY() && this.playerZ == player.getZ() && this.cameraY == cameraY
					&& this.range == range;
		}

		static int index(final int dx, final int dz) {
			return (dz + MAX_RANGE) * SIDE + dx + MAX_RANGE;
		}
	}

	private final Columns columns = new Columns();

	private void lookUpColumns(@Nonnull final World world, @Nonnull final ISeasonInfo season, final int tick,
			@Nonnull final BlockPos player, final int cameraY, final int range) {
		final Columns c = this.columns;
		c.tick = tick;
		c.world = world;
		c.playerX = player.getX();
		c.playerY = player.getY();
		c.playerZ = player.getZ();
		c.cameraY = cameraY;
		c.range = range;
		for (int dz = -range; dz <= range; ++dz) {
			for (int dx = -range; dx <= range; ++dx) {
				final int i = Columns.index(dx, dz);
				final int gridX = c.playerX + dx;
				final int gridZ = c.playerZ + dz;
				c.type[i] = PrecipitationType.NONE;
				c.biome[i] = null;
				this.mutable.setPos(gridX, 0, gridZ);

				if (RandomThings.isRainShielded(world, this.mutable))
					continue;

				final BiomeInfo biome = BiomeUtil.getBiomeData(BiomeUtil.biomeAt(ClientChunkCache.instance(), this.mutable));

				final int precipHeight = season.getPrecipitationHeight(this.mutable).getY();
				final int k2 = Math.max(c.playerY - range, precipHeight);
				final int l2 = Math.max(c.playerY + range, precipHeight);
				if (k2 == l2)
					continue;

				this.mutable.setPos(gridX, k2, gridZ);
				final PrecipitationType pt = season.getPrecipitationType(this.mutable, biome);
				if (pt == PrecipitationType.NONE)
					continue;

				this.mutable.setPos(gridX, Math.max(precipHeight, cameraY), gridZ);
				c.type[i] = pt;
				c.biome[i] = biome;
				c.bottom[i] = k2;
				c.top[i] = l2;
				c.light[i] = ClientChunkCache.instance().getCombinedLight(this.mutable, 0);
			}
		}
	}

	// The sheets' quads, relative to the camera, a draw for each texture in turn: written a quad at a time, the
	// columns were 8 BufferBuilder calls a corner
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	private static ResourceLocation effectTexture = null;
	private static double viewX, viewY, viewZ;

	private static void setupForRender(@Nonnull final ResourceLocation r) {
		if (effectTexture != r) {
			if (effectTexture == null) {
				final RenderManager manager = Minecraft.getMinecraft().getRenderManager();
				viewX = manager.viewerPosX;
				viewY = manager.viewerPosY;
				viewZ = manager.viewerPosZ;
			} else {
				QUADS.draw();
			}
			effectTexture = r;
			Minecraft.getMinecraft().getTextureManager().bindTexture(r);
			QUADS.begin();
		}
	}

	private static void closeRender() {
		if (effectTexture != null)
			QUADS.draw();
		QUADS.begin();
		effectTexture = null;
	}

	/**
	 * A corner of a sheet, at a place in the world (as vanilla's weather writes it, through BufferBuilder's translation
	 * to the camera)
	 */
	private static void corner(final double x, final double y, final double z, final double u, final double v,
			final int color, final int light) {
		QUADS.vertex((float) (x - viewX), (float) (y - viewY), (float) (z - viewZ), (float) u, (float) v, color, light);
	}

	/**
	 * Render rain and snow, and dust
	 *
	 * @param dustOnly draws only the dust, where particle weather draws the rain and snow
	 */
	public void render(@Nonnull final EntityRenderer renderer, final float partialTicks, final boolean dustOnly) {

		// Don't use EnvironState - may not have been initialized when rendering
		// starts.
		final Minecraft mc = Minecraft.getMinecraft();
		final Entity entity = mc.getRenderViewEntity();

		if (entity == null || SAFE.isFailed())
			return;

		final World world = mc.world;

		IDimensionInfo info = CapabilityDimensionInfo.getCapability(world);
		if (info != null && !info.hasWeather())
			return;

		final float rainStrength = Weather.getIntensityLevel();
		if (rainStrength <= 0.0F)
			return;

		final float alphaRatio = rainStrength / Weather.getMaxIntensityLevel();// world.getRainStrength(partialTicks);

		renderer.enableLightmap();
		try {
			drawSheets(world, entity, partialTicks, dustOnly, alphaRatio);
		} catch (final Throwable t) {
			SAFE.failed(t, StormRenderer::discard);
		} finally {
			GlStateManager.enableCull();
			GlStateManager.disableBlend();
			GlStateManager.alphaFunc(516, 0.1F);
			renderer.disableLightmap();
		}
	}

	private static final RenderFailSafe SAFE = new RenderFailSafe(
			"Unable to draw the weather's sheets; the rain, snow and dust sheets are off until a restart");

	// What a failed draw left: the quads and the texture they were for
	private static void discard() {
		QUADS.begin();
		effectTexture = null;
	}

	private void drawSheets(@Nonnull final World world, @Nonnull final Entity entity, final float partialTicks,
			final boolean dustOnly, final float alphaRatio) {
		final Minecraft mc = Minecraft.getMinecraft();
		GlStateManager.disableCull();
		GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
				GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
				GlStateManager.DestFactor.ZERO);
		GlStateManager.alphaFunc(516, 0.1F);

		final int range = mc.gameSettings.fancyGraphics ? 10 : 5;
		final int renderCount = RenderWeather.getRendererUpdateCount();
		final float f1 = renderCount + partialTicks;

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

		final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
		final Weather.Properties props = Weather.getWeatherProperties();

		// Around the camera's entity, as vanilla's weather: EnvironState's position is the player's, not the camera's
		// while spectating a mob, and (0, 0, 0) until the handler's first tick
		final BlockPos playerPos = new BlockPos(MathHelper.floor(entity.posX), MathHelper.floor(entity.posY),
				MathHelper.floor(entity.posZ));
		final int playerX = playerPos.getX();
		final int playerZ = playerPos.getZ();
		final int cameraY = MathHelper.floor(mc.getRenderManager().viewerPosY);
		if (!this.columns.isFor(renderCount, world, playerPos, cameraY, range))
			lookUpColumns(world, season, renderCount, playerPos, cameraY, range);

		this.frame.set(props, entity, playerX, playerZ, range, renderCount, partialTicks, f1, alphaRatio, dustOnly);
		for (int dz = -range; dz <= range; ++dz)
			for (int dx = -range; dx <= range; ++dx)
				column(dx, dz);

		closeRender();
	}

	// The loop over the columns is no more than a call a column, and each column's work is in methods of their own.
	// In some sessions HotSpot (Java 8) left render in the interpreter for good, the rest of the game compiled: a mass
	// deoptimization as each profile recording starts (JFR retransforms its event classes), and render not compiled
	// again. With the whole loop in it, the sheets then took 0.36 ms of CPU a frame in a snowstorm, against 0.05
	// compiled. Held in the interpreter on purpose (-XX:CompileCommand=exclude on render), it took 0.36 ms in the snow
	// and 0.28 in the rain that way, 0.08 and 0.07 this way; compiled, the two are the same (2026-12-07).

	// What every column of a frame shares
	private static final class Frame {
		Weather.Properties props;
		double entityX, entityZ;
		int playerX, playerZ, range, renderCount;
		float partialTicks, f1, alphaRatio;
		boolean dustOnly;

		void set(@Nonnull final Weather.Properties props, @Nonnull final Entity entity, final int playerX,
				final int playerZ, final int range, final int renderCount, final float partialTicks, final float f1,
				final float alphaRatio, final boolean dustOnly) {
			this.props = props;
			this.entityX = entity.posX;
			this.entityZ = entity.posZ;
			this.playerX = playerX;
			this.playerZ = playerZ;
			this.range = range;
			this.renderCount = renderCount;
			this.partialTicks = partialTicks;
			this.f1 = f1;
			this.alphaRatio = alphaRatio;
			this.dustOnly = dustOnly;
		}
	}

	private final Frame frame = new Frame();

	private void column(final int dx, final int dz) {
		final Frame fr = this.frame;
		final int column = Columns.index(dx, dz);
		final PrecipitationType pt = this.columns.type[column];
		if (pt == PrecipitationType.NONE || (fr.dustOnly && pt != PrecipitationType.DUST))
			return;

		final int gridX = fr.playerX + dx;
		final int gridZ = fr.playerZ + dz;
		final int idx = (dz + 16) * 32 + dx + 16;
		final double rainX = RAIN_X_COORDS[idx];
		final double rainY = RAIN_Y_COORDS[idx];
		final int k2 = this.columns.bottom[column];
		final int l2 = this.columns.top[column];

		final int seed = (gridZ << 16) ^ gridX;
		this.random.setSeed(seed);

		final double d6 = gridX + 0.5F - fr.entityX;
		final double d7 = gridZ + 0.5F - fr.entityZ;
		final float f3 = MathHelper.sqrt(d6 * d6 + d7 * d7) / fr.range;

		final int combinedLight = this.columns.light[column];

		if (pt == PrecipitationType.RAIN)
			rainColumn(fr.props, gridX, gridZ, k2, l2, rainX, rainY, seed, fr.renderCount, fr.partialTicks, f3,
					fr.alphaRatio, combinedLight);
		else
			snowOrDustColumn(fr.props, this.columns.biome[column], pt, gridX, gridZ, k2, l2, rainX, rainY,
					fr.renderCount, fr.partialTicks, fr.f1, f3, fr.alphaRatio, combinedLight);
	}

	private void rainColumn(@Nonnull final Weather.Properties props, final int gridX, final int gridZ, final int k2,
			final int l2, final double rainX, final double rainY, final int seed, final int renderCount,
			final float partialTicks, final float f3, final float alphaRatio, final int combinedLight) {
		setupForRender(props.getRainTexture());

		// d8 makes the rain fall down. Assumes texture height of 512 pixels.
		final double d5 = ((double) (renderCount + seed & 31) + (double) partialTicks)
				/ 32.0D * (3.0D + this.random.nextDouble());

		final float alpha = ((1.0F - f3 * f3) * 0.5F + 0.5F) * alphaRatio;
		final int color = QuadWriter.color(1.0F, 1.0F, 1.0F, alpha);
		final int light = QuadWriter.packedLight(combinedLight);

		corner(gridX - rainX + 0.5D, k2, gridZ - rainY + 0.5D, 0.0D, k2 * 0.25D + d5, color, light);
		corner(gridX + rainX + 0.5D, k2, gridZ + rainY + 0.5D, 1.0D, k2 * 0.25D + d5, color, light);
		corner(gridX + rainX + 0.5D, l2, gridZ + rainY + 0.5D, 1.0D, l2 * 0.25D + d5, color, light);
		corner(gridX - rainX + 0.5D, l2, gridZ - rainY + 0.5D, 0.0D, l2 * 0.25D + d5, color, light);
	}

	private void snowOrDustColumn(@Nonnull final Weather.Properties props, @Nonnull final BiomeInfo biome,
			@Nonnull final PrecipitationType pt, final int gridX, final int gridZ, final int k2, final int l2,
			final double rainX, final double rainY, final int renderCount, final float partialTicks, final float f1,
			final float f3, final float alphaRatio, final int combinedLight) {
		final Color color;
		final ResourceLocation texture;

		if (pt == PrecipitationType.DUST) {
			color = biome.getDustColor();
			texture = props.getDustTexture();
		} else {
			color = Color.WHITE;
			texture = props.getSnowTexture();
		}

		setupForRender(texture);

		// d8 makes the snow fall down. Assumes texture height of 512 pixels.
		final double d8 = ((renderCount & 511) + partialTicks) / 512.0F;
		// The 0.2F factor was originally 0.01F. It
		// affects the horizontal movement of particles,
		// which works well for dust.
		final float factor = biome.getHasDust() ? 0.2F : 0.01F;
		// d9 shifts the texture left/right
		final double d9 = this.random.nextDouble()
				+ (double) f1 * factor * ((float) this.random.nextGaussian());
		// d10 shifts the texture up/down
		final double d10 = this.random.nextDouble() + f1 * (float) this.random.nextGaussian() * 0.001D;

		final float alpha = ((1.0F - f3 * f3) * 0.3F + 0.5F) * alphaRatio;
		final int cl = (combinedLight * 3 + 15728880) / 4;
		final int packed = QuadWriter.color(color.red, color.green, color.blue, alpha);
		final int light = QuadWriter.light(cl >> 16 & 65535, cl & 65535);

		corner(gridX - rainX + 0.5D, k2, gridZ - rainY + 0.5D, 0.0D + d9, k2 * 0.25D + d8 + d10, packed, light);
		corner(gridX + rainX + 0.5D, k2, gridZ + rainY + 0.5D, 1.0D + d9, k2 * 0.25D + d8 + d10, packed, light);
		corner(gridX + rainX + 0.5D, l2, gridZ + rainY + 0.5D, 1.0D + d9, l2 * 0.25D + d8 + d10, packed, light);
		corner(gridX - rainX + 0.5D, l2, gridZ - rainY + 0.5D, 0.0D + d9, l2 * 0.25D + d8 + d10, packed, light);
	}
}
