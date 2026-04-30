package com.yourserver.hub.config;

import com.yourserver.hub.message.MessageKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MessagesResourceTest {
    @Test
    void defaultMessagesKeepsYesNoAsStringKeys() {
        YamlConfiguration messages = YamlConfiguration.loadConfiguration(
                new File("src/main/resources/messages.yml"));

        assertTrue(messages.isString(MessageKey.VALUE_YES.path()));
        assertTrue(messages.isString(MessageKey.VALUE_NO.path()));
        assertFalse(messages.contains("values.true"));
        assertFalse(messages.contains("values.false"));
    }
}
