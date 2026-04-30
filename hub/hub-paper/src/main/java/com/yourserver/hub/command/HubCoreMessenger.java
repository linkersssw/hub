package com.yourserver.hub.command;

import com.yourserver.hub.message.MessageKey;
import org.bukkit.command.CommandSender;

import java.util.Map;

interface HubCoreMessenger {
    void send(CommandSender target, MessageKey key);

    void send(CommandSender target, MessageKey key, Map<String, String> placeholders);

    String raw(MessageKey key);
}
