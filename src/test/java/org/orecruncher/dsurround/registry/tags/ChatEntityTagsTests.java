// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.tags;

import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityPig;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.effect.EntityChat;
import org.orecruncher.dsurround.testing.GameStandIn;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An entity tag named only by an entity_chat.json key ("#mypack:goblins") is read, as a block rule's "#tag" is: it
 * wasn't, and the mobs a pack put in it said nothing
 */
class ChatEntityTagsTests {

    static {
        GameStandIn.setUp();
    }

    private static final class Files implements ConfigFiles.Sources {
        final Map<String, Map<String, String>> files = new HashMap<>();

        Files add(String namespace, String path, String json) {
            this.files.computeIfAbsent(namespace, k -> new HashMap<>()).put(path, json);
            return this;
        }

        @Nonnull
        @Override
        public Iterable<String> namespaces() {
            return this.files.keySet();
        }

        @Nonnull
        @Override
        public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
            final String json = this.files.getOrDefault(namespace, Collections.emptyMap()).get(path);
            return json == null ? Collections.emptyList()
                    : Collections.singletonList(new ConfigFiles.Found("a jar", false, json));
        }

        @Override
        public boolean installed(@Nonnull String namespace) {
            return true;
        }
    }

    private static TagRegistry loaded(Files files) {
        final TagRegistry tags = new TagRegistry(problems -> files, null);
        GameStandIn.call(tags, "preInit");
        GameStandIn.call(tags, "postInit");
        return tags;
    }

    @Test
    void aTagAChatFileNamesIsRead() {
        final Files files = new Files()
                .add("mypack", ConfigFiles.FOLDER + "/" + EntityChat.FILE_NAME,
                        "{ \"#mypack:grunters\": { \"lines\": [[\"Oink.\", 1]] }, \"_comment\": \"x\","
                                + " \"minecraft:cow\": {}, \"# \": {} }")
                .add("mypack", TagResolver.filePath(TagResolver.ENTITY_TYPE, "mypack:grunters"),
                        "{\"values\": [\"minecraft:pig\"]}");
        assertEquals(Collections.singletonList("mypack:grunters"), TagRegistry.chatTags(files, null));
        final TagRegistry tags = loaded(files);
        assertTrue(tags.is("mypack:grunters", EntityPig.class));
        assertFalse(tags.is("mypack:grunters", EntityCreeper.class));
    }

    @Test
    void withoutTheChatFileItIsNot() {
        final TagRegistry tags = loaded(new Files().add("mypack",
                TagResolver.filePath(TagResolver.ENTITY_TYPE, "mypack:grunters"), "{\"values\": [\"minecraft:pig\"]}"));
        assertFalse(tags.is("mypack:grunters", EntityPig.class));
    }
}
