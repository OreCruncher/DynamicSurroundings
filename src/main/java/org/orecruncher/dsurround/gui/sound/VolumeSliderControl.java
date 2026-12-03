// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/VolumeSliderControl.java @ d3c3c351

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.client.config.GuiSlider;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;

import java.util.function.IntConsumer;

/**
 * Edits a sound's volume scale, 0% (off) to 400%, in whole percent. On Forge's slider, which the 26.x line's
 * SliderControl stands in for.
 */
public class VolumeSliderControl extends GuiSlider {

    public static final int SLIDER_WIDTH = 100;
    private static final int SLIDER_HEIGHT = 20;

    private final IndividualSoundConfigEntry config;
    private final IntConsumer changed;

    /**
     * @param config  the entry the slider writes
     * @param changed told each new volume, so a sound already playing follows the slider
     */
    public VolumeSliderControl(IndividualSoundConfigEntry config, IntConsumer changed) {
        super(0, 0, 0, SLIDER_WIDTH, SLIDER_HEIGHT, "", "", IndividualSoundConfigEntry.MIN_VOLUME,
                IndividualSoundConfigEntry.MAX_VOLUME, config.volumeScale, false, true);
        this.config = config;
        this.changed = changed;
        this.updateMessage();
    }

    /**
     * Moves the slider to the volume and writes it to the entry, as dragging it does.
     */
    public void setVolume(int volume) {
        this.setValue(volume);
        this.updateSlider();
    }

    @Override
    public void updateSlider() {
        super.updateSlider();
        // Forge's constructor calls this before the fields are set
        if (this.config == null)
            return;
        this.updateMessage();
        int percent = this.getValueInt();
        if (percent != this.config.volumeScale) {
            this.config.volumeScale = percent;
            this.changed.accept(percent);
        }
    }

    private void updateMessage() {
        int percent = this.getValueInt();
        this.displayString = percent == 0 ? I18n.format("options.off") : percent + "%";
    }
}
