// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/FixedFilter.java @ 5dcd48874d

package org.orecruncher.dsurround.runtime.audio;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * A filter set on a sound once, as it starts, and left as it is: the tone of what the sound is heard through or comes
 * from (rain on metal, soft ground), not the acoustics of where it plays, which enhanced sound processing works out as
 * a sound goes on. OpenAL's filters only take away: a low-pass cuts the treble (above about 5 kHz in OpenAL Soft), a
 * high-pass the bass (below about 250 Hz), a band-pass both. Gains are 0 to 1, 1 changing nothing.
 * <p>
 * 26.x's record, as a class: Java 8 has no records.
 */
public final class FixedFilter {

    public enum Type {
        LOW_PASS,
        HIGH_PASS,
        BAND_PASS
    }

    private final Type type;
    private final float gainLF;
    private final float gainHF;

    /**
     * @param type   which filter
     * @param gainLF what is left of the bass, for a high-pass or band-pass
     * @param gainHF what is left of the treble, for a low-pass or band-pass
     */
    public FixedFilter(Type type, float gainLF, float gainHF) {
        if (!(gainLF >= 0F && gainLF <= 1F) || !(gainHF >= 0F && gainHF <= 1F))
            throw new IllegalArgumentException("filter gains are 0 to 1: " + gainLF + ", " + gainHF);
        this.type = Objects.requireNonNull(type);
        this.gainLF = gainLF;
        this.gainHF = gainHF;
    }

    /**
     * Cuts the treble to this share
     */
    public static FixedFilter lowPass(float gainHF) {
        return new FixedFilter(Type.LOW_PASS, 1F, gainHF);
    }

    /**
     * Cuts the bass to this share
     */
    public static FixedFilter highPass(float gainLF) {
        return new FixedFilter(Type.HIGH_PASS, gainLF, 1F);
    }

    /**
     * Cuts the bass and the treble to these shares
     */
    public static FixedFilter bandPass(float gainLF, float gainHF) {
        return new FixedFilter(Type.BAND_PASS, gainLF, gainHF);
    }

    public Type type() {
        return this.type;
    }

    public float gainLF() {
        return this.gainLF;
    }

    public float gainHF() {
        return this.gainHF;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof FixedFilter))
            return false;
        FixedFilter other = (FixedFilter) o;
        return this.type == other.type && Float.compare(this.gainLF, other.gainLF) == 0
                && Float.compare(this.gainHF, other.gainHF) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.type, this.gainLF, this.gainHF);
    }

    @Override
    public String toString() {
        return "FixedFilter[type=" + this.type + ", gainLF=" + this.gainLF + ", gainHF=" + this.gainHF + "]";
    }

    /**
     * A sound that carries a filter of its own, set as it starts (see {@link EnhancedSoundProcessor}). It gets nothing
     * else from enhanced sound processing: no reverb, no occlusion. Null for none, and the sound plays as it is.
     */
    public interface Carrier {
        @Nullable
        FixedFilter fixedFilter();
    }
}
