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

package org.orecruncher.dsurround.client.handlers;

import java.util.Arrays;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.scanners.AlwaysOnBlockEffectScanner;
import org.orecruncher.dsurround.client.handlers.scanners.ClientPlayerLocus;
import org.orecruncher.dsurround.client.handlers.scanners.RandomBlockEffectScanner;
import org.orecruncher.dsurround.client.handlers.scanners.VanillaDisplayTicks;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.profiling.BlockQuerySamples;
import org.orecruncher.dsurround.profiling.RandomBlockSamples;
import org.orecruncher.dsurround.proxy.ProxyClient;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class AreaBlockEffectsHandler extends EffectHandlerBase {

	//@formatter:off
	protected final ClientPlayerLocus locus = new ClientPlayerLocus();
	protected final RandomBlockEffectScanner nearEffects = new RandomBlockEffectScanner(
		this.locus,
		RandomBlockEffectScanner.NEAR_RANGE
	);
	protected final RandomBlockEffectScanner farEffects = new RandomBlockEffectScanner(
		this.locus,
		RandomBlockEffectScanner.FAR_RANGE
	);
	protected final AlwaysOnBlockEffectScanner alwaysOn = new AlwaysOnBlockEffectScanner(
		this.locus,
		ModOptions.blockEffects.blockEffectRange
	);
	//@formatter:on

	// Both samplers' counts for a recording, reused each tick
	private final int[] counts = new int[RandomBlockSamples.SHELLS * RandomBlockSamples.KINDS];

	// Whether the last tick's blocks were the samplers' own, not the game's display tick's (the diagnostics overlay)
	private boolean ownSamples;

	// The range the chunk cache was last sized for (ProxyClient sizes it at startup)
	protected int cacheRange = ProxyClient.chunkCacheRange();
	// And whether it caches (Enable Client Chunk Caching): it took a restart to change
	protected boolean cacheCaching = ModOptions.generalOptions.enableClientChunkCaching;

	public AreaBlockEffectsHandler() {
		super("Area Block Effects");
	}

	@Override
	public void process(@Nonnull final EntityPlayer player) {
		// A changed range starts the scan over (blocks are only looked at as they come into range, so
		// effects past a lowered range would never come back), and the chunk cache the effects read their
		// neighbors through has to reach as far. The cache is resized first: a new one is empty until the
		// next tick fills it, and a scan started against it would find no neighbors.
		final int range = ModOptions.blockEffects.blockEffectRange;
		final int cache = ProxyClient.chunkCacheRange();
		final boolean caching = ModOptions.generalOptions.enableClientChunkCaching;
		final boolean resized = cache != this.cacheRange || caching != this.cacheCaching;
		if (resized) {
			ProxyClient.sizeChunkCache();
			this.cacheRange = cache;
			this.cacheCaching = caching;
		} else {
			this.alwaysOn.setRange(range);
		}
		// While /dsprofile records: what both samplers find by distance, and their time a sample
		final int[] counts = RandomBlockSamples.isRecording() ? this.counts : null;
		if (counts != null)
			Arrays.fill(counts, 0);
		RandomBlockEffectScanner.beginCounts(counts, this.locus.getCenter());
		// The blocks the game's own random display tick read last tick, the same spread the samplers would read
		// (VanillaDisplayTicks); where none came, the samplers read their own
		final boolean timed = BlockQuerySamples.isRecording();
		final long began = timed ? System.nanoTime() : 0;
		int samples = VanillaDisplayTicks.drainInto(this.nearEffects);
		this.ownSamples = samples == 0;
		if (this.ownSamples) {
			this.nearEffects.update();
			this.farEffects.update();
			samples = this.nearEffects.samplesPerTick() + this.farEffects.samplesPerTick();
		}
		if (timed)
			BlockQuerySamples.sampled(System.nanoTime() - began, samples);
		RandomBlockEffectScanner.beginCounts(null, BlockPos.ORIGIN);
		if (counts != null)
			RandomBlockSamples.ticked(range, counts);
		if (!resized)
			this.alwaysOn.update();
	}

	@SubscribeEvent
	public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
		event.add(CollectDiagnosticsEvent.Section.Systems,
				"Random block samples: " + (this.ownSamples ? "own" : "the game's display tick"));
	}

	@Override
	public void onConnect() {
		VanillaDisplayTicks.clear();
		MinecraftForge.EVENT_BUS.register(this.alwaysOn);
	}

	@Override
	public void onDisconnect() {
		VanillaDisplayTicks.clear();
		MinecraftForge.EVENT_BUS.unregister(this.alwaysOn);
		this.alwaysOn.reset();
	}

	@Override
	public void onWorldEnd() {
		this.alwaysOn.reset();
	}

}
