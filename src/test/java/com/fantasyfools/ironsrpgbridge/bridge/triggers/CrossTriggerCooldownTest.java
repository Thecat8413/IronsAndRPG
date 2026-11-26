package com.fantasyfools.ironsrpgbridge.bridge.triggers;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrossTriggerCooldownTest {

    @Test
    void enforcesPerPlayerCooldownAndAllowsLogoutCleanup() {
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        CrossTriggerBridge.clearPlayer(playerA);
        CrossTriggerBridge.clearPlayer(playerB);

        long cooldown = 5L;

        // First trigger at tick 100 succeeds
        assertTrue(CrossTriggerBridge.shouldAllowTrigger(playerA, 100L, cooldown));
        // Within cooldown window (< 105) is blocked for playerA
        assertFalse(CrossTriggerBridge.shouldAllowTrigger(playerA, 101L, cooldown));
        assertFalse(CrossTriggerBridge.shouldAllowTrigger(playerA, 104L, cooldown));
        // Separate playerB is unaffected
        assertTrue(CrossTriggerBridge.shouldAllowTrigger(playerB, 101L, cooldown));

        // At tick 105 (>= 100 + 5) playerA is allowed again
        assertTrue(CrossTriggerBridge.shouldAllowTrigger(playerA, 105L, cooldown));
        assertFalse(CrossTriggerBridge.shouldAllowTrigger(playerA, 106L, cooldown));

        // Logout clears state so immediate re-login at tick 106 succeeds
        CrossTriggerBridge.clearPlayer(playerA);
        assertTrue(CrossTriggerBridge.shouldAllowTrigger(playerA, 106L, cooldown));

        CrossTriggerBridge.clearPlayer(playerA);
        CrossTriggerBridge.clearPlayer(playerB);
    }
}
