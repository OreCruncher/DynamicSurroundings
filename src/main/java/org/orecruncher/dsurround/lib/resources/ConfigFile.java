// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.resources;

import javax.annotation.Nonnull;

/**
 * A config file found ({@link ConfigFiles}): the namespace whose dsconfigs folder it is in, where it came from (for
 * the log: a mod jar, a resource pack, the config folder), and its text
 */
public final class ConfigFile {

    private final String namespace;
    private final String source;
    private final String text;

    public ConfigFile(@Nonnull String namespace, @Nonnull String source, @Nonnull String text) {
        this.namespace = namespace;
        this.source = source;
        this.text = text;
    }

    @Nonnull
    public String namespace() {
        return this.namespace;
    }

    @Nonnull
    public String source() {
        return this.source;
    }

    @Nonnull
    public String text() {
        return this.text;
    }

    @Override
    public String toString() {
        return "[" + this.namespace + "] from " + this.source;
    }
}
