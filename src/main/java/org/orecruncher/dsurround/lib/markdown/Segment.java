// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/Segment.java @ 592a40e649

package org.orecruncher.dsurround.lib.markdown;

import java.util.Objects;

/**
 * A run of text that all has the same {@link Style}. The parser's output is a flat list of these, in reading order.
 * A class, as the 26.x line's record can't be here.
 */
final class Segment {

    private final String text;
    private final Style style;

    Segment(String text, Style style) {
        this.text = text;
        this.style = style;
    }

    String text() {
        return this.text;
    }

    Style style() {
        return this.style;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Segment))
            return false;
        var other = (Segment) o;
        return this.text.equals(other.text) && this.style.equals(other.style);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.text, this.style);
    }

    @Override
    public String toString() {
        return "Segment[text=" + this.text + ", style=" + this.style + "]";
    }
}
