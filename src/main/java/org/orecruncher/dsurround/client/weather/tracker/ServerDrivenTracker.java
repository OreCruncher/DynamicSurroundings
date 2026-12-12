/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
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
package org.orecruncher.dsurround.client.weather.tracker;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.event.WeatherUpdateEvent;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ServerDrivenTracker extends SimulationTracker {

	protected float thunderStrength = 0.0F;

	@Override
	protected String type() {
		return "SERVER";
	}

	@Override
	public float getThunderStrength() {
		return this.thunderStrength;
	}

	@Override
	public float getCurrentVolume() {
		return 0.05F + 0.95F * this.intensityLevel;
	}

	public void update(@Nonnull final WeatherUpdateEvent event) {
		this.maxIntensityLevel = event.maxRainIntensity;
		this.thunderStrength = event.thunderStrength;
		this.nextThunderEvent = event.nextThunderEvent;
		setCurrentIntensity(event.rainIntensity);
	}

	@Override
	public void update() {
		// Don't want to do the simulation
	}

}
