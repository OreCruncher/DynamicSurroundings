// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/plugins/RuntimeDiagnosticsPlugin.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay.plugins;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.lib.music.DSurroundMusicTicker;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.scripting.Script;

import java.util.List;

/**
 * The game's date, the environment as the configs' scripts see it, and the scripts that fail. The scripts are this
 * line's own, in the classic dialect the configs are written in.
 */
public class RuntimeDiagnosticsPlugin implements IDiagnosticPlugin {

    @Lifetime(Lifetime.Scope.GAME)
    private static final List<String> SCRIPT_TEXT = ImmutableList.of(
            "'Dim: ' + dim.id + '/' + dim.name",
            "'Biome: ' + biome.name + ' (' + biome.id + '); Temp ' + biome.temperature + '/' + biome.temperatureValue + ' rainfall: ' + biome.rainfall + ' traits: ' + biome.traits",
            "'Weather: ' + IF(weather.isRaining,'rainfall: ' + weather.rainfall,'not raining') + IF(weather.isThundering,' thundering','') + ' Temp: ' + weather.temperature + '/' + weather.temperatureValue + ' ice: ' + IF(weather.canWaterFreeze, 'true', 'false') + ' ' + IF(weather.temperatureValue < 0.2, '(breath)', '')",
            "'Season: ' + season.season + IF(diurnal.isNight,' night',' day') + IF(player.isInside,' inside',' outside') + ' celestialAngle: ' + diurnal.celestialAngle",
            "'Player: Temp ' + player.temperature + '; health ' + player.health + '/' + player.maxHealth + '; food ' + player.food.level + '; saturation ' + player.food.saturation + IF(player.isHurt,' isHurt','') + IF(player.isHungry,' isHungry','') + ' pos: (' + player.X + ',' + player.Y + ',' + player.Z + ') light: ' + player.lightLevel",
            "'Village: ' + player.inVillage"
    );

    // Compiled once: each tick's compiling cost more than the rest of the overlay's lines together
    @Lifetime(Lifetime.Scope.GAME)
    private static final List<Script> SCRIPTS = SCRIPT_TEXT.stream().map(Script::new).collect(ImmutableList.toImmutableList());

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        var mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null)
            return;

        event.add(CollectDiagnosticsEvent.Section.Header, "Minecraft Date: " + EnvironState.getClock().toString());
        // As the 26.x line's, with where the seasons come from
        var seasons = CapabilitySeasonInfo.getCapability(mc.world);
        event.add(CollectDiagnosticsEvent.Section.Header,
                "Season: " + seasons.getSeasonString() + " (" + seasons.getProviderName() + ")");

        event.add(CollectDiagnosticsEvent.Section.Systems, "Particle Manager: " + mc.effectRenderer.getStatistics());
        // What the mod's music manager is playing and how long until the next song, where it is the game's
        DSurroundMusicTicker.current().ifPresent(m -> event.add(CollectDiagnosticsEvent.Section.Systems, m.getDiagnosticText()));

        var engine = ExpressionEngine.instance();
        for (var script : SCRIPTS)
            event.add(CollectDiagnosticsEvent.Section.Environment, engine.evalAsString(script));
        for (var script : engine.getNaughtyList())
            event.add(CollectDiagnosticsEvent.Section.Environment, "BAD SCRIPT: " + script, ColorPalette.RED);

        event.add(CollectDiagnosticsEvent.Section.Survey, EnvironState.getBattleScanner().toString());
    }
}
