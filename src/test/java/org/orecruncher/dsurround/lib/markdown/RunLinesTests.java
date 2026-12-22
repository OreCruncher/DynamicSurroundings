// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.markdown;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lines laid out from runs: wrapped at words, cut where a word is wider than a line, newlines kept, and every
 * character but the spaces a wrap drops kept in order.
 */
class RunLinesTests {

    // A character is a pixel wide, a bold one two, as 1.12.2's font is a pixel wider for bold; codes are nothing
    private static final ToIntFunction<String> WIDTH = s -> {
        int w = 0;
        boolean bold = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                if (s.charAt(i + 1) == 'l')
                    bold = true;
                i++;
                continue;
            }
            w += bold ? 2 : 1;
        }
        return w;
    };

    private static List<RunLines.Line> layout(String markdown, int width) {
        return RunLines.layout(MarkdownParser.markdownToRuns(markdown).orElseThrow(AssertionError::new), width, WIDTH);
    }

    private static List<String> texts(List<RunLines.Line> lines) {
        return lines.stream().map(RunLines.Line::text).collect(Collectors.toList());
    }

    @Test
    void shortTextIsOneLine() {
        assertEquals(Arrays.asList("hello world"), texts(layout("hello world", 40)));
    }

    @Test
    void wordsWrapWholeAndTheSpacesGo() {
        assertEquals(Arrays.asList("one two", "three"), texts(layout("one two three", 9)));
        assertEquals(Arrays.asList("one", "two"), texts(layout("one      two", 5)));
    }

    @Test
    void aWordWiderThanALineIsCut() {
        assertEquals(Arrays.asList("ab", "abcde", "fghij", "kl"), texts(layout("ab abcdefghijkl", 5)));
    }

    @Test
    void aWordGoingOnIntoAnotherRunWrapsWhole() {
        // "**ab**cd" is one word: "ab" bold is 4 wide, "cd" 2, "x " 2; 7 holds "x ab" but not "x abcd"
        assertEquals(Arrays.asList("x", "abcd"), texts(layout("x **ab**cd", 7)));
        // Too wide for a line with its start: cut where the run changes, as before
        assertEquals(Arrays.asList("x ab", "cdefg"), texts(layout("x **ab**cdefg", 7)));
        // A line that is one word has nowhere better to go
        assertEquals(Arrays.asList("abcd", "ef"), texts(layout("**abcd**ef", 8)));
    }

    @Test
    void newlinesEndLinesAndBlankLinesStay() {
        assertEquals(Arrays.asList("a", "", "b"), texts(layout("a\n\nb", 20)));
    }

    @Test
    void boldIsMeasuredWithItsCodes() {
        // "ab" bold is 4 wide, " cd" 3: 7 fits in 7, not in 6
        assertEquals(1, layout("**ab** cd", 7).size());
        assertEquals(2, layout("**ab** cd", 6).size());
    }

    @Test
    void piecesSitWhereTheyAreDrawnAndAreFoundThere() {
        var line = layout("go [here](https://example.com) now", 80).get(0);
        var link = line.at(4);
        assertNotNull(link);
        assertEquals("here", link.text());
        assertEquals("https://example.com", link.run().url());
        assertEquals(3, link.x());
        assertNull(line.at(80));
        assertNull(line.at(-1));
        assertNull(line.at(2).run().url());
    }

    @Test
    void aRunGoingOnIsOnePiece() {
        var line = layout("plain words here", 80).get(0);
        assertEquals(1, line.pieces().size());
    }

    @Test
    void randomTextKeepsEveryWordInOrderWithinTheWidth() {
        var random = new Random(42);
        String[] words = {"a", "bb", "ccc", "dddd", "eeeeeeeeeeee", "**bold**", "*it*", "[l](https://x.org)", "\n", "\n\n"};
        for (int n = 0; n < 500; n++) {
            var sb = new StringBuilder();
            int count = 1 + random.nextInt(30);
            for (int i = 0; i < count; i++)
                sb.append(words[random.nextInt(words.length)]).append(random.nextBoolean() ? " " : "  ");
            int width = 1 + random.nextInt(20);
            var runs = MarkdownParser.markdownToRuns(sb.toString()).orElseThrow(AssertionError::new);
            var lines = RunLines.layout(runs, width, WIDTH);

            var expected = new StringBuilder();
            for (Run run : runs)
                expected.append(run.text());
            var actual = new StringBuilder();
            for (var line : lines) {
                int right = 0;
                for (var piece : line.pieces()) {
                    assertTrue(piece.x() >= right, "pieces overlap in " + line);
                    right = piece.x() + piece.width();
                    assertEquals(WIDTH.applyAsInt(piece.drawn()), piece.width());
                }
                assertTrue(right <= width || line.pieces().size() == 1 && line.text().length() == 1,
                        "line " + line + " wider than " + width);
                actual.append(line.text());
            }
            // Only spaces and line breaks may differ
            assertEquals(expected.toString().replaceAll("[ \n]", ""), actual.toString().replaceAll("[ \n]", ""),
                    "input " + sb);
        }
    }
}
