// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/variables/GlobalVariables.java @ d3c3c351
// 26.x not taken: 472e125339 the creative music options aren't in this line
// 26.x package: not followed (this line's variable sets are in expression, on its Variables)

package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.ModOptions;

/**
 * The settings scripts read: {@code global.allowScary}, whether scary content is allowed (the configs' scary sounds,
 * wolves howling, a growl underground, a heartbeat, ask it), and {@code global.allowLightning}, whether the mod's
 * lightning is shown. The 26.x line's, without its music manager's setting (this line has no music manager).
 */
public class GlobalVariables extends Variables {

    public GlobalVariables() {
        super("global");
        bool("global.allowScary", () -> ModOptions.scaryContent.allowScaryContent);
        bool("global.allowLightning", () -> ModOptions.scaryContent.allowScaryContent && ModOptions.weatherOptions.storms.enableLightning);
    }
}
