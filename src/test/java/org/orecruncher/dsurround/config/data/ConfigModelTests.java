// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.ConfigModel;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.testing.ShippedConfigs;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shipped configs as the registries take them (testing/ConfigModel), held in a golden file for the config rework:
 * the mods' dsconfigs files (ours first, then the other mods' alphabetically), then each profile. Written from the old
 * files (data/(modid).json, mcp.json first) before they were converted; the converted files give the same.
 */
public class ConfigModelTests {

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
        // The mods' configs: the dsconfigs files as the game reads them (converted from the old data/(modid).json by
        // scripts/convert-configs.py, which gave the golden's lines)
        List<String> problems = new ArrayList<>();
        List<ModConfiguration> base = ShippedConfigs.all().load(problems::add);
        assertEquals(Collections.emptyList(), problems);
        assertTrue(base.size() > 100, "the files weren't found: " + base.size());
        List<String> lines = new ArrayList<>();
        lines.add("# The shipped configs as the registries take them (ConfigModelTests, testing/ConfigModel): mcp.json, then");
        lines.add("# the other mods' files alphabetically; then each profile on its own");
        lines.add("## mods");
        lines.addAll(ConfigModel.lines(base));
        List<Path> profiles;
        try (Stream<Path> folders = Files.list(PROFILES)) {
            profiles = folders.filter(Files::isDirectory).sorted().collect(Collectors.toList());
        }
        assertEquals(3, profiles.size(), "the profiles");
        for (Path profile : profiles) {
            // As the game reads a profile's folder
            lines.add("## profile " + profile.getFileName() + ".json");
            lines.addAll(ConfigModel.lines(org.orecruncher.dsurround.registry.config.Profiles.configs(profile.getFileName().toString())));
        }
        Golden.check("org/orecruncher/dsurround/configs/config-model.golden", lines);
    }
}
