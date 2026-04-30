package com.yourserver.hub.config;

import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyWorldSettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.config.model.ServerSettings;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

public final class ConfigValidator {
    private static final Pattern NAMESPACED_CHANNEL = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    private static final Pattern CONFIG_ID = Pattern.compile("[a-z0-9_\\-.]+");

    private final List<ConfigValidationError> errors = new ArrayList<>();

    public ConfigValidationResult result() {
        return new ConfigValidationResult(errors);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public void error(String file, String path, ConfigValidationCode code, String message) {
        errors.add(new ConfigValidationError(file, path, code, message));
    }

    public int schemaVersion(String file, ConfigurationSection section) {
        int version = intValue(file, section, ConfigKeys.SCHEMA_VERSION, ConfigSchemas.CURRENT);
        if (version != ConfigSchemas.CURRENT) {
            error(file, ConfigKeys.SCHEMA_VERSION, ConfigValidationCode.UNSUPPORTED_SCHEMA,
                    "unsupported schema version " + version + ", expected " + ConfigSchemas.CURRENT);
        }
        return version;
    }

    public String requiredString(String file, ConfigurationSection section, String path, String fallback) {
        return requiredString(file, section, path, path, fallback);
    }

    public String requiredStringAllowEmpty(String file, ConfigurationSection section, String path, String fallback) {
        return requiredStringAllowEmpty(file, section, path, path, fallback);
    }

    public String requiredStringAllowEmpty(String file, ConfigurationSection section, String path, String displayPath,
                                           String fallback) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required string is missing");
            return fallback;
        }
        if (!section.isString(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected string");
            return fallback;
        }
        return section.getString(path, fallback).trim();
    }

    public String requiredString(String file, ConfigurationSection section, String path, String displayPath,
                                 String fallback) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required string is missing");
            return fallback;
        }
        if (!section.isString(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected string");
            return fallback;
        }
        String value = section.getString(path, fallback).trim();
        if (value.isEmpty()) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE, "string must not be empty");
            return fallback;
        }
        return value;
    }

    public Optional<String> optionalNonBlankString(String file, ConfigurationSection section, String path) {
        return optionalNonBlankString(file, section, path, path);
    }

    public Optional<String> optionalNonBlankString(String file, ConfigurationSection section, String path,
                                                   String displayPath) {
        if (!section.contains(path)) {
            return Optional.empty();
        }
        if (!section.isString(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected string");
            return Optional.empty();
        }
        String value = section.getString(path, "").trim();
        if (value.isEmpty()) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE, "optional string must be omitted or non-empty");
            return Optional.empty();
        }
        return Optional.of(value);
    }

    public String optionalString(String file, ConfigurationSection section, String path, String fallback) {
        return optionalString(file, section, path, path, fallback);
    }

    public String optionalString(String file, ConfigurationSection section, String path, String displayPath,
                                 String fallback) {
        if (!section.contains(path)) {
            return fallback;
        }
        if (!section.isString(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected string");
            return fallback;
        }
        return section.getString(path, fallback);
    }

    public boolean booleanValue(String file, ConfigurationSection section, String path, boolean fallback) {
        return booleanValue(file, section, path, path, fallback);
    }

    public boolean booleanValue(String file, ConfigurationSection section, String path, String displayPath,
                                boolean fallback) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required boolean is missing");
            return fallback;
        }
        if (!section.isBoolean(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected boolean");
            return fallback;
        }
        return section.getBoolean(path, fallback);
    }

    public int intValue(String file, ConfigurationSection section, String path, int fallback) {
        return intValue(file, section, path, path, fallback);
    }

    public int intValue(String file, ConfigurationSection section, String path, String displayPath, int fallback) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required integer is missing");
            return fallback;
        }
        if (!section.isInt(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected integer");
            return fallback;
        }
        return section.getInt(path, fallback);
    }

    public double doubleValue(String file, ConfigurationSection section, String path, double fallback) {
        return doubleValue(file, section, path, path, fallback);
    }

    public double doubleValue(String file, ConfigurationSection section, String path, String displayPath,
                              double fallback) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required number is missing");
            return fallback;
        }
        if (!section.isDouble(path) && !section.isInt(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected number");
            return fallback;
        }
        double value = section.getDouble(path, fallback);
        if (!Double.isFinite(value)) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE, "number must be finite");
            return fallback;
        }
        return value;
    }

    public float floatValue(String file, ConfigurationSection section, String path, float fallback) {
        return (float) doubleValue(file, section, path, fallback);
    }

    public float floatValue(String file, ConfigurationSection section, String path, String displayPath,
                            float fallback) {
        return (float) doubleValue(file, section, path, displayPath, fallback);
    }

    public <E extends Enum<E>> E enumValue(String file, ConfigurationSection section, String path,
                                           Class<E> enumClass, E fallback) {
        return enumValue(file, section, path, path, enumClass, fallback);
    }

    public <E extends Enum<E>> E enumValue(String file, ConfigurationSection section, String path, String displayPath,
                                           Class<E> enumClass, E fallback) {
        String value = requiredString(file, section, path, displayPath, fallback.name());
        try {
            return Enum.valueOf(enumClass, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE,
                    "unknown " + enumClass.getSimpleName() + " value: " + value);
            return fallback;
        }
    }

    public List<String> stringList(String file, ConfigurationSection section, String path) {
        return stringList(file, section, path, path);
    }

    public List<String> stringList(String file, ConfigurationSection section, String path, String displayPath) {
        if (!section.contains(path)) {
            error(file, displayPath, ConfigValidationCode.MISSING, "required string list is missing");
            return List.of();
        }
        if (!section.isList(path)) {
            error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected string list");
            return List.of();
        }
        List<?> raw = section.getList(path, List.of());
        List<String> values = new ArrayList<>();
        for (int index = 0; index < raw.size(); index++) {
            Object value = raw.get(index);
            if (!(value instanceof String text)) {
                error(file, displayPath + "[" + index + "]", ConfigValidationCode.INVALID_TYPE, "expected string");
                continue;
            }
            values.add(text);
        }
        return List.copyOf(values);
    }

    public Optional<List<String>> optionalStringList(String file, ConfigurationSection section, String path) {
        if (!section.contains(path)) {
            return Optional.empty();
        }
        if (!section.isList(path)) {
            error(file, path, ConfigValidationCode.INVALID_TYPE, "expected string list");
            return Optional.empty();
        }
        return Optional.of(stringList(file, section, path));
    }

    public void validateLobbyConfig(RuntimeConfig runtimeConfig) {
        validateServerSettings(runtimeConfig.server());
        validateServerDistributionContract(runtimeConfig.server(), runtimeConfig.lobbyDistribution());
        validateLobbyDistribution(runtimeConfig.lobbyDistribution());
    }

    void validateServerSettings(ServerSettings server) {
        if (server.role() == ServerRole.MODE_LOBBY && server.modeId().isBlank()) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_MODE_ID, ConfigValidationCode.INVALID_VALUE,
                    "mode-id is required when server.role is MODE_LOBBY");
        }
    }

    void validateServerDistributionContract(ServerSettings server, LobbyDistributionSettings distribution) {
        if (server.role() == ServerRole.MODE_LOBBY) {
            if (!distribution.enabled()) {
                error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_ENABLED,
                        ConfigValidationCode.INVALID_VALUE,
                        "lobby distribution must be enabled when server.role is MODE_LOBBY");
            }
            if (!server.modeId().isBlank()
                    && !distribution.modeId().isBlank()
                    && !normalizedKey(server.modeId()).equals(normalizedKey(distribution.modeId()))) {
                error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID,
                        ConfigValidationCode.INVALID_VALUE,
                        "lobby-distribution.mode-id must match server.mode-id");
            }
            return;
        }

        if (distribution.enabled()) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_ENABLED,
                    ConfigValidationCode.INVALID_VALUE,
                    "lobby distribution can only be enabled when server.role is MODE_LOBBY");
        }
    }

    void validateLobbyDistribution(LobbyDistributionSettings distribution) {
        if (!distribution.enabled()) {
            return;
        }

        if (distribution.modeId().isBlank()) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID,
                    ConfigValidationCode.INVALID_VALUE,
                    "mode-id is required when lobby distribution is enabled");
        }
        if (distribution.preloadRadiusChunks() < 0) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_PRELOAD_RADIUS_CHUNKS,
                    ConfigValidationCode.INVALID_VALUE,
                    "preload radius must be greater than or equal to 0");
        }
        if (distribution.worlds().isEmpty()) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS,
                    ConfigValidationCode.INVALID_VALUE,
                    "at least one lobby world is required when lobby distribution is enabled");
        }

        Set<String> worldNames = validateLobbyWorlds(distribution.worlds());
        if (distribution.defaultWorld().isBlank()) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_DEFAULT_WORLD,
                    ConfigValidationCode.INVALID_VALUE,
                    "default-world is required when lobby distribution is enabled");
        } else if (!worldNames.contains(normalizedKey(distribution.defaultWorld()))) {
            error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_DEFAULT_WORLD,
                    ConfigValidationCode.INVALID_VALUE,
                    "default world '" + distribution.defaultWorld()
                            + "' is not listed in lobby-distribution.worlds");
        }
    }

    private Set<String> validateLobbyWorlds(List<LobbyWorldSettings> worlds) {
        Set<String> names = new LinkedHashSet<>();
        for (int index = 0; index < worlds.size(); index++) {
            LobbyWorldSettings world = worlds.get(index);
            String worldPath = ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS + "[" + index + "]";

            if (world.name().isBlank()) {
                error(ConfigFile.CONFIG.path(), child(worldPath, "name"), ConfigValidationCode.INVALID_VALUE,
                        "world name is required");
            } else {
                String normalized = normalizedKey(world.name());
                if (!names.add(normalized)) {
                    error(ConfigFile.CONFIG.path(), child(worldPath, "name"), ConfigValidationCode.DUPLICATE,
                            "duplicate lobby world name: " + world.name());
                }
            }

            if (world.capacity() <= 0) {
                error(ConfigFile.CONFIG.path(), child(worldPath, "capacity"), ConfigValidationCode.INVALID_VALUE,
                        "capacity must be greater than 0");
            }
            if (world.softCapacity() < 0) {
                error(ConfigFile.CONFIG.path(), child(worldPath, "soft-capacity"),
                        ConfigValidationCode.INVALID_VALUE,
                        "soft-capacity must be greater than or equal to 0");
            }
            if (world.softCapacity() > world.capacity()) {
                error(ConfigFile.CONFIG.path(), child(worldPath, "soft-capacity"),
                        ConfigValidationCode.INVALID_VALUE,
                        "soft-capacity must not be greater than capacity");
            }
            if (world.spawnId().isBlank()) {
                error(ConfigFile.CONFIG.path(), child(worldPath, "spawn-id"), ConfigValidationCode.INVALID_VALUE,
                        "spawn-id is required");
            }
        }
        return names;
    }

    public Material material(String file, ConfigurationSection section, String path, Material fallback) {
        return material(file, section, path, path, fallback);
    }

    public Material material(String file, ConfigurationSection section, String path, String displayPath,
                             Material fallback) {
        String raw = requiredString(file, section, path, displayPath, fallback.name());
        Material material = material(raw);
        if (material == null) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE, "unknown material: " + raw);
            return fallback;
        }
        if (!material.isItem()) {
            error(file, displayPath, ConfigValidationCode.INVALID_VALUE, "material is not an item: " + raw);
            return fallback;
        }
        return material;
    }

    private Material material(String raw) {
        NamespacedKey key = registryKey(raw);
        if (key == null) {
            return null;
        }
        try {
            return Registry.MATERIAL.get(key);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public void range(String file, String path, int value, int min, int max) {
        if (value < min || value > max) {
            error(file, path, ConfigValidationCode.INVALID_VALUE,
                    "value " + value + " is outside allowed range " + min + "-" + max);
        }
    }

    public void namespacedChannel(String file, String path, String value) {
        if (!NAMESPACED_CHANNEL.matcher(value).matches()) {
            error(file, path, ConfigValidationCode.INVALID_VALUE,
                    "expected namespaced plugin channel");
        }
    }

    public void configId(String file, String path, String value) {
        if (!CONFIG_ID.matcher(value).matches()) {
            error(file, path, ConfigValidationCode.INVALID_VALUE, "id must match " + CONFIG_ID.pattern());
        }
    }

    public void miniMessage(String file, String path, String value) {
        try {
            MiniMessage.miniMessage().deserialize(value);
        } catch (RuntimeException exception) {
            error(file, path, ConfigValidationCode.INVALID_VALUE,
                    "invalid MiniMessage format: " + exception.getMessage());
        }
    }

    private NamespacedKey registryKey(String rawKey) {
        String normalized = rawKey.trim().toLowerCase(Locale.ROOT);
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

    private String normalizedKey(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private String child(String base, String child) {
        return base + "." + child;
    }
}
