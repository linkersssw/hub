package com.yourserver.hub.config;

import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.ServerRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TypedConfigEnumParsingTest {
    @Test
    void validServerRoleUppercaseParses() {
        assertEquals(ServerRole.MODE_LOBBY, ServerRole.fromConfigValue("MODE_LOBBY").orElseThrow());
    }

    @Test
    void validServerRoleKebabCaseParses() {
        assertEquals(ServerRole.MODE_LOBBY, ServerRole.fromConfigValue("mode-lobby").orElseThrow());
    }

    @Test
    void validServerRoleSnakeCaseParses() {
        assertEquals(ServerRole.MAIN_HUB, ServerRole.fromConfigValue("main_hub").orElseThrow());
    }

    @Test
    void invalidServerRoleReturnsValidationErrorWithoutRawException() {
        ConfigValidator validator = new ConfigValidator();

        ServerRole role = assertDoesNotThrow(() -> ConfigService.parseServerRole("WRONG_ROLE", validator));

        assertEquals(ServerRole.MAIN_HUB, role);
        ConfigValidationError error = singleError(validator);
        assertEquals(ConfigFile.CONFIG.path(), error.file());
        assertEquals(ConfigKeys.Config.SERVER_ROLE, error.path());
        assertEquals(ConfigValidationCode.INVALID_VALUE, error.code());
        assertEquals("unknown server role: WRONG_ROLE", error.message());
    }

    @Test
    void invalidServerRoleParserDoesNotThrow() {
        assertDoesNotThrow(() -> ServerRole.fromConfigValue("WRONG_ROLE"));
        assertFalse(ServerRole.fromConfigValue("WRONG_ROLE").isPresent());
    }

    @Test
    void validLobbyDistributionStrategyKebabCaseParses() {
        assertEquals(LobbyDistributionStrategy.LEAST_PLAYERS,
                LobbyDistributionStrategy.fromConfigValue("least-players").orElseThrow());
    }

    @Test
    void validLobbyDistributionStrategyUppercaseParses() {
        assertEquals(LobbyDistributionStrategy.LEAST_PLAYERS,
                LobbyDistributionStrategy.fromConfigValue("LEAST_PLAYERS").orElseThrow());
    }

    @Test
    void validLobbyDistributionStrategySnakeCaseParses() {
        assertEquals(LobbyDistributionStrategy.LEAST_PLAYERS,
                LobbyDistributionStrategy.fromConfigValue("least_players").orElseThrow());
    }

    @Test
    void invalidLobbyDistributionStrategyReturnsValidationErrorWithoutRawException() {
        ConfigValidator validator = new ConfigValidator();

        LobbyDistributionStrategy strategy = assertDoesNotThrow(() ->
                ConfigService.parseLobbyDistributionStrategy("wrong-strategy", validator));

        assertEquals(LobbyDistributionStrategy.LEAST_PLAYERS, strategy);
        ConfigValidationError error = singleError(validator);
        assertEquals(ConfigFile.CONFIG.path(), error.file());
        assertEquals(ConfigKeys.Config.LOBBY_DISTRIBUTION_STRATEGY, error.path());
        assertEquals(ConfigValidationCode.INVALID_VALUE, error.code());
        assertEquals("unknown lobby distribution strategy: wrong-strategy", error.message());
    }

    @Test
    void invalidLobbyDistributionStrategyParserDoesNotThrow() {
        assertDoesNotThrow(() -> LobbyDistributionStrategy.fromConfigValue("wrong-strategy"));
        assertFalse(LobbyDistributionStrategy.fromConfigValue("wrong-strategy").isPresent());
    }

    private ConfigValidationError singleError(ConfigValidator validator) {
        ConfigValidationResult result = validator.result();
        assertFalse(result.valid());
        assertEquals(1, result.errors().size());
        assertTrue(validator.hasErrors());
        return result.errors().get(0);
    }
}
