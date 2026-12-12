// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import org.orecruncher.dsurround.lib.resources.ConfigFile;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads config files (dsconfigs) as the 26.x line does: lenient JSON, so {@code //} comments are allowed, and a list
 * file's entries each on its own, so a bad entry costs only itself and the rest of the file is kept (26.x's codecs'
 * resultOrPartial). Each problem is described, naming the file.
 */
public final class ConfigReader {

    private static final Gson GSON = new Gson();

    private ConfigReader() {
    }

    /**
     * A file's JSON, or null (described) if it can't be read
     */
    @Nullable
    public static JsonElement parse(@Nonnull ConfigFile file, @Nonnull Consumer<String> problems) {
        try {
            JsonReader reader = new JsonReader(new StringReader(file.text()));
            reader.setLenient(true);
            return new JsonParser().parse(reader);
        } catch (RuntimeException e) {
            problems.accept(file + ": not read: " + e.getMessage());
            return null;
        }
    }

    /**
     * A list file's entries, each read as a {@code type}; one that can't be is described and left out
     */
    @Nonnull
    public static <T> List<T> list(@Nonnull ConfigFile file, @Nonnull Class<T> type, @Nonnull Consumer<String> problems) {
        List<T> entries = new ArrayList<>();
        JsonElement root = parse(file, problems);
        if (root == null)
            return entries;
        if (!root.isJsonArray()) {
            problems.accept(file + ": not a list of entries");
            return entries;
        }
        JsonArray array = root.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            try {
                T entry = GSON.fromJson(array.get(i), type);
                if (entry != null)
                    entries.add(entry);
            } catch (RuntimeException e) {
                problems.accept(String.format("%s: entry %d left out: %s", file, i + 1, e.getMessage()));
            }
        }
        return entries;
    }
}
