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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/data/SoundMappingConfigRule.java @ 4924dfd187

package org.orecruncher.dsurround.registry.config;

import com.google.gson.annotations.SerializedName;

/**
 * A sound the game plays (soundEvent) that is played as another (sound) instead, as the 26.x line's sound mappings.
 * 26.x's rules pick a sound by the block under the sound, which is for its footsteps; 1.12.2's footsteps are acoustics,
 * so a mapping here is one sound. A later config file's mapping for the same event takes its place, and an empty
 * sound takes the mapping away.
 */
public final class SoundMappingConfig {

	@SerializedName("soundEvent")
	public String soundEvent = null;

	@SerializedName("sound")
	public String sound = null;

}
