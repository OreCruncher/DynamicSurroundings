// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/Style.java @ 4924dfd187

package org.orecruncher.dsurround.lib.markdown;

import java.util.Objects;

/**
 * The formatting of one run of text. Immutable, so two styles with the same values are equal and can be compared
 * with {@link #equals(Object)}.
 * <p>
 * The color is an RGB value, or null to inherit. The boolean flags are {@code null} when "off", never
 * {@code false}, so an unset flag is simply absent from the output and inherits from its parent.
 * <p>
 * {@code linkTitle} is the title written after a link's URL ({@code [text](url "title")}), used as its hover text;
 * null if there is none, in which case {@link Run} builds the hover text from the URL and the options.
 * A class, as the 26.x line's record can't be here, and without its font: 1.12.2 has one font.
 */
final class Style {

    static final Style EMPTY = new Style(null, null, null, null, null, null, null);

    private final Integer color;
    private final Boolean bold;
    private final Boolean italic;
    private final Boolean underline;
    private final Boolean strikethrough;
    private final String clickEventUrl;
    private final String linkTitle;

    Style(Integer color, Boolean bold, Boolean italic, Boolean underline, Boolean strikethrough, String clickEventUrl,
            String linkTitle) {
        this.color = color;
        this.bold = bold;
        this.italic = italic;
        this.underline = underline;
        this.strikethrough = strikethrough;
        this.clickEventUrl = clickEventUrl;
        this.linkTitle = linkTitle;
    }

    Integer color() {
        return this.color;
    }

    Boolean bold() {
        return this.bold;
    }

    Boolean italic() {
        return this.italic;
    }

    Boolean underline() {
        return this.underline;
    }

    Boolean strikethrough() {
        return this.strikethrough;
    }

    String clickEventUrl() {
        return this.clickEventUrl;
    }

    String linkTitle() {
        return this.linkTitle;
    }

    Style withColor(Integer color) {
        return new Style(color, this.bold, this.italic, this.underline, this.strikethrough, this.clickEventUrl,
                this.linkTitle);
    }

    Style withItalic(Boolean italic) {
        return new Style(this.color, this.bold, italic, this.underline, this.strikethrough, this.clickEventUrl,
                this.linkTitle);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Style))
            return false;
        var other = (Style) o;
        return Objects.equals(this.color, other.color) && Objects.equals(this.bold, other.bold)
                && Objects.equals(this.italic, other.italic) && Objects.equals(this.underline, other.underline)
                && Objects.equals(this.strikethrough, other.strikethrough)
                && Objects.equals(this.clickEventUrl, other.clickEventUrl) && Objects.equals(this.linkTitle, other.linkTitle);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.color, this.bold, this.italic, this.underline, this.strikethrough, this.clickEventUrl,
                this.linkTitle);
    }

    @Override
    public String toString() {
        return "Style[color=" + (this.color == null ? "null" : String.format("#%06X", this.color)) + ", bold=" + this.bold
                + ", italic=" + this.italic + ", underline=" + this.underline + ", strikethrough=" + this.strikethrough
                + ", clickEventUrl=" + this.clickEventUrl + ", linkTitle=" + this.linkTitle + "]";
    }
}
