package com.yourserver.hub.config.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public record MessageRegistry(Map<String, String> messages) {
    public MessageRegistry {
        messages = Collections.unmodifiableMap(new LinkedHashMap<>(messages));
    }

    public Optional<String> find(String path) {
        return Optional.ofNullable(messages.get(path));
    }

    public String required(String path) {
        String message = messages.get(path);
        if (message == null) {
            throw new IllegalStateException("Missing validated message key: " + path);
        }
        return message;
    }
}
