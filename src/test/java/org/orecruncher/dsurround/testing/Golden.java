// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.testing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Golden files: what a test worked out, kept in {@code src/test/resources} and compared line by line on each run, so a
 * change shows as the lines it changes. A file that isn't there yet is written and the test fails, to be looked over
 * and committed; {@code ./gradlew test -PregenerateGolden} writes them all again (then review the diff).
 */
public final class Golden {

    private static final Path ROOT = Paths.get("src", "test", "resources");
    // How many differing lines a failure lists
    private static final int SHOWN = 20;

    private Golden() {
    }

    /**
     * Compares lines with a golden file
     *
     * @param path under {@code src/test/resources}, such as {@code org/orecruncher/dsurround/scripts/x.golden}
     */
    public static void check(String path, List<String> lines) throws IOException {
        Path file = ROOT.resolve(path);
        boolean regenerate = !System.getProperty("dsurround.regenerateGolden", "").isEmpty();
        if (regenerate || !Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
            if (!regenerate)
                fail(file + " written: look it over and commit it");
            return;
        }
        List<String> golden = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> differences = new ArrayList<>();
        int n = Math.max(golden.size(), lines.size());
        for (int i = 0; i < n; i++) {
            String was = i < golden.size() ? golden.get(i) : "(nothing)";
            String now = i < lines.size() ? lines.get(i) : "(nothing)";
            if (!was.equals(now))
                differences.add("line " + (i + 1) + "\n  golden: " + was + "\n  now:    " + now);
        }
        if (!differences.isEmpty())
            fail(differences.size() + " lines differ from " + file + " (-PregenerateGolden writes it again):\n"
                    + String.join("\n", differences.subList(0, Math.min(SHOWN, differences.size()))));
    }
}
