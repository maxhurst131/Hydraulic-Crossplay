package org.geysermc.hydraulic.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class FluidTexturesTest {
    @Test
    void retainsConventionalFlowAndUsesFlowingWhenAvailable() {
        String still = "example:block/fluids/oil_still";
        assertEquals("example:block/fluids/oil_flow", FluidTextures.flow(still, key -> true));
        assertEquals("example:block/fluids/oil_flowing", FluidTextures.flow(still,
                key -> key.asString().equals("example:block/fluids/oil_flowing")));
        assertEquals("example:block/oil/flow", FluidTextures.flow("example:block/oil/still", key -> true));
    }

    @Test
    void absentFlowAndOrdinaryTextureReuseStill() {
        for (var name : new String[]{"example:block/acid_still", "example:block/water", "example:block/distill"}) {
            assertEquals(name, FluidTextures.flow(name, key -> false));
        }
        assertEquals("example:block/distill", FluidTextures.flow("example:block/distill", key -> true));
    }
}
