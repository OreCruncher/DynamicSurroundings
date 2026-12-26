// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.event;

import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The light changed somewhere in a section (16 blocks each way) of the player's world, as the 26.x line's light event
 * tells: posted once a client tick for each section any block's light changed in since the last (WorldEventDetector
 * gathers them from the world's notifyLightSet, which comes a block at a time, hundreds for a torch).
 */
@SideOnly(Side.CLIENT)
public class SectionLightEvent extends Event {

	public final int sectionX;
	public final int sectionY;
	public final int sectionZ;

	public SectionLightEvent(final int sectionX, final int sectionY, final int sectionZ) {
		this.sectionX = sectionX;
		this.sectionY = sectionY;
		this.sectionZ = sectionZ;
	}
}
