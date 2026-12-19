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

package org.orecruncher.dsurround.registry.dimension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.registry.Registry;
import org.orecruncher.dsurround.registry.config.DimensionConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;

import net.minecraft.world.World;

public final class DimensionRegistry extends Registry {

	public DimensionRegistry() {
		super("Dimension Registry");
	}

	// The configs merged as the registry loads, then published whole: a dimension can load on the integrated
	// server's thread while the client thread reloads the registry, and the list was cleared and filled in place
	private List<DimensionConfig> building = new ArrayList<>();
	private volatile List<DimensionConfig> cache = Collections.emptyList();
	// Counted up each load, so a dimension's info knows to work itself out again (DimensionInfo)
	private volatile int generation;

	@Override
	protected void preInit() {
		this.building = new ArrayList<>();
	}

	@Override
	protected void init(@Nonnull final ModConfiguration cfg) {
		cfg.dimensions.forEach(this::register);
	}

	@Override
	protected void postInit() {
		this.cache = Collections.unmodifiableList(this.building);
		this.generation++;
	}

	@Override
	protected void complete() {
		if (ModOptions.diagnostics.enableDebugLogging) {
			ModBase.log().info("*** DIMENSION REGISTRY (cache) ***");
			this.cache.stream().map(Object::toString).forEach(ModBase.log()::info);
		}
	}

	/**
	 * The loads so far: a dimension's info made before the last one works itself out again
	 */
	public int generation() {
		return this.generation;
	}

	public void register(@Nonnull final DimensionConfig entry) {
		if (entry.dimensionId == null && entry.name == null)
			return;
		for (final DimensionConfig data : this.building)
			if (data.equals(entry)) {
				merge(data, entry);
				return;
			}
		// A copy, merged into by later entries: the entry itself belongs to the configs every registry reads
		final DimensionConfig copy = new DimensionConfig();
		merge(copy, entry);
		this.building.add(copy);
	}

	// Every key of DimensionConfig, or it is lost here (sunAngle was: the Twilight Forest's held sun never came through);
	// DimensionRegistryTests sets each and looks for it after
	static void merge(@Nonnull final DimensionConfig data, @Nonnull final DimensionConfig entry) {
		if (data.dimensionId == null)
			data.dimensionId = entry.dimensionId;
		if (data.name == null)
			data.name = entry.name;
		if (entry.hasAurora != null)
			data.hasAurora = entry.hasAurora;
		if (entry.hasHaze != null)
			data.hasHaze = entry.hasHaze;
		if (entry.hasWeather != null)
			data.hasWeather = entry.hasWeather;
		if (entry.cloudHeight != null)
			data.cloudHeight = entry.cloudHeight;
		if (entry.seaLevel != null)
			data.seaLevel = entry.seaLevel;
		if (entry.skyHeight != null)
			data.skyHeight = entry.skyHeight;
		if (entry.hasFog != null)
			data.hasFog = entry.hasFog;
		if (entry.alwaysOutside != null)
			data.alwaysOutside = entry.alwaysOutside;
		if (entry.hasGroundFog != null)
			data.hasGroundFog = entry.hasGroundFog;
		if (entry.worldActors != null)
			data.worldActors = entry.worldActors;
		if (entry.dynamicClouds != null)
			data.dynamicClouds = entry.dynamicClouds;
		if (entry.heatHaze != null)
			data.heatHaze = entry.heatHaze;
		if (entry.sunAngle != null)
			data.sunAngle = entry.sunAngle;
		if (entry.halos != null)
			data.halos = entry.halos;
	}

	@Nullable
	public DimensionConfig getData(@Nonnull final World world) {
		for (final DimensionConfig e : this.cache)
			if ((e.dimensionId != null && e.dimensionId == world.provider.getDimension())
					|| (e.name != null && e.name.equals(world.provider.getDimensionType().getName())))
				return e;
		return null;
	}
}
