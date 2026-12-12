// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.fx.particle;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class MistPuffsTests {

    /**
     * The drawing matches a puff to its group by identity: with a group made for each puff, only the first puff of a
     * texture was ever drawn (no waterfall mist, dust devils or flames)
     */
    @Test
    void puffsOfATextureAndBlendShareOneGroup() {
        MistPuffs.Group mist = MistPuffs.group(new ResourceLocation("dsurround", "a.png"), false);
        assertSame(mist, MistPuffs.group(new ResourceLocation("dsurround", "a.png"), false));
        assertNotSame(mist, MistPuffs.group(new ResourceLocation("dsurround", "a.png"), true));
        assertNotSame(mist, MistPuffs.group(new ResourceLocation("dsurround", "b.png"), false));
    }
}
