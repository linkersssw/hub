package com.yourserver.hub.join;

import com.yourserver.hub.message.MessageKey;
import org.bukkit.entity.Player;

import java.util.Map;

@FunctionalInterface
interface AssignmentFeedbackSender {
    void send(Player player, MessageKey key, Map<String, String> placeholders);
}
