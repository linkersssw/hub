package com.yourserver.hub.menu;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ServerSelectorMenuResourceTest {
    @Test
    void defaultServerSelectorShowsStatusButNotBackendCapacity() throws IOException {
        String menu = Files.readString(Path.of("src", "main", "resources", "menus", "server_selector.yml"));

        assertTrue(menu.contains("<server_status>"));
        assertFalse(menu.contains("<server_players>"));
        assertFalse(menu.contains("<server_max_players>"));
    }
}
