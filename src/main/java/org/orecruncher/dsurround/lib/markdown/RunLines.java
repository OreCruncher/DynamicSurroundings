// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.markdown;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Lays {@link Run}s out in lines of a width, as newer Minecraft's font splits a component (the 26.x line's text
 * panel has the game do it): words wrap whole (one going on across runs, "**bold**ly", too), a word wider than a line is cut where it fills it, spaces where a line
 * wraps are dropped, and a newline always ends a line. Each line holds pieces, a run's text at an x, for the font to
 * draw and the mouse to be found over. Widths come from the font, given the run's formatting codes and the text
 * (bold is wider), so nothing here needs the game.
 */
public final class RunLines {

    private RunLines() {
    }

    /**
     * @param runs    the document, in reading order
     * @param width   the line's width, at least 1
     * @param widthOf the font's width of a string with formatting codes
     */
    public static List<Line> layout(List<Run> runs, int width, ToIntFunction<String> widthOf) {
        var builder = new Builder(Math.max(1, width), widthOf);
        for (Run run : runs)
            builder.add(run);
        return builder.finish();
    }

    private static final class Builder {
        private final int width;
        private final ToIntFunction<String> widthOf;
        private final List<Line> lines = new ArrayList<>();
        private List<Piece> line = new ArrayList<>();
        private int x;

        Builder(int width, ToIntFunction<String> widthOf) {
            this.width = width;
            this.widthOf = widthOf;
        }

        void add(Run run) {
            String text = run.text();
            int i = 0;
            while (i < text.length()) {
                char c = text.charAt(i);
                if (c == '\n') {
                    this.endLine();
                    i++;
                    continue;
                }
                boolean space = c == ' ';
                int end = i + 1;
                while (end < text.length() && text.charAt(end) != '\n' && (text.charAt(end) == ' ') == space)
                    end++;
                String chunk = text.substring(i, end);
                if (space)
                    this.spaces(run, chunk);
                else
                    this.word(run, chunk);
                i = end;
            }
        }

        private int measure(Run run, String text) {
            return this.widthOf.applyAsInt(run.formatting() + text);
        }

        private void spaces(Run run, String chunk) {
            int w = this.measure(run, chunk);
            if (this.x + w <= this.width)
                this.put(run, chunk, w);
            else
                // The line wraps here, and the spaces go with it
                this.endLine();
        }

        private void word(Run run, String chunk) {
            int w = this.measure(run, chunk);
            if (this.x + w <= this.width) {
                this.put(run, chunk, w);
                return;
            }
            if (this.x > 0) {
                // The word may have begun in the run before ("**bold**ly"): its start goes down with it when the
                // whole fits on a line, rather than the line wrapping inside the word
                var carried = this.wordBegun();
                int carriedWidth = 0;
                for (Piece piece : carried)
                    carriedWidth += this.measure(piece.run, piece.text);
                if (carried.isEmpty() || carriedWidth + w > this.width) {
                    this.wrap();
                } else {
                    this.dropWordBegun(carried);
                    this.wrap();
                    for (Piece piece : carried)
                        this.put(piece.run, piece.text, this.measure(piece.run, piece.text));
                }
            }
            if (this.x + w <= this.width) {
                this.put(run, chunk, w);
                return;
            }
            // Wider than a whole line: as much as fits on each, at least a character
            String rest = chunk;
            while (!rest.isEmpty()) {
                int n = 1;
                while (n < rest.length() && this.x + this.measure(run, rest.substring(0, n + 1)) <= this.width)
                    n++;
                String part = rest.substring(0, n);
                this.put(run, part, this.measure(run, part));
                rest = rest.substring(n);
                if (!rest.isEmpty())
                    this.endLine();
            }
        }

        /**
         * The end of the line after its last space, as pieces in order, where a space comes before it on the line:
         * the start of a word another run goes on with. Empty when the line ends in a space, or is one word
         */
        private List<Piece> wordBegun() {
            var begun = new ArrayList<Piece>();
            for (int i = this.line.size() - 1; i >= 0; i--) {
                var piece = this.line.get(i);
                int space = piece.text.lastIndexOf(' ');
                if (space < 0) {
                    begun.add(0, piece);
                    continue;
                }
                if (space < piece.text.length() - 1)
                    begun.add(0, new Piece(piece.run, piece.text.substring(space + 1), 0, 0));
                return begun;
            }
            return Collections.emptyList();
        }

        /**
         * Takes {@link #wordBegun()}'s pieces off the end of the line
         */
        private void dropWordBegun(List<Piece> begun) {
            for (int n = begun.size() - 1; n >= 0; n--) {
                int last = this.line.size() - 1;
                var piece = this.line.get(last);
                String left = piece.text.substring(0, piece.text.length() - begun.get(n).text.length());
                if (left.isEmpty())
                    this.line.remove(last);
                else
                    this.line.set(last, new Piece(piece.run, left, piece.x, this.measure(piece.run, left)));
            }
        }

        private void put(Run run, String text, int w) {
            int last = this.line.size() - 1;
            if (last >= 0 && this.line.get(last).run == run) {
                // The same run goes on: one piece, measured whole
                var piece = this.line.get(last);
                String joined = piece.text + text;
                this.line.set(last, new Piece(run, joined, piece.x, this.measure(run, joined)));
                this.x = piece.x + this.line.get(last).width;
            } else {
                this.line.add(new Piece(run, text, this.x, w));
                this.x += w;
            }
        }

        /**
         * Ends the line where a word doesn't fit, leaving the spaces before it off its end
         */
        private void wrap() {
            while (!this.line.isEmpty()) {
                int last = this.line.size() - 1;
                var piece = this.line.get(last);
                String trimmed = trimEnd(piece.text);
                if (trimmed.isEmpty()) {
                    this.line.remove(last);
                    continue;
                }
                if (trimmed.length() != piece.text.length())
                    this.line.set(last, new Piece(piece.run, trimmed, piece.x, this.measure(piece.run, trimmed)));
                break;
            }
            this.endLine();
        }

        private void endLine() {
            this.lines.add(new Line(this.line));
            this.line = new ArrayList<>();
            this.x = 0;
        }

        List<Line> finish() {
            if (!this.line.isEmpty())
                this.endLine();
            return Collections.unmodifiableList(this.lines);
        }

        private static String trimEnd(String text) {
            int end = text.length();
            while (end > 0 && text.charAt(end - 1) == ' ')
                end--;
            return text.substring(0, end);
        }
    }

    /**
     * One line: its pieces, left to right
     */
    public static final class Line {
        private final List<Piece> pieces;

        Line(List<Piece> pieces) {
            this.pieces = Collections.unmodifiableList(pieces);
        }

        public List<Piece> pieces() {
            return this.pieces;
        }

        /**
         * The piece at {@code x} from the line's start, or null if none is there
         */
        @Nullable
        public Piece at(int x) {
            for (Piece piece : this.pieces)
                if (x >= piece.x && x < piece.x + piece.width)
                    return piece;
            return null;
        }

        public String text() {
            var sb = new StringBuilder();
            for (Piece piece : this.pieces)
                sb.append(piece.text);
            return sb.toString();
        }

        @Override
        public String toString() {
            return this.text();
        }
    }

    /**
     * A run's text on a line, starting {@code x} from the line's start
     */
    public static final class Piece {
        private final Run run;
        private final String text;
        private final int x;
        private final int width;

        Piece(Run run, String text, int x, int width) {
            this.run = run;
            this.text = text;
            this.x = x;
            this.width = width;
        }

        public Run run() {
            return this.run;
        }

        public String text() {
            return this.text;
        }

        public int x() {
            return this.x;
        }

        public int width() {
            return this.width;
        }

        /**
         * What the font draws: the run's formatting codes, then the text
         */
        public String drawn() {
            return this.run.formatting() + this.text;
        }
    }
}
