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
package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;

import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class PlayerVariables extends Variables {

	public PlayerVariables() {
		super("player");
		bool("player.isHurt", () -> EnvironState.isPlayerHurt());
		// The 26.x line's: in creative mode (the game music's creative choice asks it)
		bool("player.isCreative", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.isCreative();
		});
		bool("player.isHungry", () -> EnvironState.isPlayerHungry());
		bool("player.isBurning", () -> EnvironState.isPlayerBurning());
		bool("player.isSuffocating", () -> EnvironState.isPlayerSuffocating());
		bool("player.isFlying", () -> EnvironState.isPlayerFlying());
		bool("player.isSprinting", () -> EnvironState.isPlayerSprinting());
		bool("player.isInLava", () -> EnvironState.isPlayerInLava());
		bool("player.isInvisible", () -> EnvironState.isPlayerInvisible());
		bool("player.isBlind", () -> EnvironState.isPlayerBlind());
		bool("player.isInWater", () -> EnvironState.isPlayerInWater());
		bool("player.isMoving", () -> EnvironState.isPlayerMoving());
		bool("player.isInside", () -> EnvironState.isPlayerInside());
		bool("player.isUnderground", () -> EnvironState.isPlayerUnderground());
		bool("player.isInSpace", () -> EnvironState.isPlayerInSpace());
		bool("player.isInClouds", () -> EnvironState.isPlayerInClouds());
		string("player.temperature", () -> EnvironState.getPlayerTemperature().getValue());
		bool("player.inVillage", () -> EnvironState.inVillage());
		number("player.X", () -> (float) EnvironState.getPlayerPosition().getX());
		number("player.Y", () -> (float) EnvironState.getPlayerPosition().getY());
		number("player.Z", () -> (float) EnvironState.getPlayerPosition().getZ());
		number("player.lightLevel", () -> (float) EnvironState.getLightLevel());

		bool("player.isDead", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.isDead;
		});
		bool("player.isWet", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.isWet();
		});
		bool("player.isUnderwater", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.isInsideOfMaterial(Material.WATER);
		});
		bool("player.isRiding", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.isRiding();
		});
		bool("player.isOnGround", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.onGround;
		});
		number("player.health", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null ? player.getHealth() : Integer.MAX_VALUE;
		});
		number("player.maxHealth", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null ? player.getMaxHealth() : Integer.MAX_VALUE;
		});
		number("player.luck", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null ? player.getLuck() : 0;
		});
		number("player.food.saturation", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null ? player.getFoodStats().getSaturationLevel() : 0;
		});
		number("player.food.level", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null ? (float) player.getFoodStats().getFoodLevel() : 0;
		});

		bool("player.canRainOn", () -> {
			final World world = EnvironState.getWorld();
			if (world != null) {
				final BlockPos pos = EnvironState.getPlayerPosition().add(0, 2, 0);
				return world.canBlockSeeSky(pos) && !(world.getTopSolidOrLiquidBlock(pos).getY() > pos.getY());
			}
			return false;
		});
		bool("player.canSeeSky", () -> {
			final World world = EnvironState.getWorld();
			if (world != null) {
				final BlockPos pos = EnvironState.getPlayerPosition().add(0, 2, 0);
				return world.canBlockSeeSky(pos);
			}
			return false;
		});
		bool("player.inBoat", () -> {
			final EntityPlayer player = EnvironState.getPlayer();
			return player != null && player.getRidingEntity() instanceof EntityBoat;
		});
	}
}
