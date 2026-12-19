// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileMod.java @ 79daa1c5c1

package org.orecruncher.dsurround.profiling;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * An installed mod's id and version, for a profile ({@link ModEvent}): nothing else of it, and cleaned of anything
 * path-like, as a version string is the mod's to write. Uses nothing from {@code jdk.jfr}.
 */
final class ProfileMod {

    // The longest an id or version is kept
    static final int MAX_LENGTH = 64;

    final String id;
    final String version;

    ProfileMod(@Nonnull final String id, @Nonnull final String version) {
        this.id = id;
        this.version = version;
    }

    @Nonnull
    static List<ProfileMod> capture() {
        final Map<String, String> versions = new TreeMap<>();
        for (final ModContainer mod : Loader.instance().getActiveModList())
            versions.putIfAbsent(mod.getModId(), mod.getVersion());
        return of(versions);
    }

    @Nonnull
    static List<ProfileMod> of(@Nonnull final Map<String, String> versions) {
        return versions.entrySet().stream().map(e -> new ProfileMod(clean(e.getKey()), clean(e.getValue())))
                .sorted(Comparator.comparing((ProfileMod m) -> m.id)).collect(Collectors.toList());
    }

    /**
     * Printable ASCII only, no slashes or colons, at most {@link #MAX_LENGTH} characters; "?" for nothing
     */
    @Nonnull
    static String clean(@Nullable final String text) {
        if (text == null || text.trim().isEmpty())
            return "?";
        var cleaned = new StringBuilder(Math.min(text.length(), MAX_LENGTH));
        for (int i = 0; i < text.length() && cleaned.length() < MAX_LENGTH; i++) {
            char c = text.charAt(i);
            cleaned.append(c >= 0x20 && c < 0x7F && c != '/' && c != '\\' && c != ':' ? c : '?');
        }
        return cleaned.toString().trim();
    }
}
