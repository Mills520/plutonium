package org.mills520.plutonium.terrain;

import org.junit.jupiter.api.Test;
import org.mills520.plutonium.terrain.TerrainPolicy.History;

import static org.junit.jupiter.api.Assertions.*;
import static org.mills520.plutonium.terrain.TerrainPolicy.Priority.*;

class TerrainPolicyTest {
    private final TerrainPolicy policy = new TerrainPolicy();
    private final History history = new History();

    private boolean window(long millis, int waste, int repeats) {
        boolean active = false;
        for (int i = 0; i < 30; i++) {
            active = policy.frame(millis * 1_000_000L, 120, waste, repeats);
        }
        return active;
    }

    @Test
    void oldOrUnknownHistoryDoesNotTriggerDeferral() {
        assertFalse(history.hold(1, 0, PLAYER, true));
        assertFalse(history.hold(10, 1, NEAR, true));
        assertFalse(new History().hold(11, 2, DISTANT, true));
    }

    @Test
    void aPlayerEditShortensAnExistingDeadline() {
        assertFalse(history.hold(1, 0, DISTANT, true));
        assertTrue(history.hold(2, 1, DISTANT, true));
        assertFalse(history.hold(3, 2, PLAYER, true));
        assertTrue(history.hold(4, 3, PLAYER, true));
        assertFalse(history.hold(5, 4, DISTANT, true));
    }

    @Test
    void repeatedRequestsNeverExtendDeadlines() {
        history.hold(1, 0, NEAR, false);
        assertTrue(history.hold(2, 1, NEAR, true));
        assertTrue(history.hold(3, 2, DISTANT, true));
        assertFalse(history.hold(4, 3, DISTANT, true));
        for (int i = 5; i < 9; i++) {
            assertTrue(history.hold(i, i, DISTANT, true));
        }
        assertFalse(history.hold(9, 9, DISTANT, true));
    }

    @Test
    void elapsedLimitAndRecoveryReleasePendingWork() {
        history.hold(1, 0, DISTANT, false);
        assertTrue(history.hold(2, 10, DISTANT, true));
        assertTrue(history.hold(3, 50_000_009, DISTANT, true));
        assertFalse(history.hold(4, 50_000_010, DISTANT, true));
        assertTrue(history.hold(5, 60_000_000, DISTANT, true));
        assertFalse(history.hold(6, 61_000_000, DISTANT, false));
    }

    @Test
    void requiresBothSignalsAndSustainedPressure() {
        assertFalse(window(10, 2, 2));
        assertFalse(window(20, 0, 2));
        assertFalse(window(20, 2, 0));
        assertFalse(window(20, 2, 2));
        assertTrue(window(20, 2, 2));
        assertTrue(window(10, 0, 0));
        assertFalse(window(10, 0, 0));
    }

    @Test
    void noImprovementTriggersCooldown() {
        window(10, 0, 0);
        window(25, 1, 1);
        assertTrue(window(25, 1, 1));
        for (int i = 0; i < 3; i++) {
            assertTrue(window(25, 1, 1));
        }
        assertFalse(window(25, 1, 1));
        assertFalse(window(25, 1, 1));
        assertFalse(window(25, 1, 1));
    }

    @Test
    void pauseClearsPressure() {
        window(10, 0, 0);
        window(20, 1, 1);
        assertTrue(window(20, 1, 1));
        assertFalse(policy.frame(1_000_000_000L, 120, 0, 0));
        assertFalse(window(20, 1, 1));
    }

    @Test
    void continuousChangesCannotStarveASection() {
        for (var priority : TerrainPolicy.Priority.values()) {
            History section = new History();
            int max = switch (priority) {
                case PLAYER -> 1;
                case NEAR -> 2;
                case DISTANT -> 4;
            };
            int pending = 0;
            for (int frame = 1; frame <= 1000; frame++) {
                boolean held = section.hold(frame, frame * 8_000_000L, priority, true);
                pending = held ? pending + 1 : 0;
                assertTrue(pending <= max);
            }
        }
    }

    @Test
    void fasterFramesThanTheConfiguredCapDoNotTriggerTakeover() {
        for (int frame = 0; frame < 300; frame++) {
            long duration = frame % 2 == 0 ? 10_000_000L : 25_000_000L;
            assertFalse(policy.frame(duration, 30, 4, 4));
        }
    }

    @Test
    void returnAfterVisibilityLossReleasesAnExpiredHold() {
        history.hold(1, 0, DISTANT, false);
        assertTrue(history.hold(2, 1, DISTANT, true));
        assertFalse(history.hold(24, 200_000_000L, NEAR, true));
        assertEquals(0, history.age(25));
    }
}
