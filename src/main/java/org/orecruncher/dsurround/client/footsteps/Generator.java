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

package org.orecruncher.dsurround.client.footsteps;

import java.util.Random;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.footsteps.accents.FootstepAccents;
import org.orecruncher.dsurround.client.fx.ParticleCollections;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.acoustics.AcousticRegistry;
import org.orecruncher.dsurround.registry.acoustics.ConfigOptions;
import org.orecruncher.dsurround.registry.acoustics.EventType;
import org.orecruncher.dsurround.registry.acoustics.IAcoustic;
import org.orecruncher.dsurround.registry.footstep.BlockMap;
import org.orecruncher.dsurround.registry.footstep.FootprintStyle;
import org.orecruncher.dsurround.registry.footstep.Substrate;
import org.orecruncher.dsurround.registry.footstep.Variator;
import org.orecruncher.lib.TimeUtils;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.compat.EntityLivingBaseUtil;
import org.orecruncher.lib.compat.EntityUtil;
import org.orecruncher.lib.math.MathStuff;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class Generator {

	public static final double PROBE_DEPTH = 1F / 16F;

	protected static final Random RANDOM = XorShiftRandom.current();
	protected static final int BRUSH_INTERVAL = 100;

	protected static final Consumer<Footprint> GENERATE_PRINT = print -> {
		final Vec3d loc = print.getStepLocation();
		final World world = print.getEntity().getEntityWorld();
		ParticleCollections.addFootprint(print.getStyle(), world, loc, print.getRotation(), print.getScale(),
				print.isRightFoot());
	};

	protected final Variator VAR;
	protected final BlockMap blockMap;

	protected float dmwBase;
	protected float dwmYChange;
	protected double yPosition;

	protected boolean didJump;
	protected boolean isFlying;
	protected float fallDistance;

	protected float lastReference;
	protected boolean isImmobile;
	protected long timeImmobile;

	protected boolean isRightFoot;
	protected boolean isOnLadder;
	protected boolean isInWater;
	protected boolean isSneaking;
	protected boolean isJumping;

	protected double xMovec;
	protected double zMovec;
	protected boolean scalStat;
	protected boolean stepThisFrame;

	protected BlockPos messyPos = BlockPos.ORIGIN;
	protected long brushesTime;

	// We calc our own because of inconsistencies with Minecraft
	protected double distanceWalkedOnStepModified;
	protected int pedometer;

	protected static final ObjectArray<IAcoustic> accents = new ObjectArray<>(4);
	protected final ObjectArray<Footprint> footprints = new ObjectArray<>(4);
	protected final SoundPlayer soundPlayer;

	public Generator(@Nonnull final Variator var) {
		this.VAR = var;
		this.blockMap = RegistryManager.FOOTSTEPS.getBlockMap();
		this.soundPlayer = new SoundPlayer(this.VAR.VOLUME_SCALE);
	}

	public int getPedometer() {
		return this.pedometer;
	}

	public void generateFootsteps(@Nonnull final EntityLivingBase entity) {

		// If an entity is a passenger or is sleeping then no footsteps to process
		if (entity.isRiding() || entity.isPlayerSleeping())
			return;

		// No footstep or print effects for spectators
		if ((entity instanceof EntityPlayer) && ((EntityPlayer) entity).isSpectator())
			return;

		this.soundPlayer.setCategory(entity.getSoundCategory());

		// Clear starting state
		this.didJump = false;
		this.stepThisFrame = false;

		this.isOnLadder = entity.isOnLadder();
		this.isInWater = entity.isInWater();
		this.isSneaking = entity.isSneaking();
		this.isJumping = EntityLivingBaseUtil.isJumping(entity);

		simulateFootsteps(entity);
		simulateAirborne(entity);
		simulateBrushes(entity);

		// Flush the footprints (delayed sounds are the sound handler's to play)
		if (this.footprints.size() > 0) {
			this.footprints.forEach(GENERATE_PRINT);
			this.footprints.clear();
		}

		if (this.stepThisFrame)
			this.pedometer++;

		// Player jump breath
		if (this.didJump && ModOptions.entityEffects.enableJumpSound && this.VAR.PLAY_JUMP && !this.isSneaking) {
			this.soundPlayer.playAcoustic(entity.getPositionVector(), RegistryManager.FOOTSTEPS.JUMP, EventType.JUMP,
					null);
		}

		// The mod's footsteps in place of the game's (the game's muted), or the game's own. A mob with a step sound of
		// its own (a skeleton's bone clinks, a zombie's shuffle) keeps it, the mod's playing under it
		if (ModOptions.soundOptions.enableFootstepSounds && !OwnStepSounds.of(entity.getClass())) {
			EntityUtil.setNextStepDistance(entity, Integer.MAX_VALUE);
		} else {
			final int dist = EntityUtil.getNextStepDistance(entity);
			if (dist == Integer.MAX_VALUE)
				EntityUtil.setNextStepDistance(entity, 0);
		}
	}

	protected boolean stoppedImmobile(float reference) {
		final long current = TimeUtils.currentTimeMillis();
		final float diff = this.lastReference - reference;
		this.lastReference = reference;
		if (!this.isImmobile && diff == 0f) {
			this.timeImmobile = current;
			this.isImmobile = true;
		} else if (this.isImmobile && diff != 0f) {
			this.isImmobile = false;
			return current - this.timeImmobile > this.VAR.IMMOBILE_DURATION;
		}

		return false;
	}

	protected void updateWalkedOnStep(@Nonnull final EntityLivingBase entity) {
		final double dX = entity.posX - entity.prevPosX;
		final double dY = entity.posY - entity.prevPosY;
		final double dZ = entity.posZ - entity.prevPosZ;
		this.distanceWalkedOnStepModified += Math.sqrt(dX * dX + dY * dY + dZ * dZ) * 0.6F;
	}

	protected void simulateFootsteps(@Nonnull final EntityLivingBase entity) {

		updateWalkedOnStep(entity);

		final float distanceReference = (float) this.distanceWalkedOnStepModified;

		if (this.dmwBase > distanceReference) {
			this.dmwBase = 0;
			this.dwmYChange = 0;
		}

		final double movX = entity.motionX;
		final double movZ = entity.motionZ;

		final double scal = movX * this.xMovec + movZ * this.zMovec;
		if (this.scalStat != scal < 0.001f) {
			this.scalStat = !this.scalStat;

			// Only with the feet on the ground: in the air the block under the foot is air, and the resolver's edge
			// fallback found the block beside it, so turning back while flying along a wall scuffed the wall
			// (DynamicSurroundings2 #58)
			if (this.scalStat && this.VAR.PLAY_WANDER && entity.onGround && !hasSpecialStoppingConditions(entity)) {
				playSinglefoot(entity, 0d, EventType.WANDER, this.isRightFoot);
			}
		}

		this.xMovec = movX;
		this.zMovec = movZ;

		if (entity.onGround || this.isInWater || this.isOnLadder) {
			EventType event = null;

			float dwm = distanceReference - this.dmwBase;
			final boolean immobile = stoppedImmobile(distanceReference);
			if (immobile && !this.isOnLadder) {
				dwm = 0;
				this.dmwBase = distanceReference;
			}

			float distance = 0f;

			// As found at the start of the tick: asking again looked up the block, and the mod's ladder hook, twice
			if (this.isOnLadder && !entity.onGround) {
				distance = this.VAR.STRIDE_LADDER;
			} else if (!this.isInWater && MathStuff.abs(this.yPosition - entity.posY) > 0.4d) {
				// This ensures this does not get recorded as landing, but as a
				// step
				if (this.yPosition < entity.posY) { // Going upstairs
					distance = this.VAR.STRIDE_STAIR;
					event = speedDisambiguator(entity, EventType.UP, EventType.UP_RUN);
				} else if (!this.isSneaking) { // Going downstairs
					distance = -1f;
					event = speedDisambiguator(entity, EventType.DOWN, EventType.DOWN_RUN);
				}

				this.dwmYChange = distanceReference;

			} else {
				distance = this.VAR.STRIDE;
			}

			if (event == null) {
				event = speedDisambiguator(entity, EventType.WALK, EventType.RUN);
			}

			distance = reevaluateDistance(event, distance);

			if (dwm > distance) {
				produceStep(entity, event, 0F);
				stepped(entity, event);
				this.dmwBase = distanceReference;
			}
		}

		// This fixes an issue where the value is evaluated
		// while the player is between two steps in the air
		// while descending stairs
		if (entity.onGround) {
			this.yPosition = entity.posY;
		}
	}

	protected void stepped(@Nonnull final EntityLivingBase entity, @Nonnull final EventType event) {
	}

	protected float reevaluateDistance(@Nonnull final EventType event, final float distance) {
		return distance;
	}

	protected void produceStep(@Nonnull final EntityLivingBase entity, @Nonnull final EventType event) {
		produceStep(entity, event, 0d);
	}

	protected void produceStep(@Nonnull final EntityLivingBase entity, @Nullable EventType event,
			final double verticalOffsetAsMinus) {
		if (!playSpecialStoppingConditions(entity)) {
			if (event == null)
				event = speedDisambiguator(entity, EventType.WALK, EventType.RUN);
			playSinglefoot(entity, verticalOffsetAsMinus, event, this.isRightFoot);
			this.isRightFoot = !this.isRightFoot;
		}

		this.stepThisFrame = true;
	}

	protected void simulateAirborne(@Nonnull final EntityLivingBase entity) {
		if ((entity.onGround || this.isOnLadder) == this.isFlying) {
			this.isFlying = !this.isFlying;
			simulateJumpingLanding(entity);
		}

		if (this.isFlying)
			this.fallDistance = entity.fallDistance;
	}

	protected void simulateJumpingLanding(@Nonnull final EntityLivingBase entity) {
		if (hasSpecialStoppingConditions(entity))
			return;

		if (this.isFlying && this.isJumping) {
			if (this.VAR.EVENT_ON_JUMP) {
				// If climbing stairs motion will be negative
				if (entity.motionY > 0) {
					this.didJump = true;
					final double speed = entity.motionX * entity.motionX + entity.motionZ * entity.motionZ;

					if (speed < this.VAR.SPEED_TO_JUMP_AS_MULTIFOOT) {
						// STILL JUMP
						playMultifoot(entity, 0.4d, EventType.JUMP);
					} else {
						// RUNNING JUMP
						playSinglefoot(entity, 0.4d, EventType.JUMP, this.isRightFoot);
					}
				}
			}
		} else if (!this.isFlying && this.fallDistance > 0) {
			if (this.fallDistance > this.VAR.LAND_HARD_DISTANCE_MIN) {
				playMultifoot(entity, 0d, EventType.LAND);
			} else if (!this.stepThisFrame && !this.isSneaking) {
				playSinglefoot(entity, 0d, speedDisambiguator(entity, EventType.CLIMB, EventType.CLIMB_RUN),
						this.isRightFoot);
				this.isRightFoot = !this.isRightFoot;
			}
		}
	}

	protected EventType speedDisambiguator(@Nonnull final EntityLivingBase entity, @Nonnull final EventType walk,
			@Nonnull final EventType run) {
		final double velocity = entity.motionX * entity.motionX + entity.motionZ * entity.motionZ;
		return velocity > this.VAR.SPEED_TO_RUN ? run : walk;
	}

	protected void simulateBrushes(@Nonnull final EntityLivingBase entity) {
		final long current = TimeUtils.currentTimeMillis();
		if (current >= this.brushesTime) {
			this.brushesTime = current + BRUSH_INTERVAL;
			if (proceedWithStep() && (entity.motionX != 0d || entity.motionZ != 0d)) {
				final int yy = MathStuff
						.floor(entity.posY - PROBE_DEPTH - entity.getYOffset() - (entity.onGround ? 0d : 0.25d));
				final BlockPos pos = new BlockPos(entity.posX, yy, entity.posZ);
				if (!this.messyPos.equals(pos)) {
					this.messyPos = pos;
					final Association assos = findAssociationMessyFoliage(entity, pos);
					if (assos != null)
						playAssociation(assos, EventType.WALK);
				}
			}
		}
	}

	protected boolean proceedWithStep() {
		return !this.isSneaking;
	}

	protected void playSinglefoot(@Nonnull final EntityLivingBase entity, final double verticalOffsetAsMinus,
			@Nonnull final EventType eventType, final boolean foot) {
		if (proceedWithStep()) {
			final Association assos = findAssociation(entity, verticalOffsetAsMinus, foot);
			playAssociation(assos, eventType);
		}
	}

	protected void playMultifoot(@Nonnull final EntityLivingBase entity, final double verticalOffsetAsMinus,
			final EventType eventType) {

		if (proceedWithStep()) {
			// STILL JUMP
			final Association leftFoot = findAssociation(entity, verticalOffsetAsMinus, false);
			final Association rightFoot = findAssociation(entity, verticalOffsetAsMinus, true);
			playAssociation(leftFoot, eventType);
			playAssociation(rightFoot, eventType);
		}
	}

	/**
	 * Play an association.
	 */
	protected void playAssociation(@Nullable final Association assos, @Nonnull final EventType eventType) {
		if (assos != null && !assos.isNotEmitter() && playsFootsteps()) {
			this.soundPlayer.playAcoustic(assos, eventType);
		}
	}

	/**
	 * Whether the mod's footsteps are heard: on, and not turned all the way down (then not worked out at all)
	 */
	protected static boolean playsFootsteps() {
		return ModOptions.soundOptions.enableFootstepSounds && VolumeCategory.FOOTSTEPS.percent() > 0;
	}

	protected boolean shouldProducePrint(@Nonnull final EntityLivingBase entity) {
		return ModOptions.entityEffects.enableFootprints && this.VAR.HAS_FOOTPRINT
				&& (entity.onGround || !(this.isJumping || entity.isAirBorne))
				&& !entity.isInvisibleToPlayer(EnvironState.getPlayer());
	}

	/**
	 * Find an association for an entities particular foot. This will fetch the
	 * player angle and use it as a basis to find out what block is below their feet
	 * (or which block is likely to be below their feet if the player is walking on
	 * the edge of a block when walking over non-emitting blocks like air or water).
	 */
	@Nullable
	protected Association findAssociation(@Nonnull final EntityLivingBase entity,
			final double verticalOffsetAsMinus, final boolean isRightFoot) {

		final float rotDegrees = MathStuff.wrapDegrees(entity.rotationYaw);
		final double rot = MathStuff.toRadians(rotDegrees);
		final float feetDistanceToCenter = isRightFoot ? -this.VAR.DISTANCE_TO_CENTER : this.VAR.DISTANCE_TO_CENTER;

		final double xx = entity.posX + MathStuff.cos(rot) * feetDistanceToCenter;
		final double zz = entity.posZ + MathStuff.sin(rot) * feetDistanceToCenter;
		final double minY = entity.getEntityBoundingBox().minY;
		final FootStrikeLocation loc = new FootStrikeLocation(entity, xx, minY - PROBE_DEPTH - verticalOffsetAsMinus,
				zz);

		final AcousticResolver resolver = new AcousticResolver(ClientChunkCache.instance(), this.blockMap, loc,
				this.VAR.DISTANCE_TO_CENTER);

		final Association result = addSoundOverlay(entity, resolver.findAssociationForEvent());

		// It is possible that the association has no position, so it
		// needs to be checked.
		if (result != null && result.hasStrikeLocation() && shouldProducePrint(entity)) {
			final Vec3d printPos = result.getStrikeLocation().footprintPosition();
			if (printPos != null) {
				FootprintStyle style = this.VAR.FOOTPRINT_STYLE;
				if (entity instanceof EntityPlayer) {
					style = ModOptions.entityEffects.footprintStyle;
				}
				final Footprint print = Footprint.produce(style, entity, printPos, rotDegrees, this.VAR.FOOTPRINT_SCALE,
						isRightFoot);
				this.footprints.add(print);
			}
		}
		return result;
	}

	/**
	 * Play special sounds that must stop the usual footstep figuring things out
	 * process.
	 */
	protected boolean playSpecialStoppingConditions(@Nonnull final EntityLivingBase entity) {
		if (entity.isInWater()) {
			if (proceedWithStep() && playsFootsteps()) {
				final float volume = (float) MathStuff.sqrt(entity.motionX * entity.motionX
						+ entity.motionY * entity.motionY + entity.motionZ * entity.motionZ) * 1.25F;
				final ConfigOptions options = new ConfigOptions();
				options.setGlidingVolume(volume > 1 ? 1 : volume);
				// material water, see EntityLivingBase line 286
				this.soundPlayer.playAcoustic(entity.getPositionVector(), RegistryManager.FOOTSTEPS.SWIM,
						entity.isInsideOfMaterial(Material.WATER) ? EventType.SWIM : EventType.WALK, options);
			}
			return true;
		}

		return false;
	}

	/**
	 * Tells if footsteps can be played.
	 */
	protected boolean hasSpecialStoppingConditions(@Nonnull final EntityLivingBase entity) {
		return entity.isInWater();
	}

	@Nullable
	protected Association findAssociationMessyFoliage(@Nonnull final EntityLivingBase entity,
			@Nonnull final BlockPos pos) {
		Association result = null;
		final BlockPos up = pos.up();
		final IBlockState above = ClientChunkCache.instance().getBlockState(up);

		if (above != Blocks.AIR.getDefaultState()) {
			IAcoustic[] acoustics = this.blockMap.getBlockAcoustics(above, Substrate.MESSY);
			if (acoustics == AcousticRegistry.MESSY_GROUND) {
				acoustics = this.blockMap.getBlockAcoustics(above, Substrate.FOLIAGE);
				if (acoustics != AcousticRegistry.NOT_EMITTER) {
					result = new Association(entity, acoustics);
				}

			}
		}
		return result;
	}

	/**
	 * Adds additional sound overlays to the acoustic based on other environment
	 * aspects, such as armor being worn.
	 */
	@Nullable
	protected Association addSoundOverlay(@Nonnull final EntityLivingBase entity, @Nullable Association assoc) {
		// Don't apply overlays if the entity is not on the ground
		if (entity.onGround) {
			accents.clear();
			final BlockPos pos = assoc != null ? assoc.getStepPos() : null;
			FootstepAccents.provide(entity, pos, accents);
			if (accents.size() > 0) {
				if (assoc == null)
					assoc = new Association(entity, accents.toArray(new IAcoustic[0]));
				else
					assoc.add(accents);
			}
		}

		return assoc;
	}

	@Override
	public String toString() {
		final StringBuilder builder = new StringBuilder();
		builder.append("didJump: ").append(this.didJump).append(' ');
		builder.append("onLadder: ").append(this.isOnLadder).append(' ');
		builder.append("flying: ").append(this.isFlying).append(' ');
		builder.append("immobile: ").append(this.isImmobile).append(' ');
		builder.append("steps: ").append(this.pedometer);
		return builder.toString();
	}

}