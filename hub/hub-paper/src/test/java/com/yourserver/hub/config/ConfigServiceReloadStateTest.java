package com.yourserver.hub.config;

import com.yourserver.hub.config.model.CommandSettings;
import com.yourserver.hub.config.model.ConfigMetadata;
import com.yourserver.hub.config.model.DebugSettings;
import com.yourserver.hub.config.model.HotbarSettings;
import com.yourserver.hub.config.model.JoinCleanupSettings;
import com.yourserver.hub.config.model.JoinSettings;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.MenuDiscovery;
import com.yourserver.hub.config.model.MessageRegistry;
import com.yourserver.hub.config.model.PlaceholderSettings;
import com.yourserver.hub.config.model.ProtectionSettings;
import com.yourserver.hub.config.model.ProxyFallbackMode;
import com.yourserver.hub.config.model.ProxyFallbackSettings;
import com.yourserver.hub.config.model.ProxyMode;
import com.yourserver.hub.config.model.ProxySettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.config.model.ServerSettings;
import com.yourserver.hub.config.model.ServerStatusSettings;
import com.yourserver.hub.config.model.SpawnData;
import com.yourserver.hub.config.model.SpawnSettings;
import com.yourserver.hub.config.model.VisibilitySettings;
import com.yourserver.hub.config.model.WorldSettings;
import com.yourserver.hub.scope.WorldScopeMode;
import com.yourserver.hub.visibility.VisibilityMode;
import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigServiceReloadStateTest {
    @Test
    void failedReloadCandidateDoesNotReplaceCurrentRuntimeConfig() {
        ConfigService configService = new ConfigService(null);
        RuntimeConfig oldRuntime = runtime("hub");
        RuntimeConfig rejectedRuntime = runtime("bad");

        ConfigReloadResult initial = configService.applyReloadCandidate(
                oldRuntime, new ConfigValidationResult(List.of()), 1L);
        ConfigValidationError error = new ConfigValidationError(
                ConfigFile.CONFIG.path(),
                ConfigKeys.Config.SERVER_ROLE,
                ConfigValidationCode.INVALID_VALUE,
                "unknown server role: WRONG_ROLE"
        );
        ConfigReloadResult failed = configService.applyReloadCandidate(
                rejectedRuntime, new ConfigValidationResult(List.of(error)), 2L);

        assertTrue(initial.success());
        assertFalse(failed.success());
        assertSame(oldRuntime, configService.current());
        assertEquals("hub", configService.current().server().id());
        assertEquals(List.of(error), failed.errors());
    }

    private RuntimeConfig runtime(String serverId) {
        return new RuntimeConfig(
                new ConfigMetadata(ConfigSchemas.CURRENT, Instant.EPOCH),
                new ServerSettings(serverId, ServerRole.MAIN_HUB, ""),
                new LobbyDistributionSettings(false, "", LobbyDistributionStrategy.LEAST_PLAYERS,
                        true, true, 4, "", List.of()),
                new CommandSettings("hub.admin", "", "hub", "hub.admin"),
                new DebugSettings(false),
                new WorldSettings(WorldScopeMode.ALL, Set.of()),
                new SpawnSettings(true, true, true),
                new JoinSettings(true, true, true, true,
                        new JoinCleanupSettings(true, false, false), GameMode.ADVENTURE, List.of()),
                new ProxySettings(ProxyMode.VELOCITY, "hub:connect", 5000, 2000,
                        new ProxyFallbackSettings(false, ProxyFallbackMode.BUNGEE_COMPAT, "BungeeCord")),
                new ServerStatusSettings(true, "hub:status", 5, 3000, 15, 128, true,
                        new ServerStatusSettings.ClickSettings(true, true,
                                ServerStatusSettings.UnknownPolicy.ALLOW)),
                new ProtectionSettings(true, true, true, true, true, true, true,
                        true, true, true, true, true, 1500),
                new VisibilitySettings(true, VisibilityMode.SHOWN, 3000),
                new PlaceholderSettings(true),
                new HotbarSettings(true, Map.of()),
                new MenuDiscovery(Map.of()),
                new MessageRegistry(Map.of()),
                new SpawnData(Optional.empty())
        );
    }
}
