// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.config;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The profiles' folders, as the index names them
 */
public class ProfilesTests {

    @Test
    public void eachProfileHasConfigs() {
        // The configs ConfigData adds where the profiles come, the objects themselves (actors and factories kept)
        for (String profile : ShippedConfigs.profiles())
            assertFalse(Profiles.configs(profile).isEmpty(), profile);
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
