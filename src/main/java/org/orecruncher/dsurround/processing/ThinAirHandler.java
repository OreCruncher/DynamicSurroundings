// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.sound.ThinAir;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;

/**
 * Works out each tick how much Galacticraft's thin air quiets sounds where the player is (see {@link ThinAir}), as its
 * own sound handler does ({@code EventHandlerGC.onSoundPlayed}): in one of its dimensions, with no frequency module
 * worn and the player out of breathable air, sounds play at their volume over the dimension's reduction. Galacticraft
 * is read through reflection, so nothing is needed of it to build; if it can't be read the quieting is off (logged
 * once). The game works a playing loop's volume out again only when asked, so while the gain moves the category
 * volumes are set again, as for record ducking.
 */
public class ThinAirHandler extends EffectHandlerBase {

    private static final String PROVIDER = "micdoodle8.mods.galacticraft.api.world.IGalacticraftWorldProvider";
    private static final String CLIENT_PROXY = "micdoodle8.mods.galacticraft.core.proxy.ClientProxyCore";
    private static final String PLAYER_UTIL = "micdoodle8.mods.galacticraft.core.util.PlayerUtil";
    private static final String OXYGEN_UTIL = "micdoodle8.mods.galacticraft.core.util.OxygenUtil";

    // Galacticraft's, found on first use
    @Nullable
    private static Galacticraft galacticraft;
    private static boolean failed;

    // The last reduction found, for diagnostics; 1 for none
    private float reduction = 1F;

    public ThinAirHandler() {
        super("Thin Air");
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        this.reduction = reduction(player);
        if (ThinAir.tick(ThinAir.target(this.reduction)))
            RecordDuckingHandler.refreshVolumes();
    }

    /**
     * Galacticraft's reduction where the player is, or 1 where it quiets nothing
     */
    private static float reduction(@Nonnull final EntityPlayer player) {
        if (!ModEnvironment.GalacticraftCore.isLoaded() || player.world == null)
            return 1F;
        final Galacticraft gc = galacticraft();
        if (gc == null)
            return 1F;
        final WorldProvider provider = player.world.provider;
        if (!gc.provider.isInstance(provider))
            return 1F;
        try {
            if (gc.wearsFrequencyModule(player) || gc.breathable(player))
                return 1F;
            return (Float) gc.reduction.invoke(provider);
        } catch (final Throwable t) {
            off(t);
            return 1F;
        }
    }

    @Nullable
    private static Galacticraft galacticraft() {
        if (failed)
            return null;
        if (galacticraft == null) {
            try {
                galacticraft = new Galacticraft();
            } catch (final Throwable t) {
                off(t);
            }
        }
        return galacticraft;
    }

    private static void off(@Nonnull final Throwable t) {
        failed = true;
        galacticraft = null;
        final String message = "Unable to read Galacticraft's air and gear; the mod's sounds aren't quieted in its thin air";
        ModBase.log().error(message, t);
        FailSafes.turnedOff(message + ": " + t);
    }

    @Override
    public void onConnect() {
        ThinAir.reset();
    }

    @Override
    public void onDisconnect() {
        ThinAir.reset();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final float gain = ThinAir.gain();
        if (gain >= 1F)
            return;
        event.add(CollectDiagnosticsEvent.Section.Sounds,
                String.format("Thin air: %.0f%% (Galacticraft reduction %.2f)", gain * 100F, this.reduction));
    }

    // What is read of Galacticraft
    private static final class Galacticraft {
        final Class<?> provider;
        final Method reduction;
        final Field playerItemData;
        final Method playerName;
        final Method breathableAir;
        @Nullable
        Method frequencyModule;

        Galacticraft() throws ReflectiveOperationException {
            this.provider = Class.forName(PROVIDER);
            this.reduction = this.provider.getMethod("getSoundVolReductionAmount");
            this.playerItemData = Class.forName(CLIENT_PROXY).getField("playerItemData");
            this.playerName = Class.forName(PLAYER_UTIL).getMethod("getName", EntityPlayer.class);
            this.breathableAir = Class.forName(OXYGEN_UTIL).getMethod("isAABBInBreathableAirBlock", EntityLivingBase.class);
        }

        // Whether the player wears a frequency module: Galacticraft's gear data for them (none yet counts as without)
        boolean wearsFrequencyModule(@Nonnull final EntityPlayer player) throws ReflectiveOperationException {
            final Map<?, ?> gear = (Map<?, ?>) this.playerItemData.get(null);
            final Object data = gear == null ? null : gear.get(this.playerName.invoke(null, player));
            if (data == null)
                return false;
            if (this.frequencyModule == null)
                this.frequencyModule = data.getClass().getMethod("getFrequencyModule");
            return (Integer) this.frequencyModule.invoke(data) != -1;
        }

        boolean breathable(@Nonnull final EntityPlayer player) throws ReflectiveOperationException {
            return (Boolean) this.breathableAir.invoke(null, player);
        }
    }
}
