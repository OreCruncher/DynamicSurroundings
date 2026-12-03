// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.ConfigModel;
import org.orecruncher.dsurround.testing.Golden;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shipped configs as the registries take them (testing/ConfigModel), held in a golden file for the config rework:
 * the old files, in the new layout's order (the base game's mcp.json first, as our namespace's, then the other mods'
 * alphabetically), then each profile. The new layout's files are to give the same.
 */
public class ConfigModelTests {

    private static final Path DATA = Paths.get("src", "main", "resources", "assets", "dsurround", "dsurround", "data");
    private static final Path PROFILES = Paths.get("src", "main", "resources", "assets", "dsurround", "profiles");

    static ModConfiguration read(Path file) throws IOException {
        return new Gson().fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), ModConfiguration.class);
    }

    static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().startsWith("_"))
                    .sorted().collect(Collectors.toList());
        }
    }

    @Test
    public void theShippedConfigsStayTheSame() throws IOException {
        List<ModConfiguration> base = new ArrayList<>();
        base.add(read(DATA.resolve("mcp.json")));
        for (Path file : files(DATA))
            if (!file.getFileName().toString().equals("mcp.json"))
                base.add(read(file));
        assertTrue(base.size() > 90, "the files weren't found");
        List<String> lines = new ArrayList<>();
        lines.add("# The shipped configs as the registries take them (ConfigModelTests, testing/ConfigModel): mcp.json, then");
        lines.add("# the other mods' files alphabetically; then each profile on its own");
        lines.add("## mods");
        lines.addAll(ConfigModel.lines(base));
        for (Path profile : files(PROFILES)) {
            lines.add("## profile " + profile.getFileName());
            lines.addAll(ConfigModel.lines(Collections.singletonList(read(profile))));
        }
        Golden.check("org/orecruncher/dsurround/configs/config-model.golden", lines);
    }
}
