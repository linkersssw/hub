package com.yourserver.hub.proxy;

import com.yourserver.hub.config.model.MessageRegistry;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ServerStatusFormatterTest {
    private final ServerStatusFormatter formatter = new ServerStatusFormatter(() -> new MessageRegistry(Map.of(
            MessageKey.SERVER_STATUS_ONLINE.path(), "Онлайн",
            MessageKey.SERVER_STATUS_OFFLINE.path(), "Оффлайн",
            MessageKey.SERVER_STATUS_UNAVAILABLE.path(), "Недоступен",
            MessageKey.SERVER_STATUS_CHECKING.path(), "Проверка..."
    )));

    @Test
    void onlineStatusCarriesStateAndBackendCounts() {
        Map<String, String> placeholders = formatter.placeholders(new ProxyServerStatusEntry(
                "lobby-tntrun",
                ProxyServerStatus.ONLINE,
                7,
                20,
                ""
        ));

        assertEquals("Онлайн", placeholders.get(MessagePlaceholders.SERVER_STATUS));
        assertEquals("<green>", placeholders.get(MessagePlaceholders.SERVER_STATUS_COLOR));
        assertEquals("7", placeholders.get(MessagePlaceholders.SERVER_PLAYERS));
        assertEquals("20", placeholders.get(MessagePlaceholders.SERVER_MAX_PLAYERS));
        assertEquals("true", placeholders.get(MessagePlaceholders.SERVER_ONLINE));
    }

    @Test
    void userFacingStatesDoNotExposeRegistrationDetails() {
        assertEquals("Оффлайн", statusLabel(ProxyServerStatus.OFFLINE));
        assertEquals("Проверка...", statusLabel(ProxyServerStatus.UNKNOWN));
        assertEquals("Недоступен", statusLabel(ProxyServerStatus.NOT_REGISTERED));
    }

    @Test
    void disabledPlaceholdersAreBlankForMenuRendering() {
        Map<String, String> placeholders = formatter.disabledPlaceholders();

        assertEquals("", placeholders.get(MessagePlaceholders.SERVER_STATUS));
        assertEquals("", placeholders.get(MessagePlaceholders.SERVER_STATUS_COLOR));
        assertEquals("", placeholders.get(MessagePlaceholders.SERVER_PLAYERS));
        assertEquals("", placeholders.get(MessagePlaceholders.SERVER_MAX_PLAYERS));
        assertEquals("false", placeholders.get(MessagePlaceholders.SERVER_ONLINE));
    }

    private String statusLabel(ProxyServerStatus status) {
        return formatter.placeholders(new ProxyServerStatusEntry("lobby-tntrun", status, 0, 0, ""))
                .get(MessagePlaceholders.SERVER_STATUS);
    }
}
