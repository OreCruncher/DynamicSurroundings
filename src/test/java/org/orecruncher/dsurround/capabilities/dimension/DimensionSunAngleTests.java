// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.capabilities.dimension;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.registry.config.DimensionConfig;
import org.orecruncher.dsurround.testing.ShippedConfigs;
import org.orecruncher.lib.DiurnalUtils.DayCycle;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A dimension config's sunAngle, for a dimension whose sun never moves, and the time of day the mod reads from it
 * (Twilight Forest's sun is held at 81 degrees, which read as sunset forever, DynamicSurroundings2 #72)
 */
public class DimensionSunAngleTests {

    @Test
    void theTimeOfDayFollowsTheAngle() {
        assertEquals(DayCycle.DAYTIME, Sun.cycleAt(0F));
        assertEquals(DayCycle.NIGHTTIME, Sun.cycleAt(0.5F));
        assertEquals(DayCycle.SUNSET, Sun.cycleAt(0.25F));
        assertEquals(DayCycle.SUNRISE, Sun.cycleAt(0.75F));
        // Twilight Forest's own angle, 0.225: the sunset it read as
        assertEquals(DayCycle.SUNSET, Sun.cycleAt(0.225F));
    }

    @Test
    void anAngleIsZeroTo360Degrees() {
        assertTrue(DimensionInfo.isSunAngle(0F));
        assertTrue(DimensionInfo.isSunAngle(180F));
        assertTrue(DimensionInfo.isSunAngle(360F));
        assertFalse(DimensionInfo.isSunAngle(-1F));
        assertFalse(DimensionInfo.isSunAngle(400F));
    }

    @Test
    void shippedAnglesAreAnglesAndTwilightForestIsMidnight() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.walk(ShippedConfigs.ASSETS)) {
            files = found.filter(p -> p.getFileName().toString().equals("dimensions.json")).collect(Collectors.toList());
        }
        assertFalse(files.isEmpty(), "no dimensions.json found");
        DimensionConfig twilight = null;
        for (Path file : files) {
            List<DimensionConfig> entries;
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonReader reader = new JsonReader(in);
                reader.setLenient(true);
                entries = new Gson().fromJson(reader, new TypeToken<List<DimensionConfig>>() {
                }.getType());
            }
            for (DimensionConfig entry : entries) {
                if (entry.sunAngle != null)
                    assertTrue(DimensionInfo.isSunAngle(entry.sunAngle), file + ": " + entry.sunAngle);
                if ("twilight_forest".equals(entry.name))
                    twilight = entry;
            }
        }
        assertNotNull(twilight, "Twilight Forest's entry");
        assertEquals(180F, twilight.sunAngle);
        assertEquals(DayCycle.NIGHTTIME, Sun.cycleAt(twilight.sunAngle / 360F));
    }
}
