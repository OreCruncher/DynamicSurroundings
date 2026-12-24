// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/mixinutils/OptionalHookTests.java @ bfd6bb0f08
// 26.x not taken: 5bc466472d its MixinExtras bridge and @WrapMethod cases: this line's mixins use neither
// 26.x not taken: f188744e NeoForge's additional section geometry is newer Minecraft's
// 26.x not taken: b7990fca every optional injection is held to the list here by reading the mixins' sources (everyOptionalInjectionIsAHook), not the mixin config's classes

package org.orecruncher.dsurround.mixinutils;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The optional hooks' list matches the mixins, and a hook is found applied only where its handler is called
 */
public class OptionalHookTests {

    private static final Path MIXINS = Paths.get("src/main/java/org/orecruncher/dsurround/mixins");
    // An optional injection's handler: the first method declared after "require = 0", whatever its name (one named
    // dsurround_ rather than dsurround$ went unseen while this looked for the prefix)
    private static final Pattern OPTIONAL = Pattern.compile("require\\s*=\\s*0.*?[\\w$<>\\[\\]]+\\s+([\\w$]+)\\s*\\(", Pattern.DOTALL);

    private static ClassNode mixin(String name) throws IOException {
        try (InputStream in = OptionalHookTests.class.getResourceAsStream(
                "/" + (OptionalHook.MIXIN_PACKAGE + name).replace('.', '/') + ".class")) {
            assertNotNull(in, "no mixin " + name);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            return node;
        }
    }

    @Test
    void eachHandlerIsInItsMixin() throws IOException {
        for (OptionalHook hook : OptionalHook.values())
            for (OptionalHook.Site site : hook.sites()) {
                boolean found = false;
                for (MethodNode method : mixin(site.mixin).methods)
                    found |= method.name.equals(site.handler);
                assertTrue(found, hook + ": no " + site.handler + " in " + site.mixin);
            }
    }

    @Test
    void everyOptionalInjectionIsAHook() throws IOException {
        Set<String> listed = new HashSet<>();
        for (OptionalHook hook : OptionalHook.values())
            for (OptionalHook.Site site : hook.sites())
                listed.add(site.mixin + "." + site.handler);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(MIXINS, "*.java")) {
            for (Path file : files) {
                String mixin = file.getFileName().toString().replace(".java", "");
                Matcher m = OPTIONAL.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
                while (m.find()) {
                    assertTrue(m.group(1).startsWith("dsurround$"),
                            mixin + "." + m.group(1) + " is optional (require = 0) but not named dsurround$...");
                    assertTrue(listed.contains(mixin + "." + m.group(1)),
                            mixin + "." + m.group(1) + " is optional (require = 0) but not in OptionalHook");
                }
            }
        }
    }

    private static ClassNode target(String... calls) {
        ClassNode node = new ClassNode();
        node.name = "net/minecraft/Target";
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        for (String call : calls)
            method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, call, "()V", false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(method);
        return node;
    }

    @Test
    void aHandlerIsCalledByItsNameOrAsMixinRenamedIt() {
        assertTrue(OptionalHook.calls(target("dsurround$displayTick"), "dsurround$displayTick"));
        assertTrue(OptionalHook.calls(target("modify$zzb000$dsurround$displayTick"), "dsurround$displayTick"));
        assertFalse(OptionalHook.calls(target("dsurround$other"), "dsurround$displayTick"));
        assertFalse(OptionalHook.calls(target(), "dsurround$displayTick"), "merged but never called: missing");
    }

    @Test
    void aHookIsMissingIfAnyHandlerIsntCalledAndUnknownUntilItsClassIsSeen() {
        assertEquals(OptionalHook.Status.APPLIED, OptionalHook.statusOf(OptionalHook.SEASONAL_COLORS, site -> true));
        assertEquals(OptionalHook.Status.MISSING, OptionalHook.statusOf(OptionalHook.SEASONAL_COLORS,
                site -> !site.handler.equals("dsurround$colorEnds")));
        assertEquals(OptionalHook.Status.UNKNOWN, OptionalHook.statusOf(OptionalHook.SEASONAL_COLORS, site -> null));
    }
}
