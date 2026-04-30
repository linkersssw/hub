package com.yourserver.hub.reload;

public record ReloadReconciliationSummary(
        int onlinePlayers,
        int lobbyPlayersReconciled,
        int visibilityPlayersApplied,
        int closedMenus
) {
    public static ReloadReconciliationSummary empty() {
        return new ReloadReconciliationSummary(0, 0, 0, 0);
    }
}
