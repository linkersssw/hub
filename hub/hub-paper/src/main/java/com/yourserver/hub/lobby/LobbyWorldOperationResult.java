package com.yourserver.hub.lobby;

public record LobbyWorldOperationResult(
        LobbyWorldOperationStatus status,
        String worldName,
        LobbyWorldState state,
        String reason
) {
    public boolean success() {
        return status == LobbyWorldOperationStatus.SUCCESS
                || status == LobbyWorldOperationStatus.ALREADY_LOADED
                || status == LobbyWorldOperationStatus.ALREADY_DRAINING;
    }
}
