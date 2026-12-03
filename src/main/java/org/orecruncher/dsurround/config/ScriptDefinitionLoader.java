// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/ScriptDefinitionLoader.java @ d3c3c35165

package org.orecruncher.dsurround.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.registry.biome.BiomeMatcher;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.lib.scripting.ScriptDefinitions;
import org.orecruncher.lib.scripting.ScriptDefinitions.Definition;
import org.orecruncher.lib.scripting.ScriptDefinitions.Section;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads the script definitions (see {@link ScriptDefinitions}) from every dsconfigs/scripts.json, in the mod's own
 * assets, resource packs and the config folder's configs/(namespace)/, for the biome rules' and the conditions' script
 * engines, before the registries that use them load. Ours come first; a later file's definition of a name replaces an
 * earlier one's, whatever it was, and the replacement is logged. A file:
 * <pre>
 * {
 *   "constants":  { "APPARITION_CHANCE": 0.1 },
 *   "biome":      { "isHaunted": "SPOOKY &amp;&amp; !UNDERGROUND" },
 *   "conditions": { "isHalloween": "platform.isCurrentDateInRangeOf(10, 31, 7)" }
 * }
 * </pre>
 * Names are written without their {@code def.}; scripts use {@code def.APPARITION_CHANCE} and
 * {@code def.isHalloween()}. A constant is true or false, a number, or a string; a function is an expression. Keys
 * starting with an underscore are comments.
 */
public final class ScriptDefinitionLoader {

    public static final String FILE_NAME = "scripts.json";

    private ScriptDefinitionLoader() {
    }

    /**
     * Reads every scripts.json and hands their definitions to the biome rules' and the conditions' engines; on the
     * client, before the registries load (a dedicated server runs no scripts)
     */
    public static void reload() {
        var log = ModBase.log();
        java.util.function.Consumer<String> problems = message -> log.warn("[Scripts] %s", message);
        var sources = ModBase.proxy().isRunningAsServer() ? GameConfigSources.classPath(problems) : GameConfigSources.client(problems);
        var folder = ModBase.dataDirectory() == null ? null : ModBase.dataDirectory().toPath().resolve("configs");
        var files = ConfigFiles.find(FILE_NAME, sources, folder, problems);
        var definitions = load(files, problems, message -> log.info("[Scripts] %s", message));
        if (!ModBase.proxy().isRunningAsServer()) {
            BiomeMatcher.defineScripts(definitions, problems);
            ExpressionEngine.instance().defineScripts(definitions, problems);
        }
        log.info("[Scripts] %d script definitions loaded from %d files", definitions.definitions().size(), files.size());
    }

    /**
     * The definitions in the files, merged: each problem is described to {@code problems}, and each definition that
     * replaces another to {@code replaced}, naming the namespaces whose files they are in
     */
    public static ScriptDefinitions load(Collection<ConfigFile> files, Consumer<String> problems, Consumer<String> replaced) {
        // Files in our namespace first (the mod's own, then resource packs', then the config folder's), so the others
        // can replace ours
        var ordered = new ArrayList<>(files);
        ordered.sort(Comparator.comparing(file -> !file.namespace().equals("dsurround")));
        Map<String, Definition> merged = new LinkedHashMap<>();
        for (var file : ordered) {
            var source = "[" + file.namespace() + "] " + FILE_NAME;
            JsonElement content = ConfigReader.parse(file, problems);
            if (content == null)
                continue;
            if (!(content instanceof JsonObject)) {
                problems.accept(source + ": not an object of sections");
                continue;
            }
            JsonObject root = (JsonObject) content;
            for (var section : root.entrySet()) {
                if (section.getKey().startsWith("_"))
                    continue;
                var kind = switch (section.getKey()) {
                    case "constants" -> Section.CONSTANT;
                    case "biome" -> Section.BIOME;
                    case "conditions" -> Section.CONDITIONS;
                    default -> null;
                };
                if (kind == null) {
                    problems.accept(String.format("%s: unknown section '%s' (constants, biome or conditions)", source, section.getKey()));
                    continue;
                }
                if (!(section.getValue() instanceof JsonObject)) {
                    problems.accept(String.format("%s: '%s' is not an object of names", source, section.getKey()));
                    continue;
                }
                JsonObject entries = (JsonObject) section.getValue();
                for (var entry : entries.entrySet()) {
                    var name = entry.getKey();
                    if (name.startsWith("_"))
                        continue;
                    var definition = definition(kind, name, entry.getValue(), source, problems);
                    if (definition == null)
                        continue;
                    var key = definition.name().toLowerCase(Locale.ROOT);
                    var earlier = merged.remove(key);
                    if (earlier != null && !earlier.source().equals(source))
                        replaced.accept(String.format("%s from %s replaces the %s from %s", definition.name(), source, earlier.section(), earlier.source()));
                    merged.put(key, definition);
                }
            }
        }
        var byName = new LinkedHashMap<String, Definition>();
        for (var definition : merged.values())
            byName.put(definition.name(), definition);
        return new ScriptDefinitions(byName);
    }

    private static Definition definition(Section kind, String name, JsonElement value, String source, Consumer<String> problems) {
        if (!ScriptDefinitions.isValidName(name)) {
            problems.accept(String.format("%s: '%s' can't be a name: a letter or underscore, then letters, digits and underscores (no 'def.')", source, name));
            return null;
        }
        var fullName = ScriptDefinitions.fullName(name);
        if (kind == Section.CONSTANT) {
            Object constant = null;
            if (value.isJsonPrimitive()) {
                var primitive = value.getAsJsonPrimitive();
                if (primitive.isBoolean())
                    constant = primitive.getAsBoolean();
                else if (primitive.isNumber())
                    constant = primitive.getAsDouble();
                else if (primitive.isString())
                    constant = primitive.getAsString();
            }
            if (constant == null || constant instanceof Double && !Double.isFinite((Double) constant)) {
                problems.accept(String.format("%s: constant %s must be true or false, a number, or a string", source, fullName));
                return null;
            }
            return new Definition(fullName, kind, constant, source);
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().trim().isEmpty()) {
            problems.accept(String.format("%s: %s must be an expression, in a string", source, fullName));
            return null;
        }
        return new Definition(fullName, kind, value.getAsString(), source);
    }
}
