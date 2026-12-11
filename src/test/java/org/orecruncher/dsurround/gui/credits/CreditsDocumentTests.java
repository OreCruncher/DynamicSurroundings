// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/gui/credits/CreditsDocumentTests.java @ 1eb19f8f38

package org.orecruncher.dsurround.gui.credits;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.markdown.MarkdownParser;
import org.orecruncher.dsurround.lib.markdown.Run;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The credits file the credits screen shows (the mod's, CREDITS.md, shipped as {@code assets/dsurround/credits.md})
 * renders with nothing of its Markdown left over. The parser shows what it can't read as written, so a link broken
 * across lines, inline code, an unsupported list or HTML would appear as raw text in game.
 */
class CreditsDocumentTests {

    @Test
    void rendersWithoutLeftoverMarkdown() throws IOException {
        String markdown = new String(Files.readAllBytes(Paths.get("CREDITS.md")), StandardCharsets.UTF_8);
        List<Run> runs = MarkdownParser.markdownToRuns(markdown).orElseThrow(AssertionError::new);
        var text = new StringBuilder();
        int links = 0;
        for (Run run : runs) {
            text.append(run.text());
            if (run.url() != null)
                links++;
        }
        String[] lines = text.toString().split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String where = "CREDITS.md, rendered line " + (i + 1) + ": " + line;
            assertFalse(line.contains("]("), () -> "a link that didn't parse (one split over lines?): " + where);
            assertFalse(line.contains("`"), () -> "inline code, which isn't supported: " + where);
            assertFalse(line.matches("^[ ]*#.*"), () -> "a heading that didn't parse: " + where);
            assertFalse(line.matches(".*(^|[ ])[*][^ ].*") || line.matches(".*[^ ][*]([ ]|$).*"),
                    () -> "an emphasis marker left over: " + where);
            assertFalse(line.matches(".*</?[a-zA-Z]+[ >].*"), () -> "HTML, which isn't supported: " + where);
        }
        // Every sound's credit links its source: none lost to the conversion from HTML
        assertTrue(links > 150, () -> "only " + runs.size() + " runs, " + text.length() + " characters");
    }
}
