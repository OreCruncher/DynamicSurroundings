// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.config.data.DsConfigLoader;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;
import org.orecruncher.dsurround.registry.sound.SoundRegistry;
import org.orecruncher.dsurround.testing.GameStandIn;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 26.x line's two resource packs (Seasons, Extended: their config files and sounds.json, in packs26), loaded as a
 * player's resource pack gives them, run unchanged: every acoustic is music with the packs' waits, every biome
 * selector (OVERWORLD, TAIGA, DESERT, FLORAL, SHALLOW_OCEAN, CAVE..., which Forge's types haven't) and condition compiles,
 * the vanilla biomes get the music the packs mean them to, and the tracks carry their titles and credits.
 */
public class ResourcePackMusicTests {

    static {
        GameStandIn.setUp();
    }

    private static final Path PACKS = Paths.get("src", "test", "resources", "org", "orecruncher", "dsurround", "packs26");
    private static final List<String> NAMESPACES = Arrays.asList("dsurround_seasons", "dsurround_ex");

    /**
     * The packs' files, as a player's resource pack gives them: their namespaces are no installed mod's
     */
    private static final class PackFiles implements ConfigFiles.Sources {

        @Nonnull
        @Override
        public Iterable<String> namespaces() {
            return NAMESPACES;
        }

        @Nonnull
        @Override
        public List<ConfigFiles.Found> copies(@Nonnull final String namespace, @Nonnull final String path) {
            final Path file = PACKS.resolve(namespace).resolve(path.substring(path.lastIndexOf('/') + 1));
            if (!path.startsWith(ConfigFiles.FOLDER + "/") || !Files.isRegularFile(file))
                return Collections.emptyList();
            return Collections.singletonList(new ConfigFiles.Found("a resource pack", true, read(file)));
        }

        @Override
        public boolean installed(@Nonnull final String namespace) {
            return false;
        }
    }

    private static String read(final Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private final List<String> problems = new ArrayList<>();

    private List<BiomeConfig> rules() {
        final List<ModConfiguration> configs = DsConfigLoader.load(new PackFiles(), null, this.problems::add);
        return configs.stream().flatMap(c -> c.biomes.stream()).collect(Collectors.toList());
    }

    @Test
    void everyAcousticIsMusicWithThePacksWaits() {
        final List<BiomeConfig> rules = rules();
        assertEquals(Collections.emptyList(), this.problems);
        assertFalse(rules.isEmpty());
        int acoustics = 0;
        for (final BiomeConfig rule : rules)
            for (final SoundConfig sound : rule.sounds) {
                acoustics++;
                assertEquals("MUSIC", sound.soundType, sound.sound);
                assertEquals(Integer.valueOf(3000), sound.musicMinDelay, sound.sound);
                assertEquals(Integer.valueOf(12000), sound.musicMaxDelay, sound.sound);
                assertEquals(Boolean.FALSE, sound.musicReplace, sound.sound);
                assertEquals("MUSIC", sound.soundCategory, sound.sound);
            }
        // Seasons: 12 seasonal; Extended: 9
        assertEquals(21, acoustics);
    }

    @Test
    void everySelectorAndConditionCompiles() {
        for (final BiomeConfig rule : rules()) {
            assertDoesNotThrow(() -> BiomeMatcher.getMatcher(rule), rule.conditions);
            for (final SoundConfig sound : rule.sounds)
                assertEquals(java.util.Optional.empty(),
                        ExpressionEngine.instance().compileProblem(ExpressionEngine.instance().compile(sound.conditions)),
                        sound.conditions);
        }
    }

    // The music the packs give each vanilla biome, by sound event, as BiomeRegistry applies the rules
    private Map<String, Set<String>> musicByBiome() {
        final List<BiomeConfig> rules = rules();
        final Map<String, Set<String>> music = new java.util.HashMap<>();
        for (final ResourceLocation key : Biome.REGISTRY.getKeys()) {
            final BiomeInfo info = new BiomeInfo(new BiomeHandler(Biome.REGISTRY.getObject(key)));
            for (final BiomeConfig rule : rules)
                if (BiomeMatcher.getMatcher(rule).match(info))
                    info.update(rule);
            music.put(key.toString(), Arrays.stream(info.getMusicChoices()).map(SoundEffect::getSoundName)
                    .collect(Collectors.toCollection(TreeSet::new)));
        }
        return music;
    }

    @Test
    void theVanillaBiomesGetTheMusicThePacksMean() {
        final Map<String, Set<String>> music = musicByBiome();
        assertTrue(music.get("minecraft:desert").contains("dsurround_ex:music.vopna"));
        assertTrue(music.get("minecraft:ocean").contains("dsurround_ex:music.wonderful_fairytail"));
        assertTrue(music.get("minecraft:deep_ocean").contains("dsurround_ex:music.wonderful_fairytail"));
        assertTrue(music.get("minecraft:mutated_forest").contains("dsurround_ex:music.enchanted"), "the flower forest");
        assertTrue(music.get("minecraft:mutated_plains").contains("dsurround_ex:music.enchanted"), "sunflower plains");
        assertTrue(music.get("minecraft:taiga_cold").contains("dsurround_ex:music.wintersong"));
        assertTrue(music.get("minecraft:roofed_forest").contains("dsurround_ex:music.annas_theme"));
        assertTrue(music.get("minecraft:extreme_hills").contains("dsurround_ex:music.gjallar"));
        assertTrue(music.get("minecraft:forest").contains("dsurround_seasons:music.season.spring.early"));
        assertTrue(music.get("minecraft:forest").contains("dsurround_ex:music.canon_in_dmajor"));
        // Every overworld biome: the night's and the village's
        assertTrue(music.get("minecraft:plains").contains("dsurround_ex:music.moonlight_sonata"));
        assertTrue(music.get("minecraft:plains").contains("dsurround_ex:music.the_britons"));
        // Not the Nether's nor the End's
        assertEquals(Collections.emptySet(), music.get("minecraft:hell"));
        assertEquals(Collections.emptySet(), music.get("minecraft:sky"));
        assertFalse(music.get("minecraft:desert").contains("dsurround_ex:music.wintersong"));
    }

    @Test
    void theTracksCarryTheirTitlesAndCredits() {
        int tracks = 0;
        for (final String namespace : NAMESPACES) {
            final JsonObject sounds = new JsonParser().parse(read(PACKS.resolve(namespace).resolve("sounds.json")))
                    .getAsJsonObject();
            for (final Map.Entry<String, JsonElement> e : sounds.entrySet()) {
                tracks++;
                final JsonObject entry = e.getValue().getAsJsonObject();
                assertTrue(SoundRegistry.carriesModKeys(entry), e.getKey());
                final SoundMetadataConfig cfg = new Gson().fromJson(entry, SoundMetadataConfig.class);
                assertNotNull(cfg.dsTitle, e.getKey());
                assertFalse(cfg.dsCredits.isEmpty(), e.getKey());
                assertNotNull(cfg.dsCredits.get(0).author, e.getKey());
            }
        }
        assertEquals(21, tracks);
    }
}
