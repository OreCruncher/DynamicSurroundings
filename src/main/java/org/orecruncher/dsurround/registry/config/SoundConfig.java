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

import org.apache.commons.lang3.StringUtils;

import com.google.gson.annotations.SerializedName;

public class SoundConfig {
	@SerializedName("sound")
	public String sound = null;
	@SerializedName("title")
	public String title = null;
	@SerializedName("conditions")
	public String conditions = StringUtils.EMPTY;
	@SerializedName("soundType")
	public String soundType = null;
	@SerializedName("category")
	public String soundCategory = null;
	@SerializedName("volume")
	public Float volume = null;
	@SerializedName("pitch")
	public Float pitch = null;
	@SerializedName("weight")
	public Integer weight = null;
	@SerializedName("variable")
	public Boolean variable = null;
	@SerializedName("repeatDelayRandom")
	public Integer repeatDelayRandom = null;
	@SerializedName("repeatDelay")
	public Integer repeatDelay = null;
	@SerializedName("spot")
	public Boolean spotSound = null;
	@SerializedName("step")
	public Boolean step = null;
	// A wind loop: its volume follows the wind (see WindSounds)
	@SerializedName("followsWind")
	public Boolean followsWind = null;
	// A background sound's volume now, 0 to 1, a script (the 26.x line's acoustic volume): times its volume
	@SerializedName("volumeScript")
	public String volumeScript = null;
	// Music (soundType MUSIC): the ticks the music manager waits after it, at least and at most, and whether it may
	// replace the music playing (the 26.x line's factory music settings)
	@SerializedName("musicMinDelay")
	public Integer musicMinDelay = null;
	@SerializedName("musicMaxDelay")
	public Integer musicMaxDelay = null;
	@SerializedName("musicReplace")
	public Boolean musicReplace = null;

}
