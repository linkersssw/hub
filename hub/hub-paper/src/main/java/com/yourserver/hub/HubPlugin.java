package com.yourserver.hub;

import com.yourserver.hub.action.ActionService;
import com.yourserver.hub.command.HubCommandNames;
import com.yourserver.hub.command.HubCoreCommand;
import com.yourserver.hub.command.HubCommand;
import com.yourserver.hub.command.SetHubCommand;
import com.yourserver.hub.config.ConfigReloadResult;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.ConfigValidationError;
import com.yourserver.hub.hotbar.HotbarListener;
import com.yourserver.hub.hotbar.HotbarService;
import com.yourserver.hub.join.JoinListener;
import com.yourserver.hub.join.JoinService;
import com.yourserver.hub.lobby.LobbyDistributionService;
import com.yourserver.hub.lobby.LobbyWorldCandidate;
import com.yourserver.hub.lobby.LobbyWorldRegistry;
import com.yourserver.hub.lobby.LobbyWorldState;
import com.yourserver.hub.menu.MenuListener;
import com.yourserver.hub.menu.MenuRenderer;
import com.yourserver.hub.menu.MenuService;
import com.yourserver.hub.menu.ServerStatusPlaceholderResolver;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.observability.DebugLogger;
import com.yourserver.hub.protection.ProtectionListener;
import com.yourserver.hub.protection.ProtectionService;
import com.yourserver.hub.proxy.BungeeCompatProxyService;
import com.yourserver.hub.proxy.ConfiguredProxyService;
import com.yourserver.hub.proxy.ProxyService;
import com.yourserver.hub.proxy.ServerStatusCache;
import com.yourserver.hub.proxy.ServerStatusAwareProxyService;
import com.yourserver.hub.proxy.ServerStatusFormatter;
import com.yourserver.hub.proxy.ServerStatusService;
import com.yourserver.hub.proxy.VelocityProxyService;
import com.yourserver.hub.reload.ReloadReconciliationService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.spawn.SpawnService;
import com.yourserver.hub.visibility.VisibilityListener;
import com.yourserver.hub.visibility.VisibilityService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.Map;

public final class HubPlugin extends JavaPlugin {
    private ActionService actionService;
    private ConfigService configService;
    private MessageService messageService;
    private WorldScopeService worldScopeService;
    private SpawnService spawnService;
    private VelocityProxyService velocityProxyService;
    private BungeeCompatProxyService bungeeCompatProxyService;
    private ConfiguredProxyService configuredProxyService;
    private ProxyService proxyService;
    private ServerStatusCache serverStatusCache;
    private ServerStatusService serverStatusService;
    private LobbyWorldRegistry lobbyWorldRegistry;
    private LobbyDistributionService lobbyDistributionService;
    private DebugLogger debugLogger;
    private VisibilityService visibilityService;
    private MenuService menuService;
    private HotbarService hotbarService;
    private ProtectionService protectionService;
    private ReloadReconciliationService reloadReconciliationService;
    private JoinService joinService;
    private String registeredOutgoingProxyChannel;
    private String registeredIncomingProxyChannel;
    private String registeredOutgoingStatusChannel;
    private String registeredIncomingStatusChannel;

    @Override
    public void onEnable() {
        this.actionService = new ActionService();
        this.configService = new ConfigService(this, actionService);
        ConfigReloadResult initialLoad = configService.loadInitial();
        if (!initialLoad.success()) {
            getLogger().severe("Hub config failed validation. Plugin will be disabled.");
            for (ConfigValidationError error : initialLoad.errors()) {
                getLogger().severe(error.file() + ":" + error.path() + " - " + error.message());
            }
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.messageService = new MessageService(this, configService);
        this.worldScopeService = new WorldScopeService(configService);
        this.spawnService = new SpawnService(this, configService, worldScopeService);
        this.lobbyWorldRegistry = new LobbyWorldRegistry(this, configService, spawnService);
        this.lobbyWorldRegistry.refresh();
        logLobbyBootstrapSummary();
        this.lobbyDistributionService = new LobbyDistributionService(this, configService, spawnService,
                lobbyWorldRegistry);
        this.velocityProxyService = new VelocityProxyService(this, configService, messageService);
        this.bungeeCompatProxyService = new BungeeCompatProxyService(this, configService, messageService);
        this.configuredProxyService = new ConfiguredProxyService(configService, velocityProxyService,
                bungeeCompatProxyService);
        this.debugLogger = new DebugLogger(this, configService);
        this.serverStatusCache = new ServerStatusCache();
        this.serverStatusService = new ServerStatusService(this, configService, serverStatusCache, debugLogger);
        this.proxyService = new ServerStatusAwareProxyService(configService, messageService, serverStatusCache,
                configuredProxyService);
        ServerStatusPlaceholderResolver serverStatusPlaceholderResolver = new ServerStatusPlaceholderResolver(
                configService,
                serverStatusCache,
                new ServerStatusFormatter(() -> configService.current().messages())
        );
        this.visibilityService = new VisibilityService(this, configService, messageService, worldScopeService);
        this.menuService = new MenuService(this, configService, messageService, actionService, proxyService,
                new MenuRenderer(messageService, serverStatusPlaceholderResolver));
        this.hotbarService = new HotbarService(this, configService, messageService, actionService, proxyService,
                worldScopeService, visibilityService, menuService);
        this.protectionService = new ProtectionService(configService, messageService, worldScopeService, spawnService,
                hotbarService, lobbyWorldRegistry::candidates, getLogger());
        this.protectionService.applyRuntimeWorldProtection();
        this.reloadReconciliationService = new ReloadReconciliationService(this, this::syncRuntimeChannels,
                this::refreshLobbyWorldRegistry, worldScopeService, hotbarService, menuService, protectionService,
                visibilityService, debugLogger);
        this.joinService = new JoinService(this, configService, messageService, actionService, worldScopeService,
                spawnService, proxyService, hotbarService::issue, lobbyDistributionService);
        if (!registerCommands()) {
            return;
        }
        registerListeners();
        reloadReconciliationService.initializeCurrentRuntime();
        getLogger().info("Hub Paper plugin enabled.");
    }

    @Override
    public void onDisable() {
        if (velocityProxyService != null) {
            velocityProxyService.shutdown();
        }
        if (serverStatusService != null) {
            serverStatusService.shutdown();
        }
        unregisterProxyChannel();
        unregisterStatusChannel();
        getLogger().info("Hub Paper plugin disabled.");
    }

    private boolean registerCommands() {
        PluginCommand hubCommand = requireCommand(HubCommandNames.HUB);
        PluginCommand setHubCommand = requireCommand(HubCommandNames.SETHUB);
        PluginCommand hubCoreCommand = requireCommand(HubCommandNames.HUBCORE);
        if (hubCommand == null || setHubCommand == null || hubCoreCommand == null) {
            return false;
        }

        hubCommand.setExecutor(new HubCommand(this, configService, messageService, spawnService,
                configuredProxyService));
        setHubCommand.setExecutor(new SetHubCommand(this, configService, messageService, worldScopeService,
                spawnService));

        HubCoreCommand executor = new HubCoreCommand(this, configService, messageService, configuredProxyService,
                serverStatusService, reloadReconciliationService, lobbyWorldRegistry, spawnService,
                protectionService, lobbyDistributionService);
        hubCoreCommand.setExecutor(executor);
        hubCoreCommand.setTabCompleter(executor);
        return true;
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new JoinListener(joinService), this);
        getServer().getPluginManager().registerEvents(new HotbarListener(hotbarService), this);
        getServer().getPluginManager().registerEvents(new VisibilityListener(visibilityService), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(protectionService), this);
        getServer().getPluginManager().registerEvents(new MenuListener(menuService), this);
        getServer().getPluginManager().registerEvents(velocityProxyService, this);
        getServer().getPluginManager().registerEvents(serverStatusService, this);
    }

    private PluginCommand requireCommand(String commandName) {
        PluginCommand command = getCommand(commandName);
        if (command == null) {
            getLogger().severe("Command is missing from plugin.yml: " + commandName);
            getServer().getPluginManager().disablePlugin(this);
        }
        return command;
    }

    private void syncRuntimeChannels() {
        syncProxyChannel();
        syncStatusChannel();
        if (serverStatusService != null) {
            serverStatusService.handleReload();
        }
    }

    private void refreshLobbyWorldRegistry() {
        if (lobbyWorldRegistry != null) {
            lobbyWorldRegistry.refresh();
            logLobbyBootstrapSummary();
        }
        if (protectionService != null) {
            protectionService.applyRuntimeWorldProtection();
        }
    }

    private void logLobbyBootstrapSummary() {
        var runtimeConfig = configService.current();
        var distribution = runtimeConfig.lobbyDistribution();
        Map<LobbyWorldState, Integer> states = new EnumMap<>(LobbyWorldState.class);
        java.util.List<String> missingWorlds = new java.util.ArrayList<>();
        java.util.List<String> unloadedWorlds = new java.util.ArrayList<>();
        java.util.List<String> failedWorlds = new java.util.ArrayList<>();
        java.util.List<String> invalidSpawnWorlds = new java.util.ArrayList<>();
        java.util.List<String> loadedWorlds = new java.util.ArrayList<>();
        for (LobbyWorldCandidate candidate : lobbyWorldRegistry.candidates()) {
            states.merge(candidate.state(), 1, Integer::sum);
            if (candidate.state() == LobbyWorldState.MISSING || candidate.state() == LobbyWorldState.FOLDER_MISSING) {
                missingWorlds.add(candidate.name());
            } else if (candidate.state() == LobbyWorldState.UNLOADED) {
                unloadedWorlds.add(candidate.name());
            } else if (candidate.state() == LobbyWorldState.FAILED || candidate.state() == LobbyWorldState.LOAD_FAILED) {
                failedWorlds.add(candidate.name());
            } else if (candidate.state() == LobbyWorldState.SPAWN_INVALID) {
                invalidSpawnWorlds.add(candidate.name());
            } else if (candidate.state() == LobbyWorldState.LOADED) {
                loadedWorlds.add(candidate.name());
            }
        }

        getLogger().info("Lobby bootstrap: role=" + runtimeConfig.server().role()
                + ", mode-id=" + runtimeConfig.server().modeId()
                + ", distribution=" + (distribution.enabled() ? "enabled" : "disabled")
                + ", configured-worlds=" + distribution.worlds().size()
                + ", required-worlds=" + requiredWorldNames(distribution)
                + ", loaded-worlds=" + loadedWorlds
                + ", ready=" + lobbyReadiness(runtimeConfig.server().role(), distribution, missingWorlds,
                unloadedWorlds, failedWorlds, invalidSpawnWorlds, loadedWorlds)
                + ", states=" + states
                + ", reason=" + lobbyReadinessReason(runtimeConfig.server().role(), distribution,
                missingWorlds, unloadedWorlds, failedWorlds, invalidSpawnWorlds, loadedWorlds) + ".");
    }

    private java.util.List<String> requiredWorldNames(
            com.yourserver.hub.config.model.LobbyDistributionSettings distribution) {
        return distribution.worlds().stream()
                .filter(com.yourserver.hub.config.model.LobbyWorldSettings::enabled)
                .map(com.yourserver.hub.config.model.LobbyWorldSettings::name)
                .toList();
    }

    private String lobbyReadiness(com.yourserver.hub.config.model.ServerRole role,
                                  com.yourserver.hub.config.model.LobbyDistributionSettings distribution,
                                  java.util.List<String> missingWorlds,
                                  java.util.List<String> unloadedWorlds,
                                  java.util.List<String> failedWorlds,
                                  java.util.List<String> invalidSpawnWorlds,
                                  java.util.List<String> loadedWorlds) {
        if (role != com.yourserver.hub.config.model.ServerRole.MODE_LOBBY) {
            return "not-applicable";
        }
        return distribution.enabled()
                && !requiredWorldNames(distribution).isEmpty()
                && missingWorlds.isEmpty()
                && unloadedWorlds.isEmpty()
                && failedWorlds.isEmpty()
                && invalidSpawnWorlds.isEmpty()
                && !loadedWorlds.isEmpty()
                ? "ready"
                : "not-ready";
    }

    private String lobbyReadinessReason(com.yourserver.hub.config.model.ServerRole role,
                                        com.yourserver.hub.config.model.LobbyDistributionSettings distribution,
                                        java.util.List<String> missingWorlds,
                                        java.util.List<String> unloadedWorlds,
                                        java.util.List<String> failedWorlds,
                                        java.util.List<String> invalidSpawnWorlds,
                                        java.util.List<String> loadedWorlds) {
        if (role != com.yourserver.hub.config.model.ServerRole.MODE_LOBBY) {
            return "server role is not MODE_LOBBY";
        }
        if (!distribution.enabled()) {
            return "lobby distribution disabled";
        }
        if (requiredWorldNames(distribution).isEmpty()) {
            return "no enabled lobby worlds configured";
        }
        if (!missingWorlds.isEmpty()) {
            return "missing lobby world folders: " + missingWorlds;
        }
        if (!unloadedWorlds.isEmpty()) {
            return "lobby world folders exist but worlds are not loaded: " + unloadedWorlds;
        }
        if (!failedWorlds.isEmpty()) {
            return "failed lobby worlds: " + failedWorlds;
        }
        if (!invalidSpawnWorlds.isEmpty()) {
            return "invalid per-world lobby spawns: " + invalidSpawnWorlds;
        }
        if (loadedWorlds.isEmpty()) {
            return "no accepting loaded lobby worlds";
        }
        return "loaded lobby worlds: " + loadedWorlds;
    }

    private void syncProxyChannel() {
        boolean fallbackEnabled = configService.current().proxy().fallback().enabled();
        String outgoingChannel = fallbackEnabled
                ? configService.current().proxy().fallback().channel()
                : configService.current().proxy().channel();
        String incomingChannel = fallbackEnabled ? null : configService.current().proxy().channel();

        if (outgoingChannel.equals(registeredOutgoingProxyChannel)
                && java.util.Objects.equals(incomingChannel, registeredIncomingProxyChannel)) {
            return;
        }
        unregisterProxyChannel();
        getServer().getMessenger().registerOutgoingPluginChannel(this, outgoingChannel);
        registeredOutgoingProxyChannel = outgoingChannel;
        if (incomingChannel != null) {
            getServer().getMessenger().registerIncomingPluginChannel(this, incomingChannel, velocityProxyService);
            registeredIncomingProxyChannel = incomingChannel;
        }
        getLogger().info("Registered Paper proxy plugin channel: " + outgoingChannel);
        if (debugLogger != null) {
            debugLogger.log(() -> {
                if (configuredProxyService == null) {
                    return "Proxy adapter selection updated for channel " + outgoingChannel + ".";
                }
                var status = configuredProxyService.statusSnapshot();
                return "Proxy adapter selection: mode=" + status.configuredMode()
                        + ", adapter=" + status.activeAdapter()
                        + ", channel=" + status.channel()
                        + ", fallback=" + status.fallbackEnabled()
                        + ", transport=" + status.transportState()
                        + ", pending=" + status.pendingRequests() + ".";
            });
        }
    }

    private void syncStatusChannel() {
        if (serverStatusService == null) {
            return;
        }
        if (!configService.current().serverStatus().enabled()) {
            unregisterStatusChannel();
            return;
        }

        String channel = configService.current().serverStatus().channel();
        if (channel.equals(registeredOutgoingStatusChannel) && channel.equals(registeredIncomingStatusChannel)) {
            return;
        }

        unregisterStatusChannel();
        getServer().getMessenger().registerOutgoingPluginChannel(this, channel);
        getServer().getMessenger().registerIncomingPluginChannel(this, channel, serverStatusService);
        registeredOutgoingStatusChannel = channel;
        registeredIncomingStatusChannel = channel;
        getLogger().info("Registered Paper server status plugin channel: " + channel);
        if (debugLogger != null) {
            debugLogger.log(() -> "Server status polling channel=" + channel
                    + ", interval=" + configService.current().serverStatus().updateIntervalSeconds()
                    + "s, timeout=" + configService.current().serverStatus().requestTimeoutMs()
                    + "ms.");
        }
    }

    private void unregisterProxyChannel() {
        if (registeredOutgoingProxyChannel != null) {
            getServer().getMessenger().unregisterOutgoingPluginChannel(this, registeredOutgoingProxyChannel);
            registeredOutgoingProxyChannel = null;
        }
        if (registeredIncomingProxyChannel != null) {
            getServer().getMessenger().unregisterIncomingPluginChannel(this, registeredIncomingProxyChannel,
                    velocityProxyService);
            registeredIncomingProxyChannel = null;
        }
    }

    private void unregisterStatusChannel() {
        if (registeredOutgoingStatusChannel != null) {
            getServer().getMessenger().unregisterOutgoingPluginChannel(this, registeredOutgoingStatusChannel);
            registeredOutgoingStatusChannel = null;
        }
        if (registeredIncomingStatusChannel != null && serverStatusService != null) {
            getServer().getMessenger().unregisterIncomingPluginChannel(this, registeredIncomingStatusChannel,
                    serverStatusService);
            registeredIncomingStatusChannel = null;
        }
    }
}
