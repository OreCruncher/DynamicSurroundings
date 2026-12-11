// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/ComponentExporter.java @ 592a40e649

package org.orecruncher.dsurround.lib.markdown;

import javax.annotation.Nullable;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;

/**
 * A run of text with one look, as the parser hands it out: what 1.12.2's font draws in one call. In place of the
 * 26.x line's export into newer Minecraft's text components, which carry any RGB color and click and hover events:
 * 1.12.2's components know only the 16 chat colors, so a run keeps its color as RGB for the font to be given, and
 * its formatting as the font's own codes ({@link #formatting()}). A link's URL is kept only if it can be opened; its
 * hover text is kept either way.
 */
public final class Run {

    private final String text;
    @Nullable
    private final Integer color;
    private final boolean bold;
    private final boolean italic;
    private final boolean underline;
    private final boolean strikethrough;
    @Nullable
    private final String url;
    @Nullable
    private final String hover;

    Run(String text, @Nullable Integer color, boolean bold, boolean italic, boolean underline, boolean strikethrough,
            @Nullable String url, @Nullable String hover) {
        this.text = text;
        this.color = color;
        this.bold = bold;
        this.italic = italic;
        this.underline = underline;
        this.strikethrough = strikethrough;
        this.url = url;
        this.hover = hover;
    }

    /**
     * The runs for a parsed document, in reading order
     *
     * @param translate the hover text for a link without a title, from {@link Options#linkHoverTranslationKey()} and
     *                  the URL (I18n's format in game); null to use {@link Options#linkHoverTemplate()}
     */
    static List<Run> export(List<Segment> segments, Options options,
            @Nullable BiFunction<String, String, String> translate) {
        List<Run> runs = new ArrayList<>(segments.size());
        for (Segment segment : segments) {
            Style s = segment.style();
            String url = null;
            String hover = null;
            if (s.clickEventUrl() != null) {
                // A URL that isn't valid keeps its hover text but can't be clicked
                url = isValidUri(s.clickEventUrl()) ? s.clickEventUrl() : null;
                hover = hoverText(s, options, translate);
            }
            runs.add(new Run(segment.text(), s.color(), s.bold() != null, s.italic() != null, s.underline() != null,
                    s.strikethrough() != null, url, hover));
        }
        return Collections.unmodifiableList(runs);
    }

    private static boolean isValidUri(String url) {
        try {
            new URI(url);
            return true;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * Hover text for a link: its title if it has one. Otherwise, with a translation key and a translator, the URL is
     * passed as the translation argument; without them the URL is substituted into
     * {@link Options#linkHoverTemplate()}. The replacement is literal, so a stray {@code %} in the template is
     * harmless.
     */
    private static String hoverText(Style s, Options options, @Nullable BiFunction<String, String, String> translate) {
        if (s.linkTitle() != null)
            return s.linkTitle();
        String key = options.linkHoverTranslationKey();
        if (translate != null && !key.isEmpty())
            return translate.apply(key, s.clickEventUrl());
        return options.linkHoverTemplate().replace("%s", s.clickEventUrl());
    }

    public String text() {
        return this.text;
    }

    /**
     * The color as RGB, or null for the text's own
     */
    @Nullable
    public Integer color() {
        return this.color;
    }

    public boolean bold() {
        return this.bold;
    }

    public boolean italic() {
        return this.italic;
    }

    public boolean underline() {
        return this.underline;
    }

    public boolean strikethrough() {
        return this.strikethrough;
    }

    /**
     * The URL clicking it opens, or null if it isn't a link or its URL can't be opened
     */
    @Nullable
    public String url() {
        return this.url;
    }

    /**
     * The text shown hovering over it, or null if it isn't a link
     */
    @Nullable
    public String hover() {
        return this.hover;
    }

    /**
     * The font's formatting codes for its look, to go before its text: bold, italic, underline and strikethrough
     * ({@code §l}, {@code §o}, {@code §n}, {@code §m}), so the font measures and draws them as they are. Its color
     * is given to the font apart, as RGB.
     */
    public String formatting() {
        StringBuilder codes = new StringBuilder(8);
        if (this.bold)
            codes.append("§l");
        if (this.italic)
            codes.append("§o");
        if (this.underline)
            codes.append("§n");
        if (this.strikethrough)
            codes.append("§m");
        return codes.toString();
    }

    @Override
    public String toString() {
        return "Run[" + this.text.replace("\n", "\\n") + (this.color == null ? "" : String.format(", #%06X", this.color))
                + (this.bold ? ", bold" : "") + (this.italic ? ", italic" : "") + (this.underline ? ", underline" : "")
                + (this.strikethrough ? ", strikethrough" : "") + (this.url == null ? "" : ", " + this.url) + "]";
    }
}
