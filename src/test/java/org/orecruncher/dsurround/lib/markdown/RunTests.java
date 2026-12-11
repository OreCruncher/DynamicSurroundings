// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/markdown/ComponentExporterTests.java @ 0970cabdc7

package org.orecruncher.dsurround.lib.markdown;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The conversion from parsed segments to runs the font draws, as the 26.x line's tests hold its export into text
 * components: the same document gives the same text, look, links and hover text.
 */
class RunTests {

    // ---- Helpers ---------------------------------------------------------------------------------------------

    private static List<Run> build(String markdown) {
        return build(markdown, Options.DEFAULT);
    }

    private static List<Run> build(String markdown, Options options) {
        return MarkdownParser.markdownToRuns(markdown, options, null).orElseThrow(AssertionError::new);
    }

    private static String text(List<Run> runs) {
        StringBuilder sb = new StringBuilder();
        for (Run r : runs)
            sb.append(r.text());
        return sb.toString();
    }

    private static Run only(List<Run> runs) {
        assertEquals(1, runs.size(), () -> "runs: " + runs);
        return runs.get(0);
    }

    // ---- Basic structure -------------------------------------------------------------------------------------

    @Test
    void nullMarkdownGivesEmptyOptional() {
        assertFalse(MarkdownParser.markdownToRuns(null).isPresent());
    }

    @Test
    void emptyMarkdownGivesNoRuns() {
        assertTrue(build("").isEmpty());
    }

    @Test
    void textIsPreservedAcrossStyledSegments() {
        assertEquals("hello world", text(build("hello **world**")));
    }

    @Test
    void oneRunPerSegmentInOrder() {
        List<Segment> segments = Arrays.asList(
                new Segment("a", Style.EMPTY),
                new Segment("b", Style.EMPTY.withItalic(Boolean.TRUE)));

        List<Run> runs = Run.export(segments, Options.DEFAULT, null);

        assertEquals(2, runs.size());
        assertEquals("a", runs.get(0).text());
        assertEquals("b", runs.get(1).text());
        assertTrue(runs.get(1).italic());
    }

    // ---- Text styles -----------------------------------------------------------------------------------------

    @Test
    void boldItalicUnderlineAndStrikethroughAreApplied() {
        assertTrue(only(build("**x**")).bold());
        assertTrue(only(build("*x*")).italic());
        assertTrue(only(build("__x__")).underline());
        assertTrue(only(build("~~x~~")).strikethrough());
    }

    @Test
    void unstyledTextHasNoStylingSet() {
        Run run = only(build("plain"));

        assertFalse(run.bold());
        assertFalse(run.italic());
        assertFalse(run.underline());
        assertFalse(run.strikethrough());
        assertNull(run.color());
        assertNull(run.url());
        assertNull(run.hover());
        assertEquals("", run.formatting());
    }

    @Test
    void formattingCodesFollowTheLook() {
        assertEquals("§l", only(build("**x**")).formatting());
        assertEquals("§o", only(build("*x*")).formatting());
        assertEquals("§n", only(build("__x__")).formatting());
        assertEquals("§m", only(build("~~x~~")).formatting());
        assertEquals("§l§o", only(build("***x***")).formatting());
    }

    @Test
    void stylingStopsWhereTheMarkerEnds() {
        List<Run> runs = build("**a** b");

        assertEquals(2, runs.size());
        assertTrue(runs.get(0).bold());
        assertFalse(runs.get(1).bold());
    }

    // ---- Colors ----------------------------------------------------------------------------------------------

    @Test
    void colorInsideBoldIsBoldAndColoredOnTheSameRun() {
        Run run = only(build("**<color:#FF0000>Red Bold Text</color>**"));

        assertEquals("Red Bold Text", run.text());
        assertTrue(run.bold());
        assertEquals(Integer.valueOf(0xFF0000), run.color());
    }

    @Test
    void namedColorIsApplied() {
        assertEquals(Integer.valueOf(0xFF5555), only(build("<color:red>x</color>")).color());
    }

    @Test
    void hexColorIsAppliedRegardlessOfCase() {
        assertEquals(Integer.valueOf(0xFF00AA), only(build("<color:#ff00aa>x</color>")).color());
        assertEquals(Integer.valueOf(0xFF00AA), only(build("<color:#FF00AA>x</color>")).color());
    }

    @Test
    void headerInsideBlockQuote() {
        List<Run> runs = build("> # Header Inside Quote");

        assertTrue(text(runs).contains(Options.DEFAULT.quoteStyle()));
        assertTrue(text(runs).contains("Header Inside Quote"));
        for (Run r : runs)
            assertFalse(r.italic(), "unexpected italics on '" + r.text() + "'");

        Run header = runs.get(runs.size() - 1);
        assertEquals("Header Inside Quote", header.text());
        assertTrue(header.bold());
        assertEquals(Options.DEFAULT.headingColor(), header.color());
    }

    // ---- Links -----------------------------------------------------------------------------------------------

    @Test
    void linkOpensTheUrl() {
        Run link = build("[site](https://example.com)").get(0);

        assertEquals("site", link.text());
        assertTrue(link.underline());
        assertEquals("https://example.com", link.url());
    }

    @Test
    void linkHasHoverText() {
        assertNotNull(build("[site](https://example.com)").get(0).hover());
    }

    @Test
    void hoverTextIsTranslatedWithTheUrl() {
        Run link = MarkdownParser.markdownToRuns("[site](https://example.com)", Options.DEFAULT,
                (key, url) -> key + "|" + url).orElseThrow(AssertionError::new).get(0);

        assertEquals("dsurround.text.markdown.hovertext|https://example.com", link.hover());
    }

    @Test
    void hoverTextUsesTheTemplateWhenTranslationIsDisabled() {
        Options options = Options.builder().linkHoverTranslationKey("").linkHoverTemplate("Open %s").build();

        assertEquals("Open https://example.com", build("[site](https://example.com)", options).get(0).hover());
    }

    @Test
    void linkTitleIsTheHoverText() {
        Run link = build("[site](https://example.com \"Go there\")").get(0);

        assertEquals("Go there", link.hover());
        assertEquals("https://example.com", link.url());
    }

    @Test
    void hoverTemplateWithStrayPercentDoesNotThrow() {
        Options options = Options.builder().linkHoverTranslationKey("").linkHoverTemplate("100% of %s").build();

        assertEquals("100% of https://example.com", build("[site](https://example.com)", options).get(0).hover());
    }

    @Test
    void nullOptionsAreRejected() {
        assertThrows(NullPointerException.class, () -> MarkdownParser.markdownToRuns("x", null, null));
    }

    @Test
    void textAfterALinkHasNoLinkBehaviour() {
        List<Run> runs = build("[site](https://example.com) tail");

        assertEquals(2, runs.size());
        assertNull(runs.get(1).url());
        assertNull(runs.get(1).hover());
    }

    @Test
    void rejectedLinkProducesNoUrl() {
        List<Run> runs = build("[x](javascript:alert1)");

        assertEquals("[x](javascript:alert1)", text(runs));
        for (Run r : runs)
            assertNull(r.url());
    }
}
