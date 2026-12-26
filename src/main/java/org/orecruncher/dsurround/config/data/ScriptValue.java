// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;

/**
 * A value the 26.x line's configs give as a number or a script (an acoustic's volume, a biome's mood sound chance), as
 * the script it is: the number written as one, or the script as written
 */
public final class ScriptValue {

    private ScriptValue() {
    }

    /**
     * The value as a script, or null where none is given
     */
    @Nullable
    public static String text(@Nullable final JsonElement value) {
        if (value == null || value.isJsonNull())
            return null;
        if (value.isJsonPrimitive()) {
            final JsonPrimitive p = value.getAsJsonPrimitive();
            return p.isNumber() ? Double.toString(p.getAsDouble()) : p.getAsString();
        }
        return value.toString();
    }
}
