// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/RecordDuckingHandler.java @ eb1c0a3480

package org.orecruncher.dsurround.processing;

import java.lang.reflect.Field;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.sound.RecordDucking;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;

/**
 * Lowers the mod's sounds while a jukebox plays a record nearby (see {@link RecordDucking}). Each tick it finds the
 * nearest record still playing, from the records the game keeps by jukebox ({@code RenderGlobal.mapSoundPositions},
 * 26.x's {@code playingJukeboxSongs}), and moves the ducking toward what that record's distance calls for. The game
 * works a playing sound's volume out again only for ticking sounds, and the mod's loops don't tick, so while the
 * ducking moves the volumes of every category but Master and Records are set again ({@link #refreshVolumes()}).
 */
public class RecordDuckingHandler extends EffectHandlerBase {

    @Nullable
    private static Field records;
    private static boolean failed;

    public RecordDuckingHandler() {
        super("Record Ducking");
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final double nearest = ModOptions.soundOptions.recordDucking < 100 ? nearestRecord(player) : -1D;
        // As loud as the Records slider plays it: a record turned down ducks less, one turned off not at all
        final float recordsVolume = Minecraft.getMinecraft().gameSettings.getSoundLevel(SoundCategory.RECORDS);
        if (RecordDucking.tick(nearest, recordsVolume))
            refreshVolumes();
    }

    /**
     * Has the sound manager work out the volume of every playing sound that can duck again (through
     * {@code SoundEngine.getClampedVolume}), as the category sliders do when they move
     */
    public static void refreshVolumes() {
        final Minecraft mc = Minecraft.getMinecraft();
        for (final SoundCategory category : SoundCategory.values())
            if (category != SoundCategory.MASTER && category != SoundCategory.RECORDS)
                SoundEngine.instance().getSoundManager().setVolume(category, mc.gameSettings.getSoundLevel(category));
    }

    /**
     * The distance to the nearest jukebox whose record is still playing, or -1 for none
     */
    private static double nearestRecord(@Nonnull final EntityPlayer player) {
        final Map<BlockPos, ISound> playing = records();
        if (playing == null || playing.isEmpty())
            return -1D;
        final SoundEngine engine = SoundEngine.instance();
        final double eyeX = player.posX, eyeY = player.posY + player.getEyeHeight(), eyeZ = player.posZ;
        double nearestSq = Double.MAX_VALUE;
        for (final Map.Entry<BlockPos, ISound> entry : playing.entrySet()) {
            if (!engine.isPlaying(entry.getValue()))
                continue;
            final BlockPos pos = entry.getKey();
            final double dx = pos.getX() + 0.5D - eyeX, dy = pos.getY() + 0.5D - eyeY, dz = pos.getZ() + 0.5D - eyeZ;
            final double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq < nearestSq)
                nearestSq = distanceSq;
        }
        return nearestSq == Double.MAX_VALUE ? -1D : Math.sqrt(nearestSq);
    }

    /**
     * The records the jukeboxes are playing, by the jukebox's position, or null if they can't be read (logged once,
     * the ducking then off)
     */
    @Nullable
    @SuppressWarnings("unchecked")
    private static Map<BlockPos, ISound> records() {
        if (failed)
            return null;
        try {
            if (records == null)
                records = ReflectionHelper.findField(RenderGlobal.class, "mapSoundPositions", "field_147593_P");
            return (Map<BlockPos, ISound>) records.get(Minecraft.getMinecraft().renderGlobal);
        } catch (final Throwable t) {
            failed = true;
            final String message = "Unable to read the records playing; record ducking is off";
            ModBase.log().error(message, t);
            FailSafes.turnedOff(message + ": " + t);
            return null;
        }
    }

    @Override
    public void onConnect() {
        RecordDucking.reset();
    }

    @Override
    public void onDisconnect() {
        RecordDucking.reset();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final float amount = RecordDucking.amount();
        if (amount <= 0F)
            return;
        final double distance = RecordDucking.recordDistance();
        final String where = distance < 0D ? "no record" : String.format("record %.0f blocks", distance);
        event.add(CollectDiagnosticsEvent.Section.Sounds, String.format("Record ducking: %.0f%% (%s)", amount * 100F, where));
    }
}
