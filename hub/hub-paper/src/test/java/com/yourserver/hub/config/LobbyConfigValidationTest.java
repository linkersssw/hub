package com.yourserver.hub.config;

import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.LobbyWorldSettings;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.config.model.ServerSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LobbyConfigValidationTest {
    @Test
    void mainHubWithoutModeIdIsValid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerSettings(new ServerSettings("hub", ServerRole.MAIN_HUB, ""));

        assertTrue(validator.result().valid());
    }

    @Test
    void modeLobbyWithModeIdIsValid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerSettings(new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, "tntrun"));

        assertTrue(validator.result().valid());
    }

    @Test
    void modeLobbyWithoutModeIdIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerSettings(new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, ""));

        assertError(validator, ConfigKeys.Config.SERVER_MODE_ID,
                "mode-id is required when server.role is MODE_LOBBY");
    }

    @Test
    void modeLobbyRequiresEnabledLobbyDistribution() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerDistributionContract(
                new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, "tntrun"),
                distribution(false, "tntrun", "tntrun-lobby-1", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_ENABLED,
                "lobby distribution must be enabled when server.role is MODE_LOBBY");
    }

    @Test
    void mainHubRejectsEnabledLobbyDistribution() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerDistributionContract(
                new ServerSettings("hub", ServerRole.MAIN_HUB, ""),
                distribution(true, "tntrun", "tntrun-lobby-1", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_ENABLED,
                "lobby distribution can only be enabled when server.role is MODE_LOBBY");
    }

    @Test
    void modeLobbyDistributionModeIdMustMatchServerModeId() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerDistributionContract(
                new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, "tntrun"),
                distribution(true, "parkour", "tntrun-lobby-1", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID,
                "lobby-distribution.mode-id must match server.mode-id");
    }

    @Test
    void modeLobbyMatchingDistributionModeIdIsValid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateServerDistributionContract(
                new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, "tntrun"),
                distribution(true, "tntrun", "tntrun-lobby-1", validWorlds()));

        assertTrue(validator.result().valid());
    }

    @Test
    void disabledLobbyDistributionDoesNotRequireWorlds() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(false, "tntrun", "tntrun-lobby-1", List.of()));

        assertTrue(validator.result().valid());
    }

    @Test
    void disabledLobbyDistributionDoesNotRequireDefaultWorldOrWorlds() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(new LobbyDistributionSettings(false, "",
                LobbyDistributionStrategy.LEAST_PLAYERS, true, true, 4, "", List.of()));

        assertTrue(validator.result().valid());
    }

    @Test
    void enabledLobbyDistributionRequiresWorlds() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1", List.of()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS,
                "at least one lobby world is required when lobby distribution is enabled");
    }

    @Test
    void enabledLobbyDistributionRequiresModeId() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "", "tntrun-lobby-1", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID,
                "mode-id is required when lobby distribution is enabled");
    }

    @Test
    void negativePreloadRadiusIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(new LobbyDistributionSettings(true, "tntrun",
                LobbyDistributionStrategy.LEAST_PLAYERS, true, true, -1, "tntrun-lobby-1", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_PRELOAD_RADIUS_CHUNKS,
                "preload radius must be greater than or equal to 0");
    }

    @Test
    void defaultWorldMustBeListedInWorlds() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-main", validWorlds()));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_DEFAULT_WORLD,
                "default world 'tntrun-lobby-main' is not listed in lobby-distribution.worlds");
    }

    @Test
    void emptyWorldNameIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1",
                List.of(new LobbyWorldSettings("", true, true, 50, 40, "tntrun-lobby-1"))));

        assertError(validator, "lobby-distribution.worlds[0].name", "world name is required");
    }

    @Test
    void duplicateWorldNameIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1", List.of(
                new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1"),
                new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1")
        )));

        assertError(validator, "lobby-distribution.worlds[1].name",
                "duplicate lobby world name: tntrun-lobby-1");
    }

    @Test
    void nonPositiveCapacityIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1",
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 0, 0, "tntrun-lobby-1"))));

        assertError(validator, "lobby-distribution.worlds[0].capacity", "capacity must be greater than 0");
    }

    @Test
    void negativeSoftCapacityIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1",
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, -1, "tntrun-lobby-1"))));

        assertError(validator, "lobby-distribution.worlds[0].soft-capacity",
                "soft-capacity must be greater than or equal to 0");
    }

    @Test
    void softCapacityGreaterThanCapacityIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1",
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 51, "tntrun-lobby-1"))));

        assertError(validator, "lobby-distribution.worlds[0].soft-capacity",
                "soft-capacity must not be greater than capacity");
    }

    @Test
    void emptySpawnIdIsInvalid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1",
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, ""))));

        assertError(validator, "lobby-distribution.worlds[0].spawn-id", "spawn-id is required");
    }

    @Test
    void validWorldsListIsValid() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(distribution(true, "tntrun", "tntrun-lobby-1", validWorlds()));

        assertTrue(validator.result().valid());
    }

    @Test
    void validationCollectsAllLobbyDistributionErrors() {
        ConfigValidator validator = new ConfigValidator();

        validator.validateLobbyDistribution(new LobbyDistributionSettings(true, "",
                LobbyDistributionStrategy.LEAST_PLAYERS, true, true, -1, "missing-default",
                List.of(new LobbyWorldSettings("", true, true, 0, -1, ""))));

        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID,
                "mode-id is required when lobby distribution is enabled");
        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_PRELOAD_RADIUS_CHUNKS,
                "preload radius must be greater than or equal to 0");
        assertError(validator, ConfigKeys.Config.LOBBY_DISTRIBUTION_DEFAULT_WORLD,
                "default world 'missing-default' is not listed in lobby-distribution.worlds");
        assertError(validator, "lobby-distribution.worlds[0].name", "world name is required");
        assertError(validator, "lobby-distribution.worlds[0].capacity", "capacity must be greater than 0");
        assertError(validator, "lobby-distribution.worlds[0].soft-capacity",
                "soft-capacity must be greater than or equal to 0");
        assertError(validator, "lobby-distribution.worlds[0].spawn-id", "spawn-id is required");
        assertEquals(7, validator.result().errors().size());
    }

    private LobbyDistributionSettings distribution(boolean enabled, String modeId, String defaultWorld,
                                                   List<LobbyWorldSettings> worlds) {
        return new LobbyDistributionSettings(enabled, modeId, LobbyDistributionStrategy.LEAST_PLAYERS,
                true, true, 4, defaultWorld, worlds);
    }

    private List<LobbyWorldSettings> validWorlds() {
        return List.of(
                new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1"),
                new LobbyWorldSettings("tntrun-lobby-2", true, true, 50, 40, "tntrun-lobby-2")
        );
    }

    private void assertError(ConfigValidator validator, String path, String message) {
        ConfigValidationResult result = validator.result();
        assertTrue(result.errors().stream()
                .anyMatch(error -> error.file().equals(ConfigFile.CONFIG.path())
                        && error.path().equals(path)
                        && error.message().equals(message)),
                "Expected validation error at " + path + " with message '" + message
                        + "', got " + result.errors());
    }
}
