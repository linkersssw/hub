package com.yourserver.hub.join;

import com.yourserver.hub.lobby.LobbyAssignmentResult;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;

@FunctionalInterface
interface LobbyJoinAssigner {
    CompletableFuture<LobbyAssignmentResult> assignOnJoin(Player player);
}
