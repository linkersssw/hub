package com.yourserver.hub.lobby;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LobbyAssignmentTelemetryTest {
    @Test
    void keepsMostRecentAssignment() {
        LobbyAssignmentTelemetry telemetry = new LobbyAssignmentTelemetry(3);

        telemetry.record(snapshot("first"));
        telemetry.record(snapshot("second"));

        assertEquals("second", telemetry.lastAssignment().orElseThrow().worldName());
    }

    @Test
    void boundsHistoryAndReturnsNewestFirst() {
        LobbyAssignmentTelemetry telemetry = new LobbyAssignmentTelemetry(2);

        telemetry.record(snapshot("first"));
        telemetry.record(snapshot("second"));
        telemetry.record(snapshot("third"));

        List<LobbyAssignmentDiagnosticsSnapshot> recent = telemetry.recentAssignments(10);
        assertEquals(List.of("third", "second"), recent.stream()
                .map(LobbyAssignmentDiagnosticsSnapshot::worldName)
                .toList());
    }

    @Test
    void rejectsNonPositiveCapacity() {
        try {
            new LobbyAssignmentTelemetry(0);
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("capacity"));
            return;
        }
        throw new AssertionError("Expected IllegalArgumentException");
    }

    private LobbyAssignmentDiagnosticsSnapshot snapshot(String worldName) {
        return new LobbyAssignmentDiagnosticsSnapshot(
                1L,
                "player-id",
                "Player",
                LobbyAssignmentStatus.SUCCESS,
                true,
                worldName,
                "SUCCESS",
                worldName,
                "least-live-players,below-soft-capacity",
                1,
                List.of(worldName + ":LOADED:1/1/50:accepting=true")
        );
    }
}
