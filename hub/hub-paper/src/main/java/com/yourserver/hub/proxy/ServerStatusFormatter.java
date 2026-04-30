package com.yourserver.hub.proxy;

import com.yourserver.hub.config.model.MessageRegistry;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public final class ServerStatusFormatter {
    private final Supplier<MessageRegistry> messagesSupplier;

    public ServerStatusFormatter(Supplier<MessageRegistry> messagesSupplier) {
        this.messagesSupplier = Objects.requireNonNull(messagesSupplier, "messagesSupplier");
    }

    public Map<String, String> placeholders(ProxyServerStatusEntry entry) {
        Objects.requireNonNull(entry, "entry");

        FormattedStatus formatted = switch (entry.status()) {
            case ONLINE -> new FormattedStatus(label(MessageKey.SERVER_STATUS_ONLINE), "<green>", true);
            case OFFLINE -> new FormattedStatus(label(MessageKey.SERVER_STATUS_OFFLINE), "<red>", false);
            case NOT_REGISTERED -> new FormattedStatus(label(MessageKey.SERVER_STATUS_UNAVAILABLE), "<dark_gray>",
                    false);
            case UNKNOWN -> new FormattedStatus(label(MessageKey.SERVER_STATUS_CHECKING), "<yellow>", false);
        };

        return Map.of(
                MessagePlaceholders.SERVER_STATUS, formatted.label(),
                MessagePlaceholders.SERVER_STATUS_COLOR, formatted.color(),
                MessagePlaceholders.SERVER_PLAYERS, Integer.toString(players(entry)),
                MessagePlaceholders.SERVER_MAX_PLAYERS, Integer.toString(maxPlayers(entry)),
                MessagePlaceholders.SERVER_ONLINE, Boolean.toString(formatted.online())
        );
    }

    public Map<String, String> disabledPlaceholders() {
        return Map.of(
                MessagePlaceholders.SERVER_STATUS, "",
                MessagePlaceholders.SERVER_STATUS_COLOR, "",
                MessagePlaceholders.SERVER_PLAYERS, "",
                MessagePlaceholders.SERVER_MAX_PLAYERS, "",
                MessagePlaceholders.SERVER_ONLINE, "false"
        );
    }

    private int players(ProxyServerStatusEntry entry) {
        return entry.status() == ProxyServerStatus.ONLINE ? entry.players() : 0;
    }

    private int maxPlayers(ProxyServerStatusEntry entry) {
        return entry.status() == ProxyServerStatus.ONLINE ? entry.maxPlayers() : 0;
    }

    private String label(MessageKey key) {
        return messagesSupplier.get().required(key.path());
    }

    private record FormattedStatus(
            String label,
            String color,
            boolean online
    ) {
    }
}
