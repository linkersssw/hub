package com.yourserver.hub.message;

import com.yourserver.hub.config.ConfigKeys;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.RuntimeConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class MessageService {
    private static final String PLACEHOLDER_API_PLUGIN_NAME = "PlaceholderAPI";

    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MiniMessage miniMessage;
    private final Optional<Method> placeholderApiMethod;

    public MessageService(JavaPlugin plugin, ConfigService configService) {
        this.plugin = plugin;
        this.configService = configService;
        this.miniMessage = MiniMessage.miniMessage();
        this.placeholderApiMethod = findPlaceholderApiMethod();
    }

    public void send(CommandSender target, MessageKey key) {
        send(target, key, Map.of());
    }

    public void send(CommandSender target, MessageKey key, Map<String, String> placeholders) {
        target.sendMessage(render(target, key, placeholders));
    }

    public Component render(CommandSender target, MessageKey key, Map<String, String> placeholders) {
        String rendered = renderRaw(target, key, placeholders);
        return miniMessage.deserialize(rendered);
    }

    public void sendConfigured(CommandSender target, String message) {
        sendConfigured(target, message, Map.of());
    }

    public void sendConfigured(CommandSender target, String message, Map<String, String> placeholders) {
        target.sendMessage(renderConfigured(target, message, placeholders));
    }

    public Component renderConfigured(CommandSender target, String message) {
        return renderConfigured(target, message, Map.of());
    }

    public Component renderConfigured(CommandSender target, String message, Map<String, String> placeholders) {
        return miniMessage.deserialize(resolveText(target, message, placeholders));
    }

    public String resolveText(CommandSender target, String text) {
        return resolveText(target, text, Map.of());
    }

    public String resolveText(CommandSender target, String text, Map<String, String> placeholders) {
        RuntimeConfig runtimeConfig = configService.current();
        Map<String, String> resolved = basePlaceholders(target, runtimeConfig);
        resolved.putAll(placeholders);
        return applyPlaceholderApi(target, replaceAnglePlaceholders(text, resolved), runtimeConfig);
    }

    public String renderRaw(CommandSender target, MessageKey key, Map<String, String> placeholders) {
        RuntimeConfig runtimeConfig = configService.current();
        String raw = runtimeConfig.messages().required(key.path());

        Map<String, String> resolved = basePlaceholders(target, runtimeConfig);
        resolved.putAll(placeholders);
        String rendered = replaceAnglePlaceholders(raw, resolved);
        return applyPlaceholderApi(target, rendered, runtimeConfig);
    }

    private Map<String, String> basePlaceholders(CommandSender target, RuntimeConfig runtimeConfig) {
        Map<String, String> resolved = new LinkedHashMap<>();
        resolved.put(MessagePlaceholders.PREFIX, runtimeConfig.messages().required(ConfigKeys.Messages.PREFIX));
        resolved.put(MessagePlaceholders.ONLINE, Integer.toString(Bukkit.getOnlinePlayers().size()));
        resolved.put(MessagePlaceholders.MAX_ONLINE, Integer.toString(Bukkit.getMaxPlayers()));
        resolved.put(MessagePlaceholders.SERVER, runtimeConfig.server().id());

        if (target instanceof Player player) {
            resolved.put(MessagePlaceholders.PLAYER, player.getName());
            resolved.put(MessagePlaceholders.WORLD, player.getWorld().getName());
        }
        return resolved;
    }

    public String raw(MessageKey key) {
        return configService.current().messages().required(key.path());
    }

    private String replaceAnglePlaceholders(String input, Map<String, String> placeholders) {
        String output = input;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            output = output.replace("<" + entry.getKey() + ">", entry.getValue());
        }
        return output;
    }

    private String applyPlaceholderApi(CommandSender target, String input, RuntimeConfig runtimeConfig) {
        if (!runtimeConfig.placeholders().placeholderApi() || placeholderApiMethod.isEmpty()
                || !(target instanceof Player player)) {
            return input;
        }
        try {
            Object value = placeholderApiMethod.get().invoke(null, player, input);
            return value instanceof String rendered ? rendered : input;
        } catch (IllegalAccessException | InvocationTargetException exception) {
            plugin.getLogger().warning("PlaceholderAPI expansion failed: " + exception.getMessage());
            return input;
        }
    }

    private Optional<Method> findPlaceholderApiMethod() {
        if (Bukkit.getPluginManager().getPlugin(PLACEHOLDER_API_PLUGIN_NAME) == null) {
            return Optional.empty();
        }
        try {
            Class<?> placeholderApi = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            return Optional.of(placeholderApi.getMethod("setPlaceholders", OfflinePlayer.class, String.class));
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            plugin.getLogger().warning("PlaceholderAPI is present but its hook could not be initialized.");
            return Optional.empty();
        }
    }
}
