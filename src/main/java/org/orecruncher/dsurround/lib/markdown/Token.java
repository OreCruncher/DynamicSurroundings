// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/Token.java @ 592a40e649

package org.orecruncher.dsurround.lib.markdown;

/**
 * A lexical token: a range of {@code source} plus an optional argument (the color text of a {@code <color:...>}
 * tag, or the level of a heading). A class, as the 26.x line's record can't be here.
 */
final class Token {

    private final TokenType type;
    private final int start;
    private final int end;
    private final CharSequence source;
    private final String argument;

    Token(TokenType type, int start, int end, CharSequence source, String argument) {
        this.type = type;
        this.start = start;
        this.end = end;
        this.source = source;
        this.argument = argument;
    }

    Token(TokenType type, int start, int end, CharSequence source) {
        this(type, start, end, source, null);
    }

    TokenType type() {
        return this.type;
    }

    int start() {
        return this.start;
    }

    int end() {
        return this.end;
    }

    CharSequence source() {
        return this.source;
    }

    String argument() {
        return this.argument;
    }

    CharSequence value() {
        return this.source.subSequence(this.start, this.end);
    }

    /**
     * Shows only this token's text, not the whole source document.
     */
    @Override
    public String toString() {
        return this.type + "[" + this.value() + (this.argument == null ? "" : ", " + this.argument) + "]";
    }
}
