package com.yourserver.hub.config;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionService;
import com.yourserver.hub.action.ActionType;
import com.yourserver.hub.action.type.OpenMenuAction;
import com.yourserver.hub.config.model.CommandSettings;
import com.yourserver.hub.config.model.ConfigMetadata;
import com.yourserver.hub.config.model.DebugSettings;
import com.yourserver.hub.config.model.HotbarItemBehavior;
import com.yourserver.hub.config.model.HotbarItemDefinition;
import com.yourserver.hub.config.model.HotbarSettings;
import com.yourserver.hub.config.model.ItemDefinition;
import com.yourserver.hub.config.model.JoinCleanupSettings;
import com.yourserver.hub.config.model.JoinSettings;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.LobbyWorldSettings;
import com.yourserver.hub.config.model.MenuDefinition;
import com.yourserver.hub.config.model.MenuDiscovery;
import com.yourserver.hub.config.model.MenuFillerDefinition;
import com.yourserver.hub.config.model.MenuItemDefinition;
import com.yourserver.hub.config.model.MessageRegistry;
import com.yourserver.hub.config.model.PlaceholderSettings;
import com.yourserver.hub.config.model.ProtectionSettings;
import com.yourserver.hub.config.model.ProxyFallbackMode;
import com.yourserver.hub.config.model.ProxyFallbackSettings;
import com.yourserver.hub.config.model.ProxyMode;
import com.yourserver.hub.config.model.ProxySettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.config.model.ServerSettings;
import com.yourserver.hub.config.model.ServerStatusSettings;
import com.yourserver.hub.config.model.SpawnData;
import com.yourserver.hub.config.model.SpawnLocation;
import com.yourserver.hub.config.model.SpawnSettings;
import com.yourserver.hub.config.model.VisibilitySettings;
import com.yourserver.hub.visibility.VisibilityMode;
import com.yourserver.hub.config.model.WorldSettings;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.scope.WorldScopeMode;
import com.yourserver.network.shared.proxy.ProxyChannels;
import com.yourserver.network.shared.proxy.ProxyServerStatusRequest;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

public final class ConfigService {
    private static final Material FALLBACK_ITEM_MATERIAL = Material.STONE;
    private static final int MIN_MENU_SIZE = 9;
    private static final int MAX_MENU_SIZE = 54;
    private static final int MENU_ROW_SIZE = 9;
    private static final int MIN_HOTBAR_SLOT = 0;
    private static final int MAX_HOTBAR_SLOT = 8;
    private static final int MIN_ITEM_AMOUNT = 1;
    private static final int MAX_ITEM_AMOUNT = 64;
    private static final int MIN_PROXY_TIMEOUT_MS = 500;
    private static final int MAX_PROXY_TIMEOUT_MS = 60_000;
    private static final int MIN_PROXY_CONNECT_COOLDOWN_MS = 0;
    private static final int MAX_PROXY_CONNECT_COOLDOWN_MS = 60_000;
    private static final int MIN_SERVER_STATUS_UPDATE_INTERVAL_SECONDS = 1;
    private static final int MAX_SERVER_STATUS_UPDATE_INTERVAL_SECONDS = 3600;
    private static final int MIN_SERVER_STATUS_REQUEST_TIMEOUT_MS = 500;
    private static final int MAX_SERVER_STATUS_REQUEST_TIMEOUT_MS = 60_000;
    private static final int MIN_SERVER_STATUS_STALE_AFTER_SECONDS = 1;
    private static final int MAX_SERVER_STATUS_STALE_AFTER_SECONDS = 3600;
    private static final int MIN_SERVER_STATUS_MAX_SERVERS_PER_REQUEST = 1;
    private static final int MIN_PROTECTION_MESSAGE_COOLDOWN_MS = 0;
    private static final int MAX_PROTECTION_MESSAGE_COOLDOWN_MS = 60_000;
    private static final int MIN_VISIBILITY_TOGGLE_COOLDOWN_MS = 0;
    private static final int MAX_VISIBILITY_TOGGLE_COOLDOWN_MS = 60_000;
    private static final String INVALID_ID_FALLBACK = "invalid";
    private static final String EMPTY_STRING_FALLBACK = "";
    private static final Set<ActionType> JOIN_ACTION_TYPES = Set.of(
            ActionType.MESSAGE,
            ActionType.TITLE,
            ActionType.ACTIONBAR,
            ActionType.SOUND,
            ActionType.POTION_EFFECT
    );

    private final JavaPlugin plugin;
    private final ActionService actionService;
    private final AtomicReference<RuntimeConfig> current = new AtomicReference<>();

    public ConfigService(JavaPlugin plugin) {
        this(plugin, new ActionService());
    }

    public ConfigService(JavaPlugin plugin, ActionService actionService) {
        this.plugin = plugin;
        this.actionService = actionService;
    }

    public synchronized ConfigReloadResult loadInitial() {
        ensureDefaultFiles();
        return reload();
    }

    public synchronized ConfigReloadResult reload() {
        long started = System.nanoTime();
        ConfigValidator validator = new ConfigValidator();

        YamlConfiguration config = loadYaml(new File(plugin.getDataFolder(), ConfigFile.CONFIG.path()),
                ConfigFile.CONFIG.path(), validator);
        YamlConfiguration messages = loadYaml(new File(plugin.getDataFolder(), ConfigFile.MESSAGES.path()),
                ConfigFile.MESSAGES.path(), validator);
        YamlConfiguration items = loadYaml(new File(plugin.getDataFolder(), ConfigFile.ITEMS.path()),
                ConfigFile.ITEMS.path(), validator);
        YamlConfiguration data = loadYaml(new File(plugin.getDataFolder(), ConfigFile.DATA.path()),
                ConfigFile.DATA.path(), validator);

        RuntimeConfig candidate = parseRuntime(config, messages, items, data, validator);
        ConfigValidationResult validation = validator.result();
        long durationMs = (System.nanoTime() - started) / 1_000_000L;

        return applyReloadCandidate(candidate, validation, durationMs);
    }

    public RuntimeConfig current() {
        RuntimeConfig runtimeConfig = current.get();
        if (runtimeConfig == null) {
            throw new IllegalStateException("Runtime config is not loaded");
        }
        return runtimeConfig;
    }

    public Optional<RuntimeConfig> currentOptional() {
        return Optional.ofNullable(current.get());
    }

    ConfigReloadResult applyReloadCandidate(RuntimeConfig candidate, ConfigValidationResult validation,
                                            long durationMs) {
        if (!validation.valid()) {
            return ConfigReloadResult.failed(validation.errors(), durationMs);
        }

        current.set(candidate);
        return ConfigReloadResult.success(candidate, durationMs);
    }

    public synchronized void saveSpawnData(SpawnData spawnData) {
        YamlConfiguration data = new YamlConfiguration();
        data.set(ConfigKeys.SCHEMA_VERSION, ConfigSchemas.CURRENT);
        spawnData.global().ifPresent(location ->
                writeSpawnLocation(data.createSection(ConfigKeys.Data.SPAWNS_GLOBAL), location));
        if (!spawnData.worldSpawns().isEmpty()) {
            ConfigurationSection worlds = data.createSection(ConfigKeys.Data.SPAWNS_WORLDS);
            spawnData.worldSpawns().forEach((key, location) ->
                    writeSpawnLocation(worlds.createSection(key), location));
        }

        try {
            data.save(new File(plugin.getDataFolder(), ConfigFile.DATA.path()));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save " + ConfigFile.DATA.path(), exception);
        }

        RuntimeConfig runtimeConfig = current.get();
        if (runtimeConfig != null) {
            current.set(withSpawnData(runtimeConfig, spawnData));
        }
    }

    private void ensureDefaultFiles() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data directory: " + plugin.getDataFolder());
        }

        saveDefaultResource(ConfigFile.CONFIG);
        saveDefaultResource(ConfigFile.MESSAGES);
        saveDefaultResource(ConfigFile.ITEMS);
        saveDefaultResource(ConfigFile.DATA);

        File menusDirectory = new File(plugin.getDataFolder(), ConfigFile.MENUS_DIRECTORY.path());
        if (!menusDirectory.exists() && !menusDirectory.mkdirs()) {
            plugin.getLogger().warning("Could not create menus directory: " + menusDirectory);
        }
        if (!retainLegacyDefaultMenu(menusDirectory)) {
            saveDefaultResource(ConfigFile.DEFAULT_MENU);
        }
    }

    private boolean retainLegacyDefaultMenu(File menusDirectory) {
        File legacyMenu = new File(menusDirectory, "default.yml");
        File currentMenu = new File(menusDirectory, "server_selector.yml");
        if (!legacyMenu.exists() || currentMenu.exists()) {
            return false;
        }

        try {
            Files.move(legacyMenu.toPath(), currentMenu.toPath());
            plugin.getLogger().info("Migrated legacy menu file default.yml to server_selector.yml.");
            warnOnMigratedMenuIdMismatch(currentMenu);
            return false;
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not migrate legacy menu file default.yml to server_selector.yml: "
                    + exception.getMessage());
            return true;
        }
    }

    private void warnOnMigratedMenuIdMismatch(File menuFile) {
        String fileName = menuFile.getName();
        int extensionIndex = fileName.lastIndexOf('.');
        String expectedMenuId = extensionIndex >= 0 ? fileName.substring(0, extensionIndex) : fileName;

        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(menuFile);
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().warning("Migrated menu file " + fileName
                    + " could not be checked for id consistency: " + exception.getMessage());
            return;
        }

        String configuredMenuId = yaml.getString(ConfigKeys.Common.ID, "").trim();
        if (configuredMenuId.equals(expectedMenuId)) {
            return;
        }

        plugin.getLogger().warning("Migrated menu file " + fileName + " still declares id '" + configuredMenuId
                + "'. Update '" + ConfigKeys.Common.ID + "' to '" + expectedMenuId
                + "' so OPEN_MENU references keep working.");
    }

    private void saveDefaultResource(ConfigFile configFile) {
        File target = new File(plugin.getDataFolder(), configFile.path());
        if (!target.exists()) {
            plugin.saveResource(configFile.path(), false);
        }
    }

    private YamlConfiguration loadYaml(File file, String displayName, ConfigValidator validator) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            validator.error(displayName, ConfigKeys.SCHEMA_VERSION, ConfigValidationCode.FILE_LOAD_FAILED,
                    exception.getMessage());
        }
        return yaml;
    }

    private RuntimeConfig parseRuntime(YamlConfiguration config, YamlConfiguration messages, YamlConfiguration items,
                                       YamlConfiguration data, ConfigValidator validator) {
        int schemaVersion = validator.schemaVersion(ConfigFile.CONFIG.path(), config);
        validator.schemaVersion(ConfigFile.MESSAGES.path(), messages);
        validator.schemaVersion(ConfigFile.ITEMS.path(), items);
        validator.schemaVersion(ConfigFile.DATA.path(), data);

        MessageRegistry messageRegistry = parseMessages(messages, validator);
        MenuDiscovery menuDiscovery = discoverMenus(validator);
        HotbarSettings hotbarSettings = parseHotbar(items, validator);
        SpawnData spawnData = parseSpawnData(data, validator);

        RuntimeConfig runtimeConfig = new RuntimeConfig(
                new ConfigMetadata(schemaVersion, Instant.now()),
                parseServer(config, validator),
                parseLobbyDistribution(config, validator),
                parseCommands(config, validator),
                parseDebug(config, validator),
                parseWorlds(config, validator),
                parseSpawnSettings(config, validator),
                parseJoin(config, validator),
                parseProxy(config, validator),
                parseServerStatus(config, validator),
                parseProtection(config, validator),
                parseVisibility(config, validator),
                parsePlaceholders(config, validator),
                hotbarSettings,
                menuDiscovery,
                messageRegistry,
                spawnData
        );
        validateActionReferences(runtimeConfig, validator);
        validator.validateLobbyConfig(runtimeConfig);
        return runtimeConfig;
    }

    private ServerSettings parseServer(YamlConfiguration config, ConfigValidator validator) {
        String serverId = validator.requiredString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_ID, INVALID_ID_FALLBACK);
        validateConfigId(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_ID, serverId, validator);
        ServerRole role = serverRole(config, validator);
        String modeId = validator.requiredStringAllowEmpty(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_MODE_ID, EMPTY_STRING_FALLBACK);
        return new ServerSettings(serverId, role, modeId);
    }

    private LobbyDistributionSettings parseLobbyDistribution(YamlConfiguration config, ConfigValidator validator) {
        boolean enabled = validator.booleanValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_ENABLED, false);
        String modeId = validator.optionalString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_MODE_ID, EMPTY_STRING_FALLBACK).trim();
        LobbyDistributionStrategy strategy = lobbyDistributionStrategy(config, validator);
        boolean autoLoadWorldsOnStart = validator.booleanValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_AUTO_LOAD_WORLDS_ON_START, true);
        boolean preloadSpawnChunksOnStart = validator.booleanValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_PRELOAD_SPAWN_CHUNKS_ON_START, true);
        int preloadRadiusChunks = validator.intValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_PRELOAD_RADIUS_CHUNKS, 4);
        String defaultWorld = validator.optionalString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_DEFAULT_WORLD, EMPTY_STRING_FALLBACK).trim();
        List<LobbyWorldSettings> worlds = parseLobbyWorlds(config, validator, enabled);

        return new LobbyDistributionSettings(
                enabled,
                modeId,
                strategy,
                autoLoadWorldsOnStart,
                preloadSpawnChunksOnStart,
                preloadRadiusChunks,
                defaultWorld,
                worlds
        );
    }

    static ServerRole parseServerRole(String value, ConfigValidator validator) {
        return ServerRole.fromConfigValue(value).orElseGet(() -> {
            validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_ROLE,
                    ConfigValidationCode.INVALID_VALUE, "unknown server role: " + value);
            return ServerRole.MAIN_HUB;
        });
    }

    static LobbyDistributionStrategy parseLobbyDistributionStrategy(String value, ConfigValidator validator) {
        return LobbyDistributionStrategy.fromConfigValue(value).orElseGet(() -> {
            validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_STRATEGY,
                    ConfigValidationCode.INVALID_VALUE, "unknown lobby distribution strategy: " + value);
            return LobbyDistributionStrategy.LEAST_PLAYERS;
        });
    }

    private ServerRole serverRole(YamlConfiguration config, ConfigValidator validator) {
        String raw = validator.requiredString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_ROLE, ServerRole.MAIN_HUB.name());
        return parseServerRole(raw, validator);
    }

    private LobbyDistributionStrategy lobbyDistributionStrategy(YamlConfiguration config, ConfigValidator validator) {
        if (!config.contains(ConfigKeys.Config.LOBBY_DISTRIBUTION_STRATEGY)) {
            return LobbyDistributionStrategy.LEAST_PLAYERS;
        }
        String raw = validator.optionalString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.LOBBY_DISTRIBUTION_STRATEGY, LobbyDistributionStrategy.LEAST_PLAYERS.name());
        return parseLobbyDistributionStrategy(raw, validator);
    }

    private List<LobbyWorldSettings> parseLobbyWorlds(YamlConfiguration config, ConfigValidator validator,
                                                      boolean distributionEnabled) {
        if (!distributionEnabled) {
            return List.of();
        }
        if (!config.contains(ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS)) {
            validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS,
                    ConfigValidationCode.MISSING,
                    "at least one lobby world is required when lobby distribution is enabled");
            return List.of();
        }
        if (!config.isList(ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS)) {
            validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS,
                    ConfigValidationCode.INVALID_TYPE, "expected lobby worlds list");
            return List.of();
        }

        List<?> entries = config.getList(ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS, List.of());
        List<LobbyWorldSettings> worlds = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            String worldPath = ConfigKeys.Config.LOBBY_DISTRIBUTION_WORLDS + "[" + index + "]";
            Object entry = entries.get(index);
            if (!(entry instanceof Map<?, ?> values)) {
                validator.error(ConfigFile.CONFIG.path(), worldPath, ConfigValidationCode.INVALID_TYPE,
                        "lobby world must be a map");
                continue;
            }
            worlds.add(new LobbyWorldSettings(
                    mapString(values, worldPath, "name", EMPTY_STRING_FALLBACK, validator),
                    mapBoolean(values, worldPath, ConfigKeys.Common.ENABLED, true, validator),
                    mapBoolean(values, worldPath, "accepting-new-players", true, validator),
                    mapInt(values, worldPath, "capacity", 0, validator),
                    mapInt(values, worldPath, "soft-capacity", 0, validator),
                    mapString(values, worldPath, "spawn-id", EMPTY_STRING_FALLBACK, validator)
            ));
        }
        return worlds;
    }

    private CommandSettings parseCommands(YamlConfiguration config, ConfigValidator validator) {
        return new CommandSettings(
                validator.requiredStringAllowEmpty(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.HUBCORE_PERMISSION, EMPTY_STRING_FALLBACK),
                validator.requiredStringAllowEmpty(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.HUB_PERMISSION, EMPTY_STRING_FALLBACK),
                validator.optionalString(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.HUB_MODE_LOBBY_TARGET_SERVER, "hub").trim(),
                validator.requiredStringAllowEmpty(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.SETHUB_PERMISSION, EMPTY_STRING_FALLBACK)
        );
    }

    private DebugSettings parseDebug(YamlConfiguration config, ConfigValidator validator) {
        return new DebugSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.DEBUG_ENABLED, false)
        );
    }

    private WorldSettings parseWorlds(YamlConfiguration config, ConfigValidator validator) {
        WorldScopeMode mode = validator.enumValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.WORLDS_MODE, WorldScopeMode.class, WorldScopeMode.ALL);
        List<String> configuredNames = validator.stringList(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.WORLDS_NAMES);
        Set<String> names = new LinkedHashSet<>();
        for (int index = 0; index < configuredNames.size(); index++) {
            String name = configuredNames.get(index).trim();
            if (name.isEmpty()) {
                validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.WORLDS_NAMES + "[" + index + "]",
                        ConfigValidationCode.INVALID_VALUE, "world name must not be empty");
                continue;
            }
            names.add(name.toLowerCase(Locale.ROOT));
        }
        if (mode != WorldScopeMode.ALL && names.isEmpty()) {
            validator.error(ConfigFile.CONFIG.path(), ConfigKeys.Config.WORLDS_NAMES,
                    ConfigValidationCode.INVALID_VALUE, "world names are required for " + mode + " mode");
        }
        return new WorldSettings(mode, names);
    }

    private SpawnSettings parseSpawnSettings(YamlConfiguration config, ConfigValidator validator) {
        return new SpawnSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.SPAWN_TELEPORT_ON_JOIN, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.SPAWN_TELEPORT_ON_RESPAWN, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.SPAWN_VOID_RESCUE, true)
        );
    }

    private JoinSettings parseJoin(YamlConfiguration config, ConfigValidator validator) {
        JoinCleanupSettings cleanup = new JoinCleanupSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_CLEANUP_CLEAR_CURSOR, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_CLEANUP_RESET_EXP, false),
                validator.booleanValue(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.JOIN_CLEANUP_CLEAR_POTION_EFFECTS, false)
        );
        GameMode gameMode = validator.enumValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.JOIN_GAMEMODE, GameMode.class, GameMode.ADVENTURE);
        return new JoinSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_HEAL, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_FEED, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_EXTINGUISH, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_CLEAR_INVENTORY, true),
                cleanup,
                gameMode,
                readActions(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.JOIN_ACTIONS,
                        ConfigKeys.Config.JOIN_ACTIONS, validator)
        );
    }

    private ProxySettings parseProxy(YamlConfiguration config, ConfigValidator validator) {
        ProxyMode mode = validator.enumValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.PROXY_MODE, ProxyMode.class, ProxyMode.VELOCITY);
        String channel = validator.requiredString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.PROXY_CHANNEL, ProxyChannels.CONNECT_CHANNEL);
        validator.namespacedChannel(ConfigFile.CONFIG.path(), ConfigKeys.Config.PROXY_CHANNEL, channel);

        int timeoutMs = validator.intValue(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.PROXY_REQUEST_TIMEOUT_MS, 5000);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.PROXY_REQUEST_TIMEOUT_MS,
                timeoutMs, MIN_PROXY_TIMEOUT_MS, MAX_PROXY_TIMEOUT_MS);

        int connectCooldownMs = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.PROXY_CONNECT_COOLDOWN_MS,
                ConfigKeys.Config.PROXY_CONNECT_COOLDOWN_MS, 2000, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.PROXY_CONNECT_COOLDOWN_MS,
                connectCooldownMs, MIN_PROXY_CONNECT_COOLDOWN_MS, MAX_PROXY_CONNECT_COOLDOWN_MS);

        ProxyFallbackSettings fallback = new ProxyFallbackSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.PROXY_FALLBACK_ENABLED, false),
                validator.enumValue(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.PROXY_FALLBACK_MODE, ProxyFallbackMode.class,
                        ProxyFallbackMode.BUNGEE_COMPAT),
                validator.requiredString(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.PROXY_FALLBACK_CHANNEL, ProxyChannels.BUNGEE_COMPAT_CHANNEL)
        );
        return new ProxySettings(mode, channel, timeoutMs, connectCooldownMs, fallback);
    }

    private ServerStatusSettings parseServerStatus(YamlConfiguration config, ConfigValidator validator) {
        boolean enabled = optionalBoolean(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_ENABLED,
                ConfigKeys.Config.SERVER_STATUS_ENABLED, true, validator);

        String channel = optionalNonBlankString(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_CHANNEL,
                ConfigKeys.Config.SERVER_STATUS_CHANNEL,
                ProxyChannels.STATUS_CHANNEL, validator);
        validator.namespacedChannel(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_STATUS_CHANNEL, channel);

        int updateIntervalSeconds = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_UPDATE_INTERVAL_SECONDS,
                ConfigKeys.Config.SERVER_STATUS_UPDATE_INTERVAL_SECONDS, 5, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_STATUS_UPDATE_INTERVAL_SECONDS,
                updateIntervalSeconds, MIN_SERVER_STATUS_UPDATE_INTERVAL_SECONDS,
                MAX_SERVER_STATUS_UPDATE_INTERVAL_SECONDS);

        int requestTimeoutMs = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_REQUEST_TIMEOUT_MS,
                ConfigKeys.Config.SERVER_STATUS_REQUEST_TIMEOUT_MS, 3000, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_STATUS_REQUEST_TIMEOUT_MS,
                requestTimeoutMs, MIN_SERVER_STATUS_REQUEST_TIMEOUT_MS, MAX_SERVER_STATUS_REQUEST_TIMEOUT_MS);

        int staleAfterSeconds = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_STALE_AFTER_SECONDS,
                ConfigKeys.Config.SERVER_STATUS_STALE_AFTER_SECONDS, 15, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_STATUS_STALE_AFTER_SECONDS,
                staleAfterSeconds, MIN_SERVER_STATUS_STALE_AFTER_SECONDS, MAX_SERVER_STATUS_STALE_AFTER_SECONDS);

        int maxServersPerRequest = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_MAX_SERVERS_PER_REQUEST,
                ConfigKeys.Config.SERVER_STATUS_MAX_SERVERS_PER_REQUEST,
                ProxyServerStatusRequest.MAX_SERVER_IDS, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.SERVER_STATUS_MAX_SERVERS_PER_REQUEST,
                maxServersPerRequest, MIN_SERVER_STATUS_MAX_SERVERS_PER_REQUEST,
                ProxyServerStatusRequest.MAX_SERVER_IDS);

        boolean showInMenu = optionalBoolean(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.SERVER_STATUS_SHOW_IN_MENU,
                ConfigKeys.Config.SERVER_STATUS_SHOW_IN_MENU, true, validator);
        ServerStatusSettings.ClickSettings click = new ServerStatusSettings.ClickSettings(
                optionalBoolean(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_BLOCK_OFFLINE,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_BLOCK_OFFLINE, true, validator),
                optionalBoolean(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_BLOCK_NOT_REGISTERED,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_BLOCK_NOT_REGISTERED, true, validator),
                optionalEnum(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_UNKNOWN_POLICY,
                        ConfigKeys.Config.SERVER_STATUS_CLICK_UNKNOWN_POLICY,
                        ServerStatusSettings.UnknownPolicy.class,
                        ServerStatusSettings.UnknownPolicy.ALLOW, validator)
        );
        return new ServerStatusSettings(enabled, channel, updateIntervalSeconds, requestTimeoutMs, staleAfterSeconds,
                maxServersPerRequest, showInMenu, click);
    }

    private ProtectionSettings parseProtection(YamlConfiguration config, ConfigValidator validator) {
        int messageCooldownMs = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.PROTECTION_MESSAGE_COOLDOWN_MS,
                ConfigKeys.Config.PROTECTION_MESSAGE_COOLDOWN_MS, 1500, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.PROTECTION_MESSAGE_COOLDOWN_MS,
                messageCooldownMs, MIN_PROTECTION_MESSAGE_COOLDOWN_MS, MAX_PROTECTION_MESSAGE_COOLDOWN_MS);

        return new ProtectionSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_BLOCK_BREAK, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_BLOCK_PLACE, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_BLOCK_INTERACT, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_ITEM_DROP, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_ITEM_PICKUP, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_PVP, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_HUNGER, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_WEATHER, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_DAMAGE, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_MOB_SPAWN, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_DEATH_MESSAGE, true),
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.PROTECTION_OFFHAND_SWAP, true),
                messageCooldownMs
        );
    }

    private VisibilitySettings parseVisibility(YamlConfiguration config, ConfigValidator validator) {
        int toggleCooldownMs = optionalInt(ConfigFile.CONFIG.path(), config,
                ConfigKeys.Config.VISIBILITY_TOGGLE_COOLDOWN_MS,
                ConfigKeys.Config.VISIBILITY_TOGGLE_COOLDOWN_MS, 3000, validator);
        validator.range(ConfigFile.CONFIG.path(), ConfigKeys.Config.VISIBILITY_TOGGLE_COOLDOWN_MS,
                toggleCooldownMs, MIN_VISIBILITY_TOGGLE_COOLDOWN_MS, MAX_VISIBILITY_TOGGLE_COOLDOWN_MS);

        return new VisibilitySettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config, ConfigKeys.Config.VISIBILITY_ENABLED, true),
                validator.enumValue(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.VISIBILITY_DEFAULT_MODE, VisibilityMode.class, VisibilityMode.SHOWN),
                toggleCooldownMs
        );
    }

    private PlaceholderSettings parsePlaceholders(YamlConfiguration config, ConfigValidator validator) {
        return new PlaceholderSettings(
                validator.booleanValue(ConfigFile.CONFIG.path(), config,
                        ConfigKeys.Config.PLACEHOLDERS_PLACEHOLDERAPI, true)
        );
    }

    private MessageRegistry parseMessages(YamlConfiguration messages, ConfigValidator validator) {
        Map<String, String> flattened = new LinkedHashMap<>();
        collectStrings(messages, "", flattened);

        String prefix = validator.requiredString(ConfigFile.MESSAGES.path(), messages,
                ConfigKeys.Messages.PREFIX, EMPTY_STRING_FALLBACK);
        validator.miniMessage(ConfigFile.MESSAGES.path(), ConfigKeys.Messages.PREFIX, prefix);

        for (MessageKey key : MessageKey.values()) {
            String value = flattened.get(key.path());
            if (value == null) {
                validator.error(ConfigFile.MESSAGES.path(), key.path(), ConfigValidationCode.MISSING,
                        "required message is missing");
                continue;
            }
            validator.miniMessage(ConfigFile.MESSAGES.path(), key.path(), value);
        }
        return new MessageRegistry(flattened);
    }

    private void collectStrings(ConfigurationSection section, String prefix, Map<String, String> output) {
        for (String key : section.getKeys(false)) {
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            if (section.isConfigurationSection(key)) {
                collectStrings(section.getConfigurationSection(key), path, output);
            } else if (section.isString(key)) {
                output.put(path, section.getString(key, ""));
            }
        }
    }

    private HotbarSettings parseHotbar(YamlConfiguration items, ConfigValidator validator) {
        boolean lockManagedItems = validator.booleanValue(ConfigFile.ITEMS.path(), items,
                ConfigKeys.Hotbar.LOCK_MANAGED_ITEMS, true);

        ConfigurationSection itemRoot = items.getConfigurationSection(ConfigKeys.Hotbar.ITEMS);
        if (itemRoot == null) {
            validator.error(ConfigFile.ITEMS.path(), ConfigKeys.Hotbar.ITEMS, ConfigValidationCode.MISSING,
                    "hotbar items section is missing");
            return new HotbarSettings(lockManagedItems, Map.of());
        }

        Map<String, HotbarItemDefinition> definitions = new LinkedHashMap<>();
        Set<Integer> usedSlots = new LinkedHashSet<>();
        for (String itemId : itemRoot.getKeys(false)) {
            String itemPath = child(ConfigKeys.Hotbar.ITEMS, itemId);
            validateConfigId(ConfigFile.ITEMS.path(), itemPath, itemId, validator);

            ConfigurationSection itemSection = itemRoot.getConfigurationSection(itemId);
            if (itemSection == null) {
                validator.error(ConfigFile.ITEMS.path(), itemPath, ConfigValidationCode.INVALID_TYPE,
                        "hotbar item must be a section");
                continue;
            }

            int slot = validator.intValue(ConfigFile.ITEMS.path(), itemSection, ConfigKeys.Common.SLOT,
                    child(itemPath, ConfigKeys.Common.SLOT), 0);
            validator.range(ConfigFile.ITEMS.path(), child(itemPath, ConfigKeys.Common.SLOT),
                    slot, MIN_HOTBAR_SLOT, MAX_HOTBAR_SLOT);
            if (!usedSlots.add(slot)) {
                validator.error(ConfigFile.ITEMS.path(), child(itemPath, ConfigKeys.Common.SLOT),
                        ConfigValidationCode.DUPLICATE, "duplicate hotbar slot: " + slot);
            }

            Optional<HotbarItemBehavior> behavior = Optional.empty();
            if (itemSection.contains(ConfigKeys.Hotbar.BEHAVIOR)) {
                behavior = Optional.of(validator.enumValue(ConfigFile.ITEMS.path(), itemSection,
                        ConfigKeys.Hotbar.BEHAVIOR, child(itemPath, ConfigKeys.Hotbar.BEHAVIOR),
                        HotbarItemBehavior.class, HotbarItemBehavior.PLAYER_VISIBILITY_TOGGLE));
            }

            Optional<ItemDefinition> item = Optional.empty();
            Map<VisibilityMode, ItemDefinition> stateItems = new LinkedHashMap<>();
            if (behavior.isPresent()) {
                stateItems.put(VisibilityMode.SHOWN, readStateItem(itemSection, itemPath,
                        ConfigKeys.Hotbar.STATE_SHOWN, validator));
                stateItems.put(VisibilityMode.HIDDEN, readStateItem(itemSection, itemPath,
                        ConfigKeys.Hotbar.STATE_HIDDEN, validator));
            } else {
                item = Optional.of(readRequiredItemDefinition(ConfigFile.ITEMS.path(), itemSection,
                        ConfigKeys.Common.ITEM, child(itemPath, ConfigKeys.Common.ITEM), validator));
            }

            List<Action> actions = readActions(ConfigFile.ITEMS.path(), itemSection,
                    ConfigKeys.Common.ACTIONS, child(itemPath, ConfigKeys.Common.ACTIONS), validator);
            if (behavior.isPresent() && !actions.isEmpty()) {
                validator.error(ConfigFile.ITEMS.path(), child(itemPath, ConfigKeys.Common.ACTIONS),
                        ConfigValidationCode.INVALID_VALUE, "behavior item must not define public actions");
            }

            definitions.put(itemId, new HotbarItemDefinition(
                    itemId,
                    slot,
                    validator.optionalNonBlankString(ConfigFile.ITEMS.path(), itemSection,
                            ConfigKeys.Common.PERMISSION, child(itemPath, ConfigKeys.Common.PERMISSION)),
                    behavior,
                    item,
                    stateItems,
                    actions
            ));
        }

        return new HotbarSettings(lockManagedItems, definitions);
    }

    private ItemDefinition readStateItem(ConfigurationSection itemSection, String itemPath, String state,
                                         ConfigValidator validator) {
        String stateItemPath = child(child(child(itemPath, ConfigKeys.Hotbar.STATES), state), ConfigKeys.Common.ITEM);
        ConfigurationSection stateItemSection = itemSection.getConfigurationSection(
                ConfigKeys.Hotbar.STATES + "." + state + "." + ConfigKeys.Common.ITEM);
        if (stateItemSection == null) {
            validator.error(ConfigFile.ITEMS.path(), stateItemPath, ConfigValidationCode.MISSING,
                    "state item is missing");
            return fallbackItem();
        }
        return readItemDefinition(ConfigFile.ITEMS.path(), stateItemSection, stateItemPath, validator);
    }

    private MenuDiscovery discoverMenus(ConfigValidator validator) {
        File menusDirectory = new File(plugin.getDataFolder(), ConfigFile.MENUS_DIRECTORY.path());
        File[] files = menusDirectory.listFiles(file -> file.isFile()
                && (file.getName().endsWith(".yml") || file.getName().endsWith(".yaml")));
        if (files == null) {
            return new MenuDiscovery(Map.of());
        }

        List<File> sortedFiles = new ArrayList<>(List.of(files));
        sortedFiles.sort(Comparator.comparing(File::getName));

        Map<String, MenuDefinition> discovered = new LinkedHashMap<>();
        for (File file : sortedFiles) {
            String displayName = ConfigFile.MENUS_DIRECTORY.path() + "/" + file.getName();
            YamlConfiguration menuYaml = loadYaml(file, displayName, validator);
            validator.schemaVersion(displayName, menuYaml);
            MenuDefinition menu = parseMenu(displayName, menuYaml, validator);
            if (discovered.containsKey(menu.id())) {
                validator.error(displayName, ConfigKeys.Common.ID, ConfigValidationCode.DUPLICATE,
                        "duplicate menu id: " + menu.id());
                continue;
            }
            discovered.put(menu.id(), menu);
        }
        return new MenuDiscovery(discovered);
    }

    private MenuDefinition parseMenu(String file, YamlConfiguration menu, ConfigValidator validator) {
        String id = validator.requiredString(file, menu, ConfigKeys.Common.ID, INVALID_ID_FALLBACK);
        validateConfigId(file, ConfigKeys.Common.ID, id, validator);
        String title = validator.requiredString(file, menu, ConfigKeys.Common.TITLE, EMPTY_STRING_FALLBACK);
        validator.miniMessage(file, ConfigKeys.Common.TITLE, title);
        int size = validator.intValue(file, menu, ConfigKeys.Common.SIZE, MIN_MENU_SIZE);
        if (size < MIN_MENU_SIZE || size > MAX_MENU_SIZE || size % MENU_ROW_SIZE != 0) {
            validator.error(file, ConfigKeys.Common.SIZE, ConfigValidationCode.INVALID_VALUE,
                    "menu size must be a multiple of 9 between 9 and 54");
        }

        Optional<MenuFillerDefinition> filler = Optional.empty();
        if (menu.contains(ConfigKeys.Menu.FILLER_ENABLED)) {
            boolean fillerEnabled = validator.booleanValue(file, menu, ConfigKeys.Menu.FILLER_ENABLED, false);
            if (fillerEnabled) {
                ItemDefinition fillerItem = readRequiredItemDefinition(file, menu, ConfigKeys.Menu.FILLER_ITEM,
                        ConfigKeys.Menu.FILLER_ITEM, validator);
                filler = Optional.of(new MenuFillerDefinition(true, fillerItem));
            }
        }

        Map<String, MenuItemDefinition> itemDefinitions = new LinkedHashMap<>();
        ConfigurationSection itemsSection = menu.getConfigurationSection(ConfigKeys.Common.ITEMS);
        if (itemsSection != null) {
            Set<Integer> usedSlots = new LinkedHashSet<>();
            for (String itemId : itemsSection.getKeys(false)) {
                String itemPath = child(ConfigKeys.Common.ITEMS, itemId);
                validateConfigId(file, itemPath, itemId, validator);
                ConfigurationSection itemSection = itemsSection.getConfigurationSection(itemId);
                if (itemSection == null) {
                    validator.error(file, itemPath, ConfigValidationCode.INVALID_TYPE, "menu item must be a section");
                    continue;
                }
                int slot = validator.intValue(file, itemSection, ConfigKeys.Common.SLOT,
                        child(itemPath, ConfigKeys.Common.SLOT), 0);
                validator.range(file, child(itemPath, ConfigKeys.Common.SLOT), slot, 0, Math.max(0, size - 1));
                if (!usedSlots.add(slot)) {
                    validator.error(file, child(itemPath, ConfigKeys.Common.SLOT),
                            ConfigValidationCode.DUPLICATE, "duplicate menu slot: " + slot);
                }
                ItemDefinition item = readRequiredItemDefinition(file, itemSection, ConfigKeys.Common.ITEM,
                        child(itemPath, ConfigKeys.Common.ITEM), validator);
                itemDefinitions.put(itemId, new MenuItemDefinition(
                        itemId,
                        slot,
                        validator.optionalNonBlankString(file, itemSection, ConfigKeys.Common.PERMISSION,
                                child(itemPath, ConfigKeys.Common.PERMISSION)),
                        item,
                        readActions(file, itemSection, ConfigKeys.Common.ACTIONS,
                                child(itemPath, ConfigKeys.Common.ACTIONS), validator)
                ));
            }
        }

        return new MenuDefinition(id, file, title, size, filler, itemDefinitions);
    }

    SpawnData parseSpawnData(YamlConfiguration data, ConfigValidator validator) {
        Optional<SpawnLocation> global = Optional.empty();
        ConfigurationSection globalSection = data.getConfigurationSection(ConfigKeys.Data.SPAWNS_GLOBAL);
        if (globalSection != null && !globalSection.getKeys(false).isEmpty()) {
            global = Optional.of(parseSpawnLocation(globalSection, ConfigKeys.Data.SPAWNS_GLOBAL, validator));
        } else if (data.contains(ConfigKeys.Data.SPAWNS_GLOBAL)) {
            validator.error(ConfigFile.DATA.path(), ConfigKeys.Data.SPAWNS_GLOBAL,
                    ConfigValidationCode.INVALID_TYPE, "spawn must be a section");
        } else {
            ConfigurationSection legacySpawn = data.getConfigurationSection(ConfigKeys.Data.SPAWN);
            if (legacySpawn != null && !legacySpawn.getKeys(false).isEmpty()) {
                global = Optional.of(parseSpawnLocation(legacySpawn, ConfigKeys.Data.SPAWN, validator));
            } else if (data.contains(ConfigKeys.Data.SPAWN)) {
                validator.error(ConfigFile.DATA.path(), ConfigKeys.Data.SPAWN,
                        ConfigValidationCode.INVALID_TYPE, "spawn must be a section");
            }
        }

        Map<String, SpawnLocation> worldSpawns = new LinkedHashMap<>();
        ConfigurationSection worldsSection = data.getConfigurationSection(ConfigKeys.Data.SPAWNS_WORLDS);
        if (worldsSection != null) {
            for (String key : worldsSection.getKeys(false)) {
                String displayPath = child(ConfigKeys.Data.SPAWNS_WORLDS, key);
                ConfigurationSection worldSpawn = worldsSection.getConfigurationSection(key);
                if (worldSpawn == null) {
                    validator.error(ConfigFile.DATA.path(), displayPath,
                            ConfigValidationCode.INVALID_TYPE, "world spawn must be a section");
                    continue;
                }
                String normalizedKey = normalizeSpawnKey(key);
                if (worldSpawns.containsKey(normalizedKey)) {
                    validator.error(ConfigFile.DATA.path(), displayPath, ConfigValidationCode.DUPLICATE,
                            "duplicate world spawn key after normalization: " + key);
                    continue;
                }
                worldSpawns.put(normalizedKey, parseSpawnLocation(worldSpawn, displayPath, validator));
            }
        } else if (data.contains(ConfigKeys.Data.SPAWNS_WORLDS)) {
            validator.error(ConfigFile.DATA.path(), ConfigKeys.Data.SPAWNS_WORLDS,
                    ConfigValidationCode.INVALID_TYPE, "world spawns must be a section");
        }

        return new SpawnData(global, worldSpawns);
    }

    private SpawnLocation parseSpawnLocation(ConfigurationSection section, String displayPath,
                                             ConfigValidator validator) {
        SpawnLocation location = new SpawnLocation(
                validator.requiredString(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_WORLD_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_WORLD_LOCAL), EMPTY_STRING_FALLBACK),
                validator.doubleValue(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_X_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_X_LOCAL), 0.0D),
                validator.doubleValue(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_Y_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_Y_LOCAL), 0.0D),
                validator.doubleValue(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_Z_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_Z_LOCAL), 0.0D),
                validator.floatValue(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_YAW_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_YAW_LOCAL), 0.0F),
                validator.floatValue(ConfigFile.DATA.path(), section, ConfigKeys.Data.SPAWN_PITCH_LOCAL,
                        child(displayPath, ConfigKeys.Data.SPAWN_PITCH_LOCAL), 0.0F)
        );
        if (location.pitch() < -90.0F || location.pitch() > 90.0F) {
            validator.error(ConfigFile.DATA.path(), child(displayPath, ConfigKeys.Data.SPAWN_PITCH_LOCAL),
                    ConfigValidationCode.INVALID_VALUE, "pitch must be between -90 and 90");
        }
        return location;
    }

    private ItemDefinition readRequiredItemDefinition(String file, ConfigurationSection parent, String localPath,
                                                      String displayPath, ConfigValidator validator) {
        ConfigurationSection itemSection = parent.getConfigurationSection(localPath);
        if (itemSection == null) {
            validator.error(file, displayPath, ConfigValidationCode.MISSING, "item section is missing");
            return fallbackItem();
        }
        return readItemDefinition(file, itemSection, displayPath, validator);
    }

    private ItemDefinition readItemDefinition(String file, ConfigurationSection itemSection, String displayPath,
                                              ConfigValidator validator) {
        Material material = validator.material(file, itemSection, ConfigKeys.Item.MATERIAL,
                child(displayPath, ConfigKeys.Item.MATERIAL), FALLBACK_ITEM_MATERIAL);
        int amount = optionalInt(file, itemSection, ConfigKeys.Item.AMOUNT,
                child(displayPath, ConfigKeys.Item.AMOUNT), 1, validator);
        validator.range(file, child(displayPath, ConfigKeys.Item.AMOUNT), amount, MIN_ITEM_AMOUNT, MAX_ITEM_AMOUNT);

        String name = validator.optionalString(file, itemSection, ConfigKeys.Item.NAME,
                child(displayPath, ConfigKeys.Item.NAME), "");
        validator.miniMessage(file, child(displayPath, ConfigKeys.Item.NAME), name);

        List<String> lore = optionalStringList(file, itemSection, ConfigKeys.Item.LORE,
                child(displayPath, ConfigKeys.Item.LORE), validator);
        for (int index = 0; index < lore.size(); index++) {
            validator.miniMessage(file, child(displayPath, ConfigKeys.Item.LORE) + "[" + index + "]", lore.get(index));
        }

        Optional<Integer> customModelData = Optional.empty();
        if (itemSection.contains(ConfigKeys.Item.CUSTOM_MODEL_DATA)) {
            int value = optionalInt(file, itemSection, ConfigKeys.Item.CUSTOM_MODEL_DATA,
                    child(displayPath, ConfigKeys.Item.CUSTOM_MODEL_DATA), 0, validator);
            if (value <= 0) {
                validator.error(file, child(displayPath, ConfigKeys.Item.CUSTOM_MODEL_DATA),
                        ConfigValidationCode.INVALID_VALUE, "custom model data must be positive");
            } else {
                customModelData = Optional.of(value);
            }
        }

        boolean glow = optionalBoolean(file, itemSection, ConfigKeys.Item.GLOW,
                child(displayPath, ConfigKeys.Item.GLOW), false, validator);
        List<String> itemFlags = normalizeItemFlags(
                file,
                optionalStringList(file, itemSection, ConfigKeys.Item.ITEM_FLAGS,
                        child(displayPath, ConfigKeys.Item.ITEM_FLAGS), validator),
                child(displayPath, ConfigKeys.Item.ITEM_FLAGS),
                validator
        );

        return new ItemDefinition(material, amount, name, lore, customModelData, glow, itemFlags);
    }

    private List<String> normalizeItemFlags(String file, List<String> configuredFlags, String displayPath,
                                            ConfigValidator validator) {
        if (configuredFlags.isEmpty()) {
            return List.of();
        }

        List<String> normalized = new ArrayList<>();
        for (int index = 0; index < configuredFlags.size(); index++) {
            String rawFlag = configuredFlags.get(index).trim();
            if (rawFlag.isEmpty()) {
                validator.error(file, displayPath + "[" + index + "]",
                        ConfigValidationCode.INVALID_VALUE, "item flag must not be empty");
                continue;
            }

            String normalizedFlag = rawFlag.toUpperCase(Locale.ROOT);
            try {
                ItemFlag.valueOf(normalizedFlag);
                normalized.add(normalizedFlag);
            } catch (IllegalArgumentException exception) {
                validator.error(file, displayPath + "[" + index + "]",
                        ConfigValidationCode.INVALID_VALUE, "unknown item flag: " + rawFlag);
            }
        }
        return normalized;
    }

    private List<Action> readActions(String file, ConfigurationSection section, String localPath,
                                     String displayPath, ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return List.of();
        }
        if (!section.isList(localPath)) {
            validator.error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "actions must be a list");
            return List.of();
        }
        List<?> entries = section.getList(localPath, List.of());
        return actionService.parseActions(file, displayPath, entries, validator);
    }

    private void validateActionReferences(RuntimeConfig runtimeConfig, ConfigValidator validator) {
        validateAllowedActionTypes(ConfigFile.CONFIG.path(), ConfigKeys.Config.JOIN_ACTIONS,
                runtimeConfig.join().actions(), JOIN_ACTION_TYPES, validator);
        validateOpenMenuReferences(ConfigFile.CONFIG.path(), ConfigKeys.Config.JOIN_ACTIONS,
                runtimeConfig.join().actions(), runtimeConfig.menus(), validator);

        for (HotbarItemDefinition item : runtimeConfig.hotbar().items().values()) {
            validateOpenMenuReferences(ConfigFile.ITEMS.path(),
                    child(child(ConfigKeys.Hotbar.ITEMS, item.id()), ConfigKeys.Common.ACTIONS),
                    item.actions(), runtimeConfig.menus(), validator);
        }

        for (MenuDefinition menu : runtimeConfig.menus().menus().values()) {
            for (MenuItemDefinition item : menu.items().values()) {
                validateOpenMenuReferences(menu.fileName(),
                        child(child(ConfigKeys.Common.ITEMS, item.id()), ConfigKeys.Common.ACTIONS),
                        item.actions(), runtimeConfig.menus(), validator);
            }
        }
    }

    private void validateAllowedActionTypes(String file, String path, List<Action> actions, Set<ActionType> allowedTypes,
                                            ConfigValidator validator) {
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            if (!allowedTypes.contains(action.type())) {
                validator.error(file, path + "[" + index + "]." + ConfigKeys.Action.TYPE,
                        ConfigValidationCode.INVALID_VALUE,
                        "action type " + action.type() + " is not allowed here");
            }
        }
    }

    private void validateOpenMenuReferences(String file, String path, List<Action> actions, MenuDiscovery menus,
                                            ConfigValidator validator) {
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            if (action instanceof OpenMenuAction openMenuAction
                    && !menus.menus().containsKey(openMenuAction.menuId())) {
                validator.error(file, path + "[" + index + "]." + ConfigKeys.Action.MENU,
                        ConfigValidationCode.INVALID_VALUE, "unknown menu id: " + openMenuAction.menuId());
            }
        }
    }

    private int optionalInt(String file, ConfigurationSection section, String localPath, String displayPath,
                            int fallback, ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return fallback;
        }
        if (!section.isInt(localPath)) {
            validator.error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected integer");
            return fallback;
        }
        return section.getInt(localPath, fallback);
    }

    private boolean optionalBoolean(String file, ConfigurationSection section, String localPath, String displayPath,
                                    boolean fallback, ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return fallback;
        }
        if (!section.isBoolean(localPath)) {
            validator.error(file, displayPath, ConfigValidationCode.INVALID_TYPE, "expected boolean");
            return fallback;
        }
        return section.getBoolean(localPath, fallback);
    }

    private String optionalNonBlankString(String file, ConfigurationSection section, String localPath,
                                          String displayPath, String fallback, ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return fallback;
        }
        return validator.requiredString(file, section, localPath, displayPath, fallback);
    }

    private <E extends Enum<E>> E optionalEnum(String file, ConfigurationSection section, String localPath,
                                               String displayPath, Class<E> enumClass, E fallback,
                                               ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return fallback;
        }
        return validator.enumValue(file, section, localPath, displayPath, enumClass, fallback);
    }

    private List<String> optionalStringList(String file, ConfigurationSection section, String localPath,
                                            String displayPath, ConfigValidator validator) {
        if (!section.contains(localPath)) {
            return List.of();
        }
        return validator.stringList(file, section, localPath, displayPath);
    }

    private void validateConfigId(String file, String path, String value, ConfigValidator validator) {
        validator.configId(file, path, value);
    }

    private ItemDefinition fallbackItem() {
        return new ItemDefinition(FALLBACK_ITEM_MATERIAL, 1, "", List.of(), Optional.empty(), false, List.of());
    }

    private RuntimeConfig withSpawnData(RuntimeConfig runtimeConfig, SpawnData spawnData) {
        return new RuntimeConfig(
                runtimeConfig.metadata(),
                runtimeConfig.server(),
                runtimeConfig.lobbyDistribution(),
                runtimeConfig.commands(),
                runtimeConfig.debug(),
                runtimeConfig.worlds(),
                runtimeConfig.spawn(),
                runtimeConfig.join(),
                runtimeConfig.proxy(),
                runtimeConfig.serverStatus(),
                runtimeConfig.protection(),
                runtimeConfig.visibility(),
                runtimeConfig.placeholders(),
                runtimeConfig.hotbar(),
                runtimeConfig.menus(),
                runtimeConfig.messages(),
                spawnData
        );
    }

    private String mapString(Map<?, ?> values, String basePath, String key, String fallback,
                             ConfigValidator validator) {
        String path = child(basePath, key);
        if (!values.containsKey(key)) {
            return fallback;
        }
        Object value = values.get(key);
        if (!(value instanceof String text)) {
            validator.error(ConfigFile.CONFIG.path(), path, ConfigValidationCode.INVALID_TYPE, "expected string");
            return fallback;
        }
        return text.trim();
    }

    private boolean mapBoolean(Map<?, ?> values, String basePath, String key, boolean fallback,
                               ConfigValidator validator) {
        String path = child(basePath, key);
        if (!values.containsKey(key)) {
            return fallback;
        }
        Object value = values.get(key);
        if (!(value instanceof Boolean booleanValue)) {
            validator.error(ConfigFile.CONFIG.path(), path, ConfigValidationCode.INVALID_TYPE, "expected boolean");
            return fallback;
        }
        return booleanValue;
    }

    private int mapInt(Map<?, ?> values, String basePath, String key, int fallback, ConfigValidator validator) {
        String path = child(basePath, key);
        if (!values.containsKey(key)) {
            return fallback;
        }
        Object value = values.get(key);
        if (!(value instanceof Number number)) {
            validator.error(ConfigFile.CONFIG.path(), path, ConfigValidationCode.INVALID_TYPE, "expected integer");
            return fallback;
        }
        double raw = number.doubleValue();
        int integer = number.intValue();
        if (!Double.isFinite(raw) || raw != integer) {
            validator.error(ConfigFile.CONFIG.path(), path, ConfigValidationCode.INVALID_TYPE, "expected integer");
            return fallback;
        }
        return integer;
    }

    private void writeSpawnLocation(ConfigurationSection section, SpawnLocation location) {
        section.set(ConfigKeys.Data.SPAWN_WORLD_LOCAL, location.world());
        section.set(ConfigKeys.Data.SPAWN_X_LOCAL, location.x());
        section.set(ConfigKeys.Data.SPAWN_Y_LOCAL, location.y());
        section.set(ConfigKeys.Data.SPAWN_Z_LOCAL, location.z());
        section.set(ConfigKeys.Data.SPAWN_YAW_LOCAL, (double) location.yaw());
        section.set(ConfigKeys.Data.SPAWN_PITCH_LOCAL, (double) location.pitch());
    }

    private String normalizeSpawnKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }

    private String child(String base, String child) {
        return base + "." + child;
    }
}
