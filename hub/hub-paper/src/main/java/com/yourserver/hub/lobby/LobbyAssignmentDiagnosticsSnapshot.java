package com.yourserver.hub.lobby;

import java.util.List;

public record LobbyAssignmentDiagnosticsSnapshot(
        long recordedAtMillis,
        String playerId,
        String playerName,
        LobbyAssignmentStatus status,
        boolean success,
        String worldName,
        String reason,
        String selectedWorld,
        String selectedReason,
        int selectedLivePlayers,
        List<String> candidates
) {
    public LobbyAssignmentDiagnosticsSnapshot {
        playerId = blank(playerId);
        playerName = blank(playerName);
        status = status == null ? LobbyAssignmentStatus.FAILED : status;
        worldName = blank(worldName);
        reason = blank(reason);
        selectedWorld = blank(selectedWorld);
        selectedReason = blank(selectedReason);
        candidates = List.copyOf(candidates == null ? List.of() : candidates);
    }

    private static String blank(String value) {
        return value == null ? "" : value;
    }
}
