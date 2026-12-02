// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/RedactionTests.java @ 16342951a7
// 26.x package: not followed (lib/profiling holds the generic part of the profiling, nothing from the mod in it)

package org.orecruncher.dsurround.lib.profiling;

import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that the player's folders are overwritten in a recording, in every form and encoding they may be written in,
 * without the file changing its length or becoming unreadable.
 */
public class RedactionTests {

    @TempDir
    Path folder;

    // A character array as JFR writes one: each character a variable-length number, seven bits a byte
    private static byte[] varints(String text) {
        var out = new ByteArrayOutputStream();
        for (int i = 0; i < text.length(); i++) {
            int c = text.charAt(i);
            while (c >= 0x80) {
                out.write((c & 0x7F) | 0x80);
                c >>>= 7;
            }
            out.write(c);
        }
        return out.toByteArray();
    }

    private static int count(byte[] data, byte[] find) {
        int n = 0;
        outer: for (int i = 0; i + find.length <= data.length; i++) {
            for (int j = 0; j < find.length; j++)
                if (data[i + j] != find[j])
                    continue outer;
            n++;
        }
        return n;
    }

    private static String stars(final int n) {
        final char[] c = new char[n];
        Arrays.fill(c, '*');
        return new String(c);
    }

    private static void write(final ByteArrayOutputStream out, final byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }

    @Test
    public void theAccountsNameIsStarredInEachForm() {
        var forms = Redaction.replacements("C:\\Users\\tedjk\\");
        assertEquals("C:\\Users\\*****", forms.get("C:\\Users\\tedjk"));
        assertEquals("C:/Users/*****", forms.get("C:/Users/tedjk"));
        var spaced = Redaction.replacements("/home/Jo Smith");
        assertEquals("/home/** *****", spaced.get("/home/Jo Smith"));
        assertEquals("/home/**%20*****", spaced.get("/home/Jo%20Smith"));
    }

    @Test
    public void aHomeThatNamesNoOneIsLeft() {
        assertTrue(Redaction.replacements(null).isEmpty());
        assertTrue(Redaction.replacements("/").isEmpty());
        assertTrue(Redaction.replacements("/u").isEmpty());
    }

    @Test
    public void aStandInTakesAsManyBytesInEachEncoding() {
        // ASCII, Latin-1, Latin Extended, Greek, Devanagari, CJK
        for (final String name : new String[] { "tedjk", "Jos\u00e9", "\u0141ukasz", "\u1f08\u03bb\u03ad\u03be",
                "\u0935\u093f\u091c\u092f", "\u660e\u7f8e", "\ud55c\uad6d" }) {
            final String stars = Redaction.star(name);
            assertEquals(name.getBytes(StandardCharsets.UTF_8).length, stars.getBytes(StandardCharsets.UTF_8).length,
                    name);
            assertEquals(varints(name).length, varints(stars).length, name);
        }
    }

    @Test
    public void everyEncodingIsOverwritten() {
        final String home = "C:/Users/Jos\u00e9";
        var url = "file:///" + home + "/game/mods/dsurround.jar";
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, new byte[] { 1, 2, 3 });
        write(out, url.getBytes(StandardCharsets.ISO_8859_1));
        write(out, url.getBytes(StandardCharsets.UTF_8));
        write(out, varints(url));
        final byte[] data = out.toByteArray();
        int length = data.length;

        assertEquals(3, Redaction.redact(data, Redaction.replacements(home)));
        assertEquals(length, data.length);
        assertEquals(0, count(data, home.getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(0, count(data, home.getBytes(StandardCharsets.UTF_8)));
        assertEquals(0, count(data, varints(home)));
        // The rest of the path is left
        assertEquals(3, count(data, "/game/mods/dsurround.jar".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    public void aRedactedRecordingStillReads() throws Exception {
        // Overwrite something certain to be in any recording, a package name, and read every event back
        var file = this.folder.resolve("test.jfr");
        FlightRecording.record(file, Duration.ofSeconds(1), "dsurround.", Collections.emptyList(), () -> {
        });
        final long before = Files.size(file);
        final byte[] data = Files.readAllBytes(file);
        assertTrue(Redaction.redact(data, Redaction.replacements(null, Collections.singletonList("java/lang"))) > 0);
        Files.write(file, data);
        assertEquals(before, Files.size(file));
        int events = 0;
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents()) {
                recording.readEvent();
                events++;
            }
        }
        assertTrue(events > 0);
    }

    @Test
    public void aCodeLocationsFolderIsFoundInEachScheme() {
        assertEquals("C:/Games/My%20Pack/mods",
                Redaction.folderOf(URI.create("file:///C:/Games/My%20Pack/mods/sodium.jar")));
        assertEquals("home/bob/.minecraft/mods",
                Redaction.folderOf(URI.create("jar:file:///home/bob/.minecraft/mods/b.jar!/")));
        assertNull(Redaction.folderOf(URI.create("jrt:/java.base")));
    }

    @Test
    public void theGamesFolderIsStarredLeavingTheJarsName() {
        // A game kept outside the home folder, the pack's name in its path
        var url = "file:///D:/Games/Instances/Bob's SMP Pack/mods/sodium.jar";
        var data = url.getBytes(StandardCharsets.UTF_8);
        final Map<String, String> replacements = Redaction.replacements("C:\\Users\\bob",
                Collections.singletonList("D:\\Games\\Instances\\Bob's SMP Pack"));
        assertTrue(Redaction.redact(data, replacements) > 0);
        // Starred whole, its separators too: not even how deep it is or how long its names are is left
        assertEquals("file:///" + stars("D:/Games/Instances/Bob's SMP Pack".length()) + "/mods/sodium.jar",
                new String(data, StandardCharsets.UTF_8));
        // The percent-encoded form, as a URL writes it
        final byte[] encoded = "file:///D:/Games/Instances/Bob's%20SMP%20Pack/mods/sodium.jar"
                .getBytes(StandardCharsets.UTF_8);
        Redaction.redact(encoded, replacements);
        assertFalse(new String(encoded, StandardCharsets.UTF_8).contains("SMP"));
    }

    @Test
    public void aFolderInsideAnotherIsRedactedWhole() {
        final Map<String, String> replacements = Redaction.replacements("C:\\Users\\bob",
                Collections.singletonList("C:\\Users\\bob\\curseforge\\My Pack"));
        var data = "C:/Users/bob/curseforge/My Pack/mods/a.jar".getBytes(StandardCharsets.UTF_8);
        Redaction.redact(data, replacements);
        assertEquals(stars("C:/Users/bob/curseforge/My Pack".length()) + "/mods/a.jar",
                new String(data, StandardCharsets.UTF_8));
    }

    @Test
    public void aHomeFolderWrittenAnotherWayIsStarred() {
        for (final String path : new String[] { "C:/Users/JOHNSM~1/AppData/Local/Temp/1.jar",
                "c:\\users\\bob\\game\\a.jar", "file:///home/Jos%C3%A9/game/a.jar", "C:\\USERS\\Bob\\x" }) {
            var data = path.getBytes(StandardCharsets.UTF_8);
            assertEquals(1, Redaction.redactHomes(data), path);
            var redacted = new String(data, StandardCharsets.UTF_8);
            assertFalse(redacted.contains("JOHNSM") || redacted.contains("bob") || redacted.contains("Bob")
                    || redacted.contains("Jos"), redacted);
            assertEquals(path.length(), redacted.length());
        }
        // Only the name: the folders past it are left, and so is a path with no home folder in it
        var data = "C:/Users/bob/game/a.jar".getBytes(StandardCharsets.UTF_8);
        Redaction.redactHomes(data);
        assertEquals("C:/Users/***/game/a.jar", new String(data, StandardCharsets.UTF_8));
        assertEquals(0, Redaction.redactHomes("D:/Games/users.txt".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void theGamesFolderAndTheClassPathArePrivate() {
        assertTrue(Redaction.privateFolders().contains(System.getProperty("user.dir")));
        // The folder of a jar on the class path (the tests' own dependencies)
        final String classPath = System.getProperty("java.class.path");
        final String first = classPath.split(java.io.File.pathSeparator)[0];
        assertTrue(Redaction.privateFolders()
                .contains(new java.io.File(first).getAbsoluteFile().getParent()));
    }
}
