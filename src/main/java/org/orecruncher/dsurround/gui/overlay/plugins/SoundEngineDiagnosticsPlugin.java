// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/plugins/SoundEngineDiagnosticsPlugin.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay.plugins;

import net.minecraft.client.Minecraft;
import net.minecraft.util.SoundCategory;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.gui.ColorPalette;

public final class SoundEngineDiagnosticsPlugin implements IDiagnosticPlugin {

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        // Check the sound source volume settings because they can disable sounds
        var settings = Minecraft.getMinecraft().gameSettings;
        for (var category : SoundCategory.values()) {
            if (Float.compare(settings.getSoundLevel(category), 0F) == 0)
                event.add(CollectDiagnosticsEvent.Section.Sounds, category.name() + " is OFF", ColorPalette.RED);
        }
        // And the mod's category volumes, which multiply them
        for (var category : VolumeCategory.values()) {
            if (category.percent() == 0)
                event.add(CollectDiagnosticsEvent.Section.Sounds, category.getName() + " volume is OFF", ColorPalette.RED);
        }

        SoundEngine.instance().diagnostics(event);
    }
}
