package org.geysermc.hydraulic.compat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SmithingDeliveryTest {
    private static final String PACKETS = "org/cloudburstmc/protocol/bedrock/packet/";
    private static final String SESSION = "org/geysermc/geyser/session/GeyserSession";

    private static SmithingDelivery.DeliveryCheck book(String prefix) {
        var check = new SmithingDelivery.DeliveryCheck();
        check.visit(prefix + PACKETS + "UnlockedRecipesPacket", "getUnlockedRecipes");
        check.visit(SESSION, "sendUpstreamPacket");
        return check;
    }

    @Test void oldTranslatorNeedsOneBackport() {
        assertTrue(book("").requiresBackport());
        assertTrue(book("org/geysermc/geyser/shaded/").requiresBackport());
    }

    @Test void newerTranslatorDeliversDataItselfOnBothLoaders() {
        for (String prefix : new String[]{"", "org/geysermc/geyser/shaded/"}) {
            var check = book(prefix);
            String packet = prefix + PACKETS + "CraftingDataPacket";
            check.visit(packet, "getSmithingTransformData");
            check.visit(packet, "getSmithingTrimData");
            check.visit(SESSION, "sendUpstreamPacket");
            assertFalse(check.requiresBackport());
        }
    }

    @Test void partialOrUnknownImplementationsFailClearly() {
        var check = book("");
        check.visit(PACKETS + "CraftingDataPacket", "getSmithingTransformData");
        assertThrows(IllegalStateException.class, check::requiresBackport);
        check.visit(PACKETS + "CraftingDataPacket", "getSmithingTrimData");
        assertThrows(IllegalStateException.class, check::requiresBackport);
        assertThrows(IllegalStateException.class, new SmithingDelivery.DeliveryCheck()::requiresBackport);
    }

    @Test void unrelatedMethodNamesDoNotDisableTheBackport() {
        var check = book("");
        check.visit("some/OtherPacket", "getSmithingTransformData");
        check.visit("some/OtherPacket", "getSmithingTrimData");
        check.visit(SESSION, "sendUpstreamPacket");
        assertTrue(check.requiresBackport());
    }
}
