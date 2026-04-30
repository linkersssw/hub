package com.yourserver.hub.lobby.provisioning;

import java.util.concurrent.CompletableFuture;

public interface WorldLoadService {
    CompletableFuture<ProvisioningResult> loadWorld(String worldName);
}
