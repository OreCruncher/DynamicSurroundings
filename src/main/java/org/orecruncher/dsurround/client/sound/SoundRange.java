// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/SoundRange.java @ eb1c0a3480
// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/SoundInstanceHandler.java @ eb1c0a3480
// 26.x package: not followed (this line's sound classes are in client/sound)

package org.orecruncher.dsurround.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModOptions;

import javax.annotation.Nonnull;

/**
 * How far a sound carries, as the game works it out. The game plays a sound however far away it is: its channel's
 * gain falls linearly to nothing at {@link #audibleRange}, so beyond that it plays silently, and is heard if the
 * listener or the sound comes closer while it lasts. 1.12.2's sounds have no attenuation distance of their own: the
 * game's is 16 blocks for every one ({@code SoundManager.playSound}).
 * <p>
 * With {@code soundSystem.enableSoundPruning} a sound that is over before it could be heard and is out of range isn't
 * played ({@link #prune}, from {@code MixinSoundManager}), as the 26.x line's {@code MixinSoundEngine} does: it took a
 * channel and the sound system's time for nothing. One the mod holds back for a few ticks first (a drip's landing,
 * {@code SoundEffectHandler.playSound(sound, ticks)}) is looked at before it waits ({@link #pruneBeforeWaiting}): the
 * drips under a pool 85 blocks up kept some 830 waiting at once, each played silently when its time came.
 */
@SideOnly(Side.CLIENT)
public final class SoundRange {

    /**
     * The game's attenuation distance, in blocks, for every sound
     */
    public static final int ATTENUATION_DISTANCE = 16;
    // More, as the listener may move into hearing range before the sound ends
    static final int PAD = 4;
    // How far a walking player closes on a sound each tick it waits (4.3 blocks a second)
    static final double WALK_PER_TICK = 0.22D;

    private static long pruned;

    private SoundRange() {
    }

    /**
     * The distance at which a sound fades to nothing: the attenuation distance, carried further by a volume above 1
     * (the game's own sum in SoundManager.playSound)
     */
    public static float audibleRange(float volume) {
        return Math.max(volume, 1F) * ATTENUATION_DISTANCE;
    }

    /**
     * Whether a sound lasts: one that does may become audible while it plays, as it loops (biome loops, the rain), it
     * ticks (and may move closer, as a minecart does), or it is streamed (music discs, long recordings)
     */
    public static boolean lasts(@Nonnull ISound sound) {
        if (sound.canRepeat() || sound instanceof ITickableSound)
            return true;
        Sound resolved = sound.getSound();
        return resolved != null && resolved.isStreaming();
    }

    /**
     * The square of the distance a sound can be heard within, plus a pad; infinite when distance isn't a factor or
     * can't be told. The sound has to be resolved ({@code createAccessor}), its volume coming from its recording.
     */
    public static double hearingRangeSq(@Nonnull ISound sound, double pad) {
        // Not limited if distance is not a factor, or weather related (thunder, lightning strikes)
        if (sound.getAttenuationType() == ISound.AttenuationType.NONE || sound.getCategory() == SoundCategory.WEATHER)
            return Double.POSITIVE_INFINITY;
        // Not resolved, or missing (the game warns of it): no range to check against, so let it through
        Sound resolved = sound.getSound();
        if (resolved == null || resolved == SoundHandler.MISSING_SOUND)
            return Double.POSITIVE_INFINITY;
        double range = audibleRange(sound.getVolume()) + pad;
        return range * range;
    }

    /**
     * Whether a sound is within the distance it can be heard at, plus a pad, from a listener
     */
    public static boolean inRange(double x, double y, double z, @Nonnull ISound sound, double pad) {
        float sx = sound.getXPosF(), sy = sound.getYPosF(), sz = sound.getZPosF();
        // If for some reason the sound is at the origin let it through: some mods submit sounds attached to a
        // location, but do not set the location until they start ticking
        if (sx == 0 && sy == 0 && sz == 0)
            return true;
        double dx = sx - x, dy = sy - y, dz = sz - z;
        return dx * dx + dy * dy + dz * dz < hearingRangeSq(sound, pad);
    }

    /**
     * Whether the game is to leave a resolved sound unplayed: pruning is on, the sound is over before it could be heard,
     * and it is out of the listener's range
     */
    public static boolean prune(@Nonnull ISound sound) {
        if (!ModOptions.soundSystem.enableSoundPruning || lasts(sound))
            return false;
        if (outOfRange(sound, PAD)) {
            pruned++;
            return true;
        }
        return false;
    }

    /**
     * Whether a sound about to wait the ticks given before it plays is to be dropped now: as {@link #prune}, with a
     * pad as far as a walking player gets in that time. Resolves the sound (the game resolves it again as it plays).
     */
    public static boolean pruneBeforeWaiting(@Nonnull ISound sound, int ticks) {
        if (!ModOptions.soundSystem.enableSoundPruning)
            return false;
        if (sound.getSound() == null)
            sound.createAccessor(Minecraft.getMinecraft().getSoundHandler());
        if (lasts(sound))
            return false;
        if (outOfRange(sound, PAD + ticks * WALK_PER_TICK)) {
            pruned++;
            return true;
        }
        return false;
    }

    /**
     * How many sounds were left unplayed since the game started, for the diagnostics overlay
     */
    public static long prunedCount() {
        return pruned;
    }

    private static boolean outOfRange(@Nonnull ISound sound, double pad) {
        // The game's listener: the camera's entity at its eyes (SoundManager.setListener)
        Entity listener = Minecraft.getMinecraft().getRenderViewEntity();
        if (listener == null)
            return false;
        return !inRange(listener.posX, listener.posY + listener.getEyeHeight(), listener.posZ, sound, pad);
    }
}
