// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/variables/GlobalVariables.java @ 903e76848c
// 26.x package: not followed (this line's variable sets are in expression, on its Variables)

package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.ModOptions;

/**
 * The settings scripts read: {@code global.allowScary}, whether scary content is allowed (the configs' scary sounds,
 * wolves howling, a growl underground, a heartbeat, ask it), and {@code global.allowLightning}, whether the mod's
 * lightning is shown, and {@code global.playCreativeMusic}, whether the creative music may play outside creative (the
 * music manager's Play Creative Music While Not Creative). The 26.x line's.
 */
public class GlobalVariables extends Variables {

    public GlobalVariables() {
        super("global");
        bool("global.allowScary", () -> ModOptions.scaryContent.allowScaryContent);
        bool("global.allowLightning", () -> ModOptions.scaryContent.allowScaryContent && ModOptions.weatherOptions.storms.enableLightning);
        bool("global.playCreativeMusic", () -> ModOptions.musicManagerOptions.playCreativeMusicWhileSurvival);
    }
}
