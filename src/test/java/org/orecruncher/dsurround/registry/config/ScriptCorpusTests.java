// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.config;

import net.minecraft.init.Bootstrap;
import net.minecraft.world.biome.Biome;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.registry.biome.BiomeHandler;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeMatcher;
import org.orecruncher.dsurround.registry.biome.BiomeRegistry;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.biome.FakeBiome;
import org.orecruncher.dsurround.testing.Golden;
import org.orecruncher.dsurround.expression.Variables;
import org.orecruncher.lib.scripting.ExecutionContext;
import org.orecruncher.lib.scripting.IConfigureDefinition;
import org.orecruncher.lib.scripting.IScriptLog;
import org.orecruncher.lib.scripting.Script;
import org.orecruncher.lib.scripting.VariableSet;
import org.orecruncher.lib.scripting.engine.ClassicValues;
import org.orecruncher.lib.scripting.engine.ScriptDialect;
import org.orecruncher.lib.logging.ModLog;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scripts Dynamic Surroundings runs, held to what they answer today, in golden files (testing/Golden), for the
 * script engine's replacement to give the same answers: OreLib's ExpressionCompatibilityTests holds the language, these
 * hold Dynamic Surroundings' own names and its shipped configs.
 * <ul>
 * <li>{@code variables.golden}: every name a condition can read, and its kind, so none goes missing</li>
 * <li>{@code biome-selectors.golden}: the biomes each shipped biome rule matches, of the vanilla ones and the fake ones
 * (underground, clouds...), and those each biome dictionary type ({@code biome.isMountain}) and each other name a rule
 * can read match</li>
 * <li>{@code conditions.golden}: what each shipped sound and effect condition answers in a set of scenes, and what
 * each name reads there</li>
 * </ul>
 * The scenes stand in for the game: the real variables' names and kinds, each reading the scene's value.
 */
public class ScriptCorpusTests {

    static {
        Bootstrap.register();
        // The game's own names, as in a dev run: OreLib's reflection (BiomeUtil's biome names) reads the flag FML sets
        try {
            java.lang.reflect.Field deobfuscated = net.minecraftforge.fml.relauncher.CoreModManager.class
                    .getDeclaredField("deobfuscatedEnvironment");
            deobfuscated.setAccessible(true);
            deobfuscated.setBoolean(null, true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        // The shipped scripts.json's def. names, which shipped rules use
        org.orecruncher.dsurround.testing.ShippedConfigs.defineScripts();
    }

    private static final String GOLDEN = "org/orecruncher/dsurround/scripts/";

    /**
     * A scene: the values its variables read; any other reads false, 0 or nothing
     */
    private static final class Scene {
        final String name;
        final Map<String, Object> values = new HashMap<>();

        Scene(String name) {
            this.name = name;
            // The settings scripts read, as they come: scary content and lightning on
            this.set("global.allowScary", true).set("global.allowLightning", true);
        }

        Scene set(String variable, Object value) {
            this.values.put(variable.toLowerCase(Locale.ROOT), value);
            return this;
        }

        Object get(String variable) {
            return this.values.get(variable.toLowerCase(Locale.ROOT));
        }
    }

    private static Scene overworld(String name) {
        return new Scene(name).set("dim.id", 0).set("dim.name", "overworld").set("dim.hasSky", true)
                .set("player.Y", 70).set("player.health", 20).set("player.maxHealth", 20).set("player.food.level", 20)
                .set("player.canSeeSky", true).set("player.canRainOn", true).set("player.isOnGround", true)
                .set("player.lightLevel", 15).set("player.temperature", "mild").set("weather.temperature", "mild")
                .set("weather.temperatureValue", 0.8).set("season.season", "noseason").set("season.type", "noseason")
                .set("season.subtype", "noseason").set("diurnal.moonPhaseFactor", 1)
                // No seasons: spring, and every part of it (the 26.x line's vanilla seasons)
                .set("season.isSpring", true).set("season.isEarly", true).set("season.isMiddle", true)
                .set("season.isLate", true);
    }

    /**
     * The scenes, each a moment the conditions are about
     */
    private static List<Scene> scenes() {
        List<Scene> scenes = new ArrayList<>();
        scenes.add(overworld("plains noon, clear").set("biome.name", "Plains").set("biome.id", "minecraft:plains")
                .set("biome.modid", "minecraft").set("biome.temperature", "mild").set("biome.rainfall", 0.4)
                .set("biome.temperatureValue", 0.8).set("biome.isPlains", true).set("diurnal.isDay", true)
                .set("diurnal.celestialAngle", 0).set("weather.isNotRaining", true).set("weather.isNotThundering", true));
        scenes.add(overworld("forest night, rain, inside").set("biome.name", "Forest").set("biome.id", "minecraft:forest")
                .set("biome.modid", "minecraft").set("biome.isForest", true).set("diurnal.isNight", true)
                .set("diurnal.isAuroraVisible", true).set("diurnal.celestialAngle", 0.5).set("weather.isRaining", true)
                .set("weather.isNotThundering", true).set("weather.rainfall", 0.8).set("player.isInside", true)
                .set("player.canSeeSky", false).set("player.canRainOn", false).set("player.Y", 64)
                .set("player.lightLevel", 7));
        scenes.add(overworld("ocean thunderstorm, sunset, windy").set("biome.name", "Ocean").set("biome.id", "minecraft:ocean")
                .set("biome.modid", "minecraft").set("biome.isOcean", true).set("biome.isWater", true)
                .set("diurnal.isSunset", true).set("diurnal.isAuroraVisible", true).set("weather.isRaining", true)
                .set("weather.isThundering", true).set("weather.rainfall", 1).set("weather.isStormWind", true)
                .set("weather.isWindy", true).set("weather.windSpeed", 90).set("player.Y", 63).set("player.isWet", true)
                .set("player.inBoat", true).set("player.isRiding", true));
        scenes.add(overworld("snowy taiga sunrise, freezing").set("biome.name", "Cold Taiga").set("biome.id", "minecraft:taiga_cold")
                .set("biome.modid", "minecraft").set("biome.temperature", "icy").set("biome.isSnowy", true)
                .set("biome.isCold", true).set("biome.isConiferous", true).set("diurnal.isSunrise", true)
                .set("weather.isNotRaining", true).set("weather.isNotThundering", true).set("weather.canWaterFreeze", true)
                .set("weather.temperatureValue", -0.5).set("player.temperature", "icy").set("player.Y", 90));
        scenes.add(overworld("deep underground, hurt and hungry").set("biome.name", "Extreme Hills")
                .set("biome.id", "minecraft:extreme_hills").set("biome.modid", "minecraft").set("biome.isMountain", true)
                .set("biome.isHills", true).set("diurnal.isDay", true).set("weather.isNotRaining", true)
                .set("weather.isNotThundering", true).set("player.Y", 12).set("player.isInside", true)
                .set("player.isUnderground", true).set("player.canSeeSky", false).set("player.canRainOn", false)
                .set("player.lightLevel", 0).set("player.isHurt", true).set("player.isHungry", true)
                .set("player.health", 4).set("player.food.level", 3).set("battle.inBattle", true)
                .set("battle.hostileCount", 3));
        scenes.add(overworld("village, dead").set("biome.name", "Savanna").set("biome.id", "minecraft:savanna")
                .set("biome.modid", "minecraft").set("biome.isSavanna", true).set("biome.isHot", true)
                .set("diurnal.isDay", true).set("weather.isNotRaining", true).set("weather.isNotThundering", true)
                .set("player.inVillage", true).set("state.isInVillage", true).set("player.isDead", true).set("player.health", 0));
        scenes.add(new Scene("the nether").set("dim.id", -1).set("dim.name", "the_nether").set("biome.name", "Hell")
                .set("biome.id", "minecraft:hell").set("biome.modid", "minecraft").set("biome.isNether", true)
                .set("biome.isHot", true).set("biome.temperature", "hot").set("player.Y", 40).set("player.isInside", true)
                .set("weather.isNotRaining", true).set("weather.isNotThundering", true).set("player.temperature", "hot"));
        scenes.add(new Scene("the end").set("dim.id", 1).set("dim.name", "the_end").set("biome.name", "The End")
                .set("biome.id", "minecraft:sky").set("biome.modid", "minecraft").set("biome.isEnd", true)
                .set("player.Y", 60).set("weather.isNotRaining", true).set("weather.isNotThundering", true)
                .set("battle.inBattle", true).set("battle.isBoss", true).set("battle.isDragon", true));
        return scenes;
    }

    /**
     * Dynamic Surroundings' variables, by name, with their kinds: the real ones, as the game defines them
     */
    private static Map<String, String> variables() {
        ExpressionEngine.instance();
        return Variables.kinds();
    }

    /**
     * A context with Dynamic Surroundings' variables, each reading the scene in {@code current}, as the game's
     * conditions run (the classic dialect)
     */
    private static ExecutionContext sceneEngine(Scene[] current) {
        Map<String, String> variables = variables();
        ExecutionContext context = new ExecutionContext("scenes",
                IScriptLog.of(ModLog.setLogger("test", LogManager.getLogger("test"))), ScriptDialect.CLASSIC);
        context.add(new VariableSet("scene") {
            @Override
            public void configure(IConfigureDefinition config) {
                for (Map.Entry<String, String> v : variables.entrySet()) {
                    String name = v.getKey();
                    switch (v.getValue()) {
                        case "boolean" -> config.property(name, () -> {
                            Object o = current[0].get(name);
                            return o instanceof Boolean && (Boolean) o;
                        });
                        case "number" -> config.property(name, () -> {
                            Object o = current[0].get(name);
                            return o instanceof Number ? (double) ((Number) o).floatValue() : 0D;
                        });
                        default -> config.property(name, () -> {
                            Object o = current[0].get(name);
                            return o == null ? "" : o.toString();
                        });
                    }
                }
            }
        });
        // The shipped scripts.json's conditions functions (def.isScaryNight()), with the platform functions they may
        // use (def.isHalloween()), as the game's engine has them
        context.configureScripting(new org.orecruncher.dsurround.runtime.PlatformFunctions());
        context.define(org.orecruncher.dsurround.testing.ShippedConfigs.scripts(),
                org.orecruncher.lib.scripting.ScriptDefinitions.Section.CONDITIONS, problem -> {
                    throw new IllegalStateException(problem);
                });
        return context;
    }

    @Test
    public void everyNameStaysDefined() throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("# Every name a sound or effect condition can read (expression/*Variables), and its kind. A name");
        lines.add("# that goes is a pack's script that stops working. Biome rules read their own: biome-selectors.golden");
        variables().forEach((name, kind) -> lines.add(name + " " + kind));
        assertTrue(lines.size() > 60, "the variables weren't found");
        Golden.check(GOLDEN + "variables.golden", lines);
    }

    /**
     * The biome rules' scripts, as shipped, and one script for each other name they can read: each biome dictionary
     * type alone, and the other names, so that what each matches is held too
     */
    private static List<String> selectors() throws IOException {
        TreeSet<String> shipped = new TreeSet<>();
        for (ModConfiguration c : ShippedConfigTests.configs().values())
            for (BiomeConfig biome : c.biomes)
                if (!StringUtils.isBlank(biome.conditions))
                    shipped.add(biome.conditions);
        List<String> scripts = new ArrayList<>(shipped);
        BiomeUtil.getBiomeTypes().stream().map(t -> "biome.is" + t.getName()).sorted().forEach(scripts::add);
        Collections.addAll(scripts, "biome.isFake", "biome.isLike('minecraft:desert')", "biome.isLike('minecraft:ocean')",
                "biome.modid == 'minecraft'", "biome.rainfall > 0.8", "biome.temperature < 0.2", "biome.name == 'Desert'",
                "biome.id == 'minecraft:desert'", "biome.id == biomeType.desert", "MATCH('.*Taiga.*', biome.name)",
                "biome.isFake == TRUE", "biome.name + '!' == 'Desert!'");
        return scripts;
    }

    /**
     * The biomes to match: the vanilla ones, and the fake ones the player can be in
     */
    private static Map<String, BiomeInfo> biomes() {
        Map<String, BiomeInfo> biomes = new LinkedHashMap<>();
        Biome.REGISTRY.getKeys().stream().sorted((a, b) -> a.toString().compareTo(b.toString()))
                .forEach(key -> biomes.put(key.toString(), new BiomeInfo(new BiomeHandler(Biome.REGISTRY.getObject(key)))));
        for (FakeBiome fake : new FakeBiome[]{BiomeRegistry.UNDERGROUND, BiomeRegistry.PLAYER, BiomeRegistry.UNDERWATER,
                BiomeRegistry.UNDEROCEAN, BiomeRegistry.UNDERDEEPOCEAN, BiomeRegistry.UNDERRIVER, BiomeRegistry.OUTERSPACE,
                BiomeRegistry.CLOUDS, BiomeRegistry.VILLAGE, BiomeRegistry.BATTLE_MUSIC})
            biomes.put("fake:" + fake.getName(), new BiomeInfo(fake));
        return biomes;
    }

    @Test
    public void everyBiomeRuleMatchesTheSameBiomes() throws IOException {
        Map<String, BiomeInfo> biomes = biomes();
        assertTrue(biomes.size() > 60, "the biomes weren't found: " + biomes.size());
        List<String> lines = new ArrayList<>();
        lines.add("# The biomes each biome rule's script matches (registry/biome/BiomeMatcher): the shipped rules, then");
        lines.add("# each biome dictionary type alone, then the other names a rule can read. Biomes: " + biomes.size());
        lines.add("# ~fake:X: a fake biome whose answer is the player's own biome's (its climate), so it depends on where");
        lines.add("# biome.isFake == TRUE matched nothing on OreLib's older engine (it compared 'true' with 'TRUE' as text);");
        lines.add("# it matches the fake biomes now");
        for (String script : selectors()) {
            BiomeConfig config = new BiomeConfig();
            config.conditions = script;
            BiomeMatcher matcher = BiomeMatcher.getMatcher(config);
            List<String> matches = new ArrayList<>();
            for (Map.Entry<String, BiomeInfo> b : biomes.entrySet()) {
                try {
                    if (matcher.match(b.getValue()))
                        matches.add(b.getKey());
                } catch (Throwable dependsOnThePlayer) {
                    // A fake biome's climate is the player's own biome's (FakeBiome.getTrueBiome): marked, not decided
                    matches.add("~" + b.getKey());
                }
            }
            String matched = String.join(" ", matches);
            lines.add(script);
            lines.add("  => " + (matched.isEmpty() ? "(none)" : matched));
        }
        Golden.check(GOLDEN + "biome-selectors.golden", lines);
    }

    /**
     * The sound and effect conditions, as shipped
     */
    private static List<String> conditions() throws IOException {
        TreeSet<String> scripts = new TreeSet<>();
        for (ModConfiguration c : ShippedConfigTests.configs().values()) {
            for (BiomeConfig biome : c.biomes)
                for (SoundConfig sound : biome.sounds)
                    scripts.add(sound.conditions);
            for (BlockConfig block : c.blocks) {
                for (SoundConfig sound : block.sounds)
                    scripts.add(sound.conditions);
                for (EffectConfig effect : block.effects)
                    scripts.add(effect.conditions);
            }
        }
        scripts.removeIf(StringUtils::isBlank);
        return new ArrayList<>(scripts);
    }

    @Test
    public void everyConditionGivesTheSameAnswers() throws IOException {
        Scene[] current = new Scene[1];
        ExecutionContext engine = sceneEngine(current);
        List<Scene> scenes = scenes();
        List<String> lines = new ArrayList<>();
        lines.add("# What each sound and effect condition answers in each scene (ScriptCorpusTests.scenes), then what each");
        lines.add("# name reads there. Scenes:");
        for (int i = 0; i < scenes.size(); i++)
            lines.add("#   " + (i + 1) + " " + scenes.get(i).name);
        List<String> conditions = conditions();
        assertTrue(conditions.size() > 10, "the conditions weren't found: " + conditions.size());
        for (String script : conditions) {
            Script compiled = new Script(script);
            StringBuilder answers = new StringBuilder("  =>");
            for (Scene scene : scenes) {
                current[0] = scene;
                engine.tick();
                answers.append(' ').append(engine.check(compiled) ? 'T' : 'F');
            }
            lines.add(script);
            lines.add(answers.toString());
        }
        lines.add("# Each name alone, read as its kind, in each scene");
        for (Map.Entry<String, String> v : variables().entrySet()) {
            Script compiled = new Script(v.getKey());
            StringBuilder answers = new StringBuilder(v.getKey()).append(" =>");
            for (Scene scene : scenes) {
                current[0] = scene;
                engine.tick();
                Object value = engine.eval(compiled).orElse(null);
                answers.append(' ').append(switch (v.getValue()) {
                    case "boolean" -> ClassicValues.asBoolean(value) ? "T" : "F";
                    case "number" -> number(ClassicValues.asNumber(value));
                    default -> "'" + ClassicValues.asString(value) + "'";
                });
            }
            lines.add(answers.toString());
        }
        Golden.check(GOLDEN + "conditions.golden", lines);
    }

    private static String number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }

    @Test
    public void aBareBiomeTypeIsTheSameAsBiomeIs() {
        // MOUNTAIN, the 26.x line's form, matches what biome.isMountain does, for every biome dictionary type
        Map<String, BiomeInfo> biomes = biomes();
        List<String> problems = new ArrayList<>();
        for (net.minecraftforge.common.BiomeDictionary.Type type : BiomeUtil.getBiomeTypes()) {
            BiomeMatcher bare = matcher(type.getName().toUpperCase(Locale.ROOT));
            BiomeMatcher prefixed = matcher("biome.is" + type.getName());
            BiomeMatcher negated = matcher("!" + type.getName().toLowerCase(Locale.ROOT) + " && !biome.is" + type.getName());
            for (Map.Entry<String, BiomeInfo> b : biomes.entrySet()) {
                if (b.getKey().startsWith("fake:"))
                    continue;
                boolean expected = prefixed.match(b.getValue());
                if (bare.match(b.getValue()) != expected || negated.match(b.getValue()) == expected)
                    problems.add(type.getName() + " on " + b.getKey());
            }
        }
        assertTrue(problems.isEmpty(), String.join(", ", problems));
    }

    private static BiomeMatcher matcher(String script) {
        BiomeConfig config = new BiomeConfig();
        config.conditions = script;
        return BiomeMatcher.getMatcher(config);
    }
}
