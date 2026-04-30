package com.yourserver.hub.command;

import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessageService;
import org.bukkit.command.CommandSender;

import java.util.Map;
import java.util.Objects;

final class MessageServiceHubCoreMessenger implements HubCoreMessenger {
    private final MessageService messageService;

    MessageServiceHubCoreMessenger(MessageService messageService) {
        this.messageService = Objects.requireNonNull(messageService, "messageService");
    }

    @Override
    public void send(CommandSender target, MessageKey key) {
        messageService.send(target, key);
    }

    @Override
    public void send(CommandSender target, MessageKey key, Map<String, String> placeholders) {
        messageService.send(target, key, placeholders);
    }

    @Override
    public String raw(MessageKey key) {
        return messageService.raw(key);
    }
}
