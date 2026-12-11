// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/TokenType.java @ 1eb19f8f38

package org.orecruncher.dsurround.lib.markdown;

enum TokenType {
    TEXT,
    /**
     * A single character made literal by a preceding backslash. The token covers the character, not the backslash.
     */
    ESCAPED,
    NEWLINE,
    SOFT_BREAK,
    /**
     * A newline after two or more spaces inside a paragraph: the line ends there, but the paragraph and its inline
     * styles go on, as in CommonMark.
     */
    HARD_BREAK,
    BOLD_MARKER,
    ITALIC_MARKER,
    UNDERLINE_MARKER,
    STRIKE_MARKER,
    BLOCKQUOTE_MARKER,
    HEADER_MARKER,
    BULLET_MARKER,
    COLOR_START,
    COLOR_END,
    LINK_START,
    LINK_MID,
    LINK_END
}
