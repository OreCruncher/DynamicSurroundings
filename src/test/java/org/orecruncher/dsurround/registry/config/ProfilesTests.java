// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.config;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.ConfigModel;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A profile's folder (its files in the new layout) reaches ConfigData's stream of the old layout's files, where the
 * profiles come, as JSON: written and read back, it is the same
 */
public class ProfilesTests {

    @Test
    public void aProfileIsTheSameThroughConfigDatasStream() throws Exception {
        for (String profile : ShippedConfigs.profiles()) {
            List<ModConfiguration> configs = Profiles.configs(profile);
            assertFalse(configs.isEmpty(), profile);
            List<ModConfiguration> readBack = new ArrayList<>();
            for (ModConfiguration config : configs)
                try (InputStreamReader reader = new InputStreamReader(
                        new Profiles.ProfileScript(profile, config).stream, StandardCharsets.UTF_8)) {
                    readBack.add(new Gson().fromJson(reader, ModConfiguration.class));
                }
            assertEquals(ConfigModel.lines(configs), ConfigModel.lines(readBack), profile);
        }
    }

    @Test
    public void theIndexNamesEachProfilesFolder() throws Exception {
        // Every profile in _index.json has its folder
        String index = new String(java.nio.file.Files.readAllBytes(ShippedConfigs.ASSETS.resolve("dsurround/profiles/_index.json")),
                StandardCharsets.UTF_8);
        for (String profile : ShippedConfigs.profiles())
            assertEquals(true, index.contains("\"profileName\": \"" + profile + "\""), profile);
        assertEquals(3, ShippedConfigs.profiles().size());
    }
}
