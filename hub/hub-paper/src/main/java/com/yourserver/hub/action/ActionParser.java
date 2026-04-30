package com.yourserver.hub.action;

import com.yourserver.hub.config.ConfigKeys;
import com.yourserver.hub.config.ConfigValidationCode;
import com.yourserver.hub.config.ConfigValidator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ActionParser {
    private final ActionFactory actionFactory;

    public ActionParser(ActionFactory actionFactory) {
        this.actionFactory = actionFactory;
    }

    public List<Action> parseList(String file, String displayPath, List<?> entries, ConfigValidator validator) {
        List<Action> actions = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            parseSingle(file, displayPath + "[" + index + "]", entries.get(index), validator)
                    .ifPresent(actions::add);
        }
        return List.copyOf(actions);
    }

    private java.util.Optional<Action> parseSingle(String file, String path, Object entry, ConfigValidator validator) {
        if (!(entry instanceof Map<?, ?> rawMap)) {
            validator.error(file, path, ConfigValidationCode.INVALID_TYPE, "action must be a map");
            return java.util.Optional.empty();
        }

        Map<String, Object> values = new LinkedHashMap<>();
        for (Map.Entry<?, ?> rawEntry : rawMap.entrySet()) {
            if (!(rawEntry.getKey() instanceof String key)) {
                validator.error(file, path, ConfigValidationCode.INVALID_TYPE, "action field key must be a string");
                continue;
            }
            values.put(key, rawEntry.getValue());
        }

        Object rawType = values.get(ConfigKeys.Action.TYPE);
        if (!(rawType instanceof String typeName) || typeName.trim().isEmpty()) {
            validator.error(file, child(path, ConfigKeys.Action.TYPE), ConfigValidationCode.INVALID_VALUE,
                    "action type is required");
            return java.util.Optional.empty();
        }

        ActionType type;
        try {
            type = ActionType.valueOf(typeName.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            validator.error(file, child(path, ConfigKeys.Action.TYPE), ConfigValidationCode.INVALID_VALUE,
                    "unknown action type: " + typeName);
            return java.util.Optional.empty();
        }

        ActionValueReader reader = new ActionValueReader(file, path, values, validator);
        return actionFactory.create(type, reader, validator);
    }

    private String child(String base, String child) {
        return base + "." + child;
    }
}
