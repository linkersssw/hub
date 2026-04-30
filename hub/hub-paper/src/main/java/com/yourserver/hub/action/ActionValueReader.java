package com.yourserver.hub.action;

import com.yourserver.hub.config.ConfigValidationCode;
import com.yourserver.hub.config.ConfigValidator;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.potion.PotionEffectType;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ActionValueReader {
    private final String file;
    private final String path;
    private final Map<String, Object> values;
    private final ConfigValidator validator;

    public ActionValueReader(String file, String path, Map<String, Object> values, ConfigValidator validator) {
        this.file = file;
        this.path = path;
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        this.validator = validator;
    }

    public String file() {
        return file;
    }

    public String path() {
        return path;
    }

    public String requiredString(String key) {
        Object value = values.get(key);
        String fieldPath = child(key);
        if (!(value instanceof String text)) {
            validator.error(file, fieldPath, ConfigValidationCode.INVALID_TYPE, "required string is missing");
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            validator.error(file, fieldPath, ConfigValidationCode.INVALID_VALUE, "string must not be empty");
            return "";
        }
        return trimmed;
    }

    public void rejectUnknownFields(Set<String> allowedFields) {
        for (String key : values.keySet()) {
            if (!allowedFields.contains(key)) {
                validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE,
                        "unknown action field for this action type");
            }
        }
    }

    public String requiredMiniMessage(String key) {
        String value = requiredString(key);
        validator.miniMessage(file, child(key), value);
        return value;
    }

    public String optionalMiniMessage(String key, String fallback) {
        Object value = values.get(key);
        if (value == null) {
            validator.miniMessage(file, child(key), fallback);
            return fallback;
        }
        if (!(value instanceof String text)) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_TYPE, "expected string");
            return fallback;
        }
        validator.miniMessage(file, child(key), text);
        return text;
    }

    public String requiredId(String key) {
        String value = requiredString(key);
        validator.configId(file, child(key), value);
        return value;
    }

    public int requiredInt(String key, int min, int max) {
        Object value = values.get(key);
        if (!(value instanceof Number number)) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_TYPE, "required integer is missing");
            return min;
        }
        if (number.doubleValue() % 1 != 0) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE, "expected whole number");
            return min;
        }
        int parsed = number.intValue();
        validator.range(file, child(key), parsed, min, max);
        return parsed;
    }

    public int optionalInt(String key, int fallback, int min, int max) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Number number)) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_TYPE, "expected integer");
            return fallback;
        }
        if (number.doubleValue() % 1 != 0) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE, "expected whole number");
            return fallback;
        }
        int parsed = number.intValue();
        validator.range(file, child(key), parsed, min, max);
        return parsed;
    }

    public float optionalFloat(String key, float fallback, float min, float max) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Number number)) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_TYPE, "expected number");
            return fallback;
        }
        float parsed = number.floatValue();
        if (!Float.isFinite(parsed) || parsed < min || parsed > max) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE,
                    "value " + parsed + " is outside allowed range " + min + "-" + max);
            return fallback;
        }
        return parsed;
    }

    public boolean optionalBoolean(String key, boolean fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Boolean bool)) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_TYPE, "expected boolean");
            return fallback;
        }
        return bool;
    }

    public Sound requiredSound(String key) {
        String soundName = requiredString(key);
        Sound sound = findSound(soundName);
        if (sound == null) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE, "unknown sound: " + soundName);
            return firstRegistryValue(Registry.SOUNDS);
        }
        return sound;
    }

    public PotionEffectType requiredPotionEffect(String key) {
        String effectName = requiredString(key);
        PotionEffectType effectType = registryValue(Registry.POTION_EFFECT_TYPE, effectName);
        if (effectType == null) {
            validator.error(file, child(key), ConfigValidationCode.INVALID_VALUE,
                    "unknown potion effect: " + effectName);
            return firstRegistryValue(Registry.POTION_EFFECT_TYPE);
        }
        return effectType;
    }

    private Sound findSound(String soundName) {
        Sound sound = registryValue(Registry.SOUNDS, soundName);
        if (sound != null) {
            return sound;
        }
        if (soundName.contains(":")) {
            return null;
        }
        return registryValue(Registry.SOUNDS, normalizeKey(soundName).replace('_', '.'));
    }

    private <T extends Keyed> T registryValue(Registry<T> registry, String rawKey) {
        NamespacedKey key = registryKey(rawKey);
        if (key == null) {
            return null;
        }
        try {
            return registry.get(key);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private NamespacedKey registryKey(String rawKey) {
        String normalized = normalizeKey(rawKey);
        if (normalized.isEmpty()) {
            return null;
        }
        try {
            return normalized.contains(":")
                    ? NamespacedKey.fromString(normalized)
                    : NamespacedKey.minecraft(normalized);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String normalizeKey(String rawKey) {
        return rawKey.trim().toLowerCase(Locale.ROOT);
    }

    private <T> T firstRegistryValue(Iterable<T> registry) {
        Iterator<T> iterator = registry.iterator();
        if (!iterator.hasNext()) {
            throw new IllegalStateException("Bukkit registry is unexpectedly empty");
        }
        return iterator.next();
    }

    private String child(String key) {
        return path + "." + key;
    }
}
