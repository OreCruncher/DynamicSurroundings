package org.orecruncher.dsurround.client.handlers.effects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RLMixins (RLCraft's) "Chat Bubble Config (DSurroundings)" mixin, which is required: it shadows
 * {@code static void setTimers(String, int, int)} (missing, the game crashes at the main menu) and redirects a
 * {@code Translations.load(String, String[])} in the static initializer. Read from the class file, as Mixin sees it,
 * without initializing the class (it needs the game).
 */
class EntityChatLegacyHookTests {

    private static ClassNode entityChatEffect() throws IOException {
        try (InputStream in = EntityChatLegacyHookTests.class
                .getResourceAsStream("/org/orecruncher/dsurround/client/handlers/effects/EntityChatEffect.class")) {
            assertNotNull(in);
            final ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods)
            if (m.name.equals(name) && m.desc.equals(desc))
                return m;
        return null;
    }

    @Test
    void setTimersIsThere() throws IOException {
        final MethodNode setTimers = method(entityChatEffect(), "setTimers", "(Ljava/lang/String;II)V");
        assertNotNull(setTimers, "RLMixins shadows static void setTimers(String, int, int)");
        assertTrue((setTimers.access & Opcodes.ACC_STATIC) != 0, "static, as its shadow is");
    }

    @Test
    void staticInitializerLoadsTranslations() throws IOException {
        final MethodNode clinit = method(entityChatEffect(), "<clinit>", "()V");
        assertNotNull(clinit);
        boolean found = false;
        for (AbstractInsnNode insn : clinit.instructions.toArray()) {
            if (insn instanceof MethodInsnNode) {
                final MethodInsnNode call = (MethodInsnNode) insn;
                found |= call.owner.equals("org/orecruncher/lib/Translations") && call.name.equals("load")
                        && call.desc.equals("(Ljava/lang/String;[Ljava/lang/String;)V");
            }
        }
        assertTrue(found, "RLMixins redirects Translations.load(String, String[]) in <clinit>");
    }
}
