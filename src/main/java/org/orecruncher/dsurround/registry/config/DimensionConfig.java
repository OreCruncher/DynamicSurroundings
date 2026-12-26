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

package org.orecruncher.dsurround.registry.config;

import javax.annotation.Nonnull;

import com.google.gson.annotations.SerializedName;

public class DimensionConfig {
	@SerializedName("dimId")
	public Integer dimensionId = null;
	@SerializedName("name")
	public String name = null;
	@SerializedName("seaLevel")
	public Integer seaLevel = null;
	@SerializedName("skyHeight")
	public Integer skyHeight = null;
	@SerializedName("cloudHeight")
	public Integer cloudHeight = null;
	@SerializedName("haze")
	public Boolean hasHaze = null;
	@SerializedName("aurora")
	public Boolean hasAurora = null;
	@SerializedName("weather")
	public Boolean hasWeather = null;
	@SerializedName("fog")
	public Boolean hasFog = null;
	@SerializedName("groundFog")
	public Boolean hasGroundFog = null;
	@SerializedName("alwaysOutside")
	public Boolean alwaysOutside = null;
	// Whether world actors (dust devils and the like) appear in it; a dimension with sky light if not given
	@SerializedName("worldActors")
	public Boolean worldActors = null;
	// Whether the mod's dynamic clouds are drawn in it, in place of vanilla's; a surface world (where vanilla draws
	// clouds) if not given
	@SerializedName("dynamicClouds")
	public Boolean dynamicClouds = null;
	// How strong the heat haze is in it, 0 to 1; none if not given
	@SerializedName("heatHaze")
	public Float heatHaze = null;
	// Where the sun always is there for the mod's effects, in degrees (noon 0, midnight 180), for a dimension whose sun
	// never moves (Twilight Forest's is held at 81, which read as sunset forever); the game's sun if not given
	@SerializedName("sunAngle")
	public Float sunAngle = null;
	// Whether halos and sun dogs show in its sky; yes if not given. Twilight Forest's sky has no sun or moon to ring
	@SerializedName("halos")
	public Boolean halos = null;

	@Override
	@Nonnull
	public String toString() {
		final StringBuilder builder = new StringBuilder();
		if (this.dimensionId != null)
			builder.append("dimensionId: ").append(this.dimensionId.intValue()).append(" ");
		if (this.name != null)
			builder.append("name: ").append(this.name).append(" ");
		if (this.seaLevel != null)
			builder.append("seaLevel: ").append(this.seaLevel.intValue()).append(" ");
		if (this.skyHeight != null)
			builder.append("skyHeight: ").append(this.skyHeight.intValue()).append(" ");
		if (this.cloudHeight != null)
			builder.append("cloudHeight: ").append(this.cloudHeight.intValue()).append(" ");
		if (this.hasAurora != null)
			builder.append("hasAurora: ").append(this.hasAurora.booleanValue()).append(" ");
		if (this.hasHaze != null)
			builder.append("hasHaze: ").append(this.hasHaze.booleanValue()).append(" ");
		if (this.hasWeather != null)
			builder.append("hasWeather: ").append(this.hasWeather.booleanValue()).append(" ");
		if (this.hasFog != null)
			builder.append("hasFog: ").append(this.hasFog.booleanValue()).append(" ");
		if (this.hasGroundFog != null)
			builder.append("hasGroundFog: ").append(this.hasGroundFog.booleanValue()).append(" ");
		if (this.alwaysOutside != null)
			builder.append("alwaysOutside: ").append(this.alwaysOutside.booleanValue()).append(" ");
		if (this.worldActors != null)
			builder.append("worldActors: ").append(this.worldActors.booleanValue()).append(" ");
		if (this.dynamicClouds != null)
			builder.append("dynamicClouds: ").append(this.dynamicClouds.booleanValue()).append(" ");
		if (this.heatHaze != null)
			builder.append("heatHaze: ").append(this.heatHaze.floatValue()).append(" ");
		if (this.sunAngle != null)
			builder.append("sunAngle: ").append(this.sunAngle.floatValue()).append(" ");
		if (this.halos != null)
			builder.append("halos: ").append(this.halos.booleanValue()).append(" ");
		return builder.toString();
	}

	@Override
	public int hashCode() {
		return this.dimensionId != null ? this.dimensionId.hashCode()
				: this.name != null ? this.name.hashCode() : super.hashCode();
	}

	@Override
	public boolean equals(final Object obj) {
		if (obj instanceof DimensionConfig) {
			final DimensionConfig dc = (DimensionConfig) obj;
			return (this.dimensionId != null && this.dimensionId.equals(dc.dimensionId))
					|| (this.name != null && this.name.equals(dc.name));
		}
		return false;
	}
}
