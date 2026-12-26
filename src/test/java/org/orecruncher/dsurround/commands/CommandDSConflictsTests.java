// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/commands/handlers/ConflictsCommandHandlerTests.java @ 9b47be8543
// 26.x not taken: f8271f30fc its shader pack test reads 26.x's Configuration; ours checks the en_us keys and the message order
// 26.x not taken: 955eb4df came from this line: 26.x's copy reads newer Minecraft's chat components
// 26.x not taken: 9b47be85 its overrides go through 26.x's Configuration: ours are tested by the button and list tests here

package org.orecruncher.dsurround.commands;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ShaderPackFeature;
import org.orecruncher.dsurround.mixinutils.OptionalHook;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What /dsconflicts says: each part after its heading, or that nothing is off
 */
public class CommandDSConflictsTests {

    private static final List<String> NONE = Collections.emptyList();

    private static List<String> keys(List<ITextComponent> messages) {
        return messages.stream().map(m -> ((TextComponentTranslation) m).getKey()).collect(Collectors.toList());
    }

    @Test
    void nothingOffSaysSo() {
        assertEquals(Collections.singletonList("dsurround.command.dsconflicts.none"),
                keys(CommandDSConflicts.messages(Collections.emptyList(), NONE, null, NONE, NONE)));
    }

    @Test
    void aMissingHookAloneComesUnderTheHeading() {
        assertEquals(Arrays.asList("dsurround.command.dsconflicts.header", "dsurround.command.dsconflicts.hook"),
                keys(CommandDSConflicts.messages(Collections.emptyList(),
                        Collections.singletonList("dsurround.hook.death_mist"), null, NONE, NONE)));
    }

    @Test
    void aShaderPackWithNothingSwitchedOnStillSaysItIsInUse() {
        assertEquals(Collections.singletonList("dsurround.command.dsconflicts.shader_pack"),
                keys(CommandDSConflicts.messages(Collections.emptyList(), NONE, NONE, NONE, NONE)));
    }

    @Test
    void eachPartComesAfterItsHeading() {
        List<ITextComponent> messages = CommandDSConflicts.messages(
                Collections.singletonList(new CommandDSConflicts.Conflict("dsurround.conflict.music_manager", "actualmusic")),
                Collections.singletonList("dsurround.hook.sound_pruning"),
                Collections.singletonList("dsurround.shader_pack.ground_fog"),
                Collections.singletonList("The aurora couldn't be drawn"),
                Collections.singletonList("Handler [Fog] failed; it still runs"));
        assertEquals(Arrays.asList(
                "dsurround.command.dsconflicts.header", "dsurround.command.dsconflicts.entry",
                "dsurround.command.dsconflicts.hook",
                "dsurround.command.dsconflicts.shader_pack", "dsurround.command.dsconflicts.shader_pack_entry",
                "dsurround.command.dsconflicts.failed", "dsurround.command.dsconflicts.line",
                "dsurround.command.dsconflicts.errors", "dsurround.command.dsconflicts.line"), keys(messages));
        TextComponentTranslation entry = (TextComponentTranslation) messages.get(1);
        assertEquals("dsurround.conflict.music_manager", ((TextComponentTranslation) entry.getFormatArgs()[0]).getKey());
        assertEquals("actualmusic", entry.getFormatArgs()[1]);
    }

    @Test
    void aConflictThatCanUseItsOwnSettingCarriesAButtonThatChangesIt() {
        ITextComponent off = CommandDSConflicts.entry(new CommandDSConflicts.Conflict("dsurround.conflict.beach_waves",
                "livinghorizons", "beach_waves", false));
        assertEquals("dsurround.command.dsconflicts.entry", ((TextComponentTranslation) off).getKey());
        ITextComponent button = off.getSiblings().get(off.getSiblings().size() - 1);
        assertEquals("dsurround.command.dsconflicts.use_ours", ((TextComponentTranslation) button).getKey());
        assertEquals("/dsconflicts override beach_waves true", button.getStyle().getClickEvent().getValue());

        ITextComponent on = CommandDSConflicts.entry(new CommandDSConflicts.Conflict("dsurround.conflict.beach_waves",
                "livinghorizons", "beach_waves", true));
        assertEquals("dsurround.command.dsconflicts.overridden", ((TextComponentTranslation) on).getKey());
        ITextComponent back = on.getSiblings().get(on.getSiblings().size() - 1);
        assertEquals("dsurround.command.dsconflicts.stand_aside", ((TextComponentTranslation) back).getKey());
        assertEquals("/dsconflicts override beach_waves false", back.getStyle().getClickEvent().getValue());
    }

    @Test
    void aConflictThatCantHasNoButton() {
        ITextComponent line = CommandDSConflicts.entry(new CommandDSConflicts.Conflict("dsurround.conflict.music_manager",
                "actualmusic"));
        assertTrue(line.getSiblings().isEmpty());
        assertTrue(CommandDSConflicts.overridable().contains("beach_waves"));
        for (FeatureConflict conflict : FeatureConflict.values())
            assertEquals(conflict.overriding() != FeatureConflict.Overriding.NEVER,
                    CommandDSConflicts.overridable().contains(conflict.id()), conflict.name());
    }

    @Test
    void anOverrideIsPutInOrTakenOutAndTheRestKept() {
        String[] list = { "someone_elses", " Beach_Waves ", "" };
        assertEquals(Arrays.asList("someone_elses"),
                Arrays.asList(org.orecruncher.dsurround.client.gui.ConflictOverrides.with(list, "beach_waves", false)));
        assertEquals(Arrays.asList("someone_elses", "beach_waves"),
                Arrays.asList(org.orecruncher.dsurround.client.gui.ConflictOverrides.with(list, "beach_waves", true)));
    }

    @Test
    void everyFeatureAndCommandLineHasItsText() throws IOException {
        Set<String> keys = new HashSet<>();
        for (String line : Files.readAllLines(Paths.get("src/main/resources/assets/dsurround/lang/en_us.lang"),
                StandardCharsets.UTF_8)) {
            int eq = line.indexOf('=');
            if (eq > 0 && !line.startsWith("#"))
                keys.add(line.substring(0, eq));
        }
        for (FeatureConflict conflict : FeatureConflict.values())
            assertTrue(keys.contains(conflict.translationKey()), conflict.translationKey());
        for (ShaderPackFeature feature : ShaderPackFeature.values())
            assertTrue(keys.contains(feature.translationKey()), feature.translationKey());
        for (OptionalHook hook : OptionalHook.values())
            assertTrue(keys.contains(hook.translationKey()), hook.translationKey());
        for (String part : new String[] { "header", "entry", "hook", "none", "shader_pack", "shader_pack_entry", "failed",
                "errors", "line", "overridden", "use_ours", "stand_aside", "override.on", "override.off", "override.unknown" })
            assertTrue(keys.contains("dsurround.command.dsconflicts." + part), part);
    }
}
