package com.yourserver.hub.lobby;

public record LobbyAssignmentResult(
        boolean success,
        LobbyAssignmentStatus status,
        String worldName,
        String reason,
        String selectedReason,
        int selectedLivePlayers,
        int selectedCapacity
) {
    public LobbyAssignmentResult {
        worldName = worldName == null ? "" : worldName;
        reason = reason == null ? "" : reason;
        selectedReason = selectedReason == null ? "" : selectedReason;
    }

    public static LobbyAssignmentResult success(String worldName) {
        return new LobbyAssignmentResult(true, LobbyAssignmentStatus.SUCCESS, worldName, "SUCCESS", "", -1, -1);
    }

    public static LobbyAssignmentResult skipped(LobbyAssignmentStatus status, String reason) {
        return new LobbyAssignmentResult(false, status, "", reason, "", -1, -1);
    }

    public static LobbyAssignmentResult failed(LobbyAssignmentStatus status, String reason) {
        return new LobbyAssignmentResult(false, status, "", reason, "", -1, -1);
    }

    public static LobbyAssignmentResult failed(String worldName, LobbyAssignmentStatus status, String reason) {
        return new LobbyAssignmentResult(false, status, worldName, reason, "", -1, -1);
    }

    public LobbyAssignmentResult withDiagnostics(String selectedReason, int selectedLivePlayers, int selectedCapacity) {
        return new LobbyAssignmentResult(success, status, worldName, reason, selectedReason, selectedLivePlayers,
                selectedCapacity);
    }
}
