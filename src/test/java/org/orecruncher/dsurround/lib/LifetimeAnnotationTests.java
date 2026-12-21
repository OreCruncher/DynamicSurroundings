// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.orecruncher.dsurround.ModInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every long-lived collection field says how long what it holds lives ({@link Lifetime}): each static one, and each
 * of an effect handler's (one for the game). Read from the compiled classes, without loading them. The development
 * bench, left out of the published jar, isn't held to it.
 */
class LifetimeAnnotationTests {

    private static final String ANNOTATION = Type.getDescriptor(Lifetime.class);
    // A collection by its declared type: java.util's and its concurrent ones, fastutil's, Guava's mutable ones, and
    // OreLib's
    private static final Pattern COLLECTION = Pattern.compile("L(java/util/([\\w$]+/)*[\\w$]*(Map|List|Set|Collection|Deque|Queue)"
            + "|it/unimi/dsi/fastutil/.*|com/google/common/collect/(?!Immutable).*|org/orecruncher/lib/collections/.*);");
    private static final String HANDLER_BASE = "org/orecruncher/dsurround/client/handlers/EffectHandlerBase";

    @Test
    void everyLongLivedCollectionSaysItsLifetime() throws Exception {
        final Map<String, ClassNode> classes = classes();
        final List<String> missing = new ArrayList<>();
        final List<String> unexplained = new ArrayList<>();
        for (final ClassNode c : classes.values()) {
            if (c.name.contains("/bench/"))
                continue;
            final boolean handler = isHandler(c, classes);
            for (final FieldNode f : c.fields) {
                if ((f.access & Opcodes.ACC_SYNTHETIC) != 0 || !COLLECTION.matcher(f.desc).matches())
                    continue;
                if ((f.access & Opcodes.ACC_STATIC) == 0 && !handler)
                    continue;
                final String where = c.name.replace("org/orecruncher/dsurround/", "").replace('/', '.') + "." + f.name;
                final AnnotationNode lifetime = lifetimeOf(f);
                if (lifetime == null) {
                    missing.add(where);
                    continue;
                }
                final String scope = value(lifetime, "value");
                final String note = value(lifetime, "note");
                if ("BOUNDED".equals(scope) && (note == null || note.trim().isEmpty()))
                    unexplained.add(where + " (BOUNDED: say how)");
            }
        }
        missing.sort(null);
        assertTrue(missing.isEmpty(), "long-lived collections without @Lifetime (" + missing.size() + "):\n  "
                + String.join("\n  ", missing));
        assertTrue(unexplained.isEmpty(), String.join("\n", unexplained));
    }

    @Test
    void anUnmarkedStaticMapIsFound() {
        final ClassNode c = new ClassNode();
        c.name = "org/orecruncher/dsurround/Planted";
        final FieldNode f = new FieldNode(Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE, "CACHE", "Ljava/util/Map;", null, null);
        assertTrue(COLLECTION.matcher(f.desc).matches());
        assertNull(lifetimeOf(f));
        assertTrue(COLLECTION.matcher("Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;").matches());
        assertTrue(COLLECTION.matcher("Ljava/util/concurrent/ConcurrentHashMap;").matches());
        assertFalse(COLLECTION.matcher("Lcom/google/common/collect/ImmutableList;").matches(), "immutable: nothing grows");
        assertFalse(COLLECTION.matcher("Ljava/lang/String;").matches());
    }

    private static AnnotationNode lifetimeOf(final FieldNode f) {
        for (final List<AnnotationNode> list : new List[] { f.invisibleAnnotations, f.visibleAnnotations })
            if (list != null)
                for (final AnnotationNode a : list)
                    if (ANNOTATION.equals(a.desc))
                        return a;
        return null;
    }

    private static String value(final AnnotationNode a, final String name) {
        if (a.values == null)
            return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2)
            if (name.equals(a.values.get(i))) {
                final Object v = a.values.get(i + 1);
                return v instanceof String[] ? ((String[]) v)[1] : String.valueOf(v);
            }
        return null;
    }

    private static boolean isHandler(final ClassNode c, final Map<String, ClassNode> classes) {
        for (ClassNode k = c; k != null; k = classes.get(k.superName))
            if (HANDLER_BASE.equals(k.superName))
                return true;
        return false;
    }

    private static Map<String, ClassNode> classes() throws IOException, java.net.URISyntaxException {
        final Path root = Paths.get(ModInfo.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        final Map<String, ClassNode> classes = new HashMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (final Path p : (Iterable<Path>) files.filter(x -> x.toString().endsWith(".class"))::iterator) {
                final ClassNode c = new ClassNode();
                new ClassReader(Files.readAllBytes(p)).accept(c, ClassReader.SKIP_CODE);
                classes.put(c.name, c);
            }
        }
        assertTrue(classes.size() > 100, "the mod's classes, from " + root);
        return classes;
    }
}
