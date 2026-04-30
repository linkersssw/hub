package com.yourserver.hub.config;

public final class ConfigKeys {
    public static final String SCHEMA_VERSION = "schema-version";

    private ConfigKeys() {
    }

    public static final class Common {
        public static final String ID = "id";
        public static final String ENABLED = "enabled";
        public static final String PERMISSION = "permission";
        public static final String ITEM = "item";
        public static final String ITEMS = "items";
        public static final String ACTIONS = "actions";
        public static final String SLOT = "slot";
        public static final String TITLE = "title";
        public static final String SIZE = "size";

        private Common() {
        }
    }

    public static final class Action {
        public static final String TYPE = "type";
        public static final String MESSAGE = "message";
        public static final String TITLE = "title";
        public static final String SUBTITLE = "subtitle";
        public static final String FADE_IN = "fade-in";
        public static final String STAY = "stay";
        public static final String FADE_OUT = "fade-out";
        public static final String SOUND = "sound";
        public static final String VOLUME = "volume";
        public static final String PITCH = "pitch";
        public static final String COMMAND = "command";
        public static final String MENU = "menu";
        public static final String SERVER = "server";
        public static final String EFFECT = "effect";
        public static final String DURATION = "duration";
        public static final String AMPLIFIER = "amplifier";
        public static final String AMBIENT = "ambient";
        public static final String PARTICLES = "particles";
        public static final String ICON = "icon";

        private Action() {
        }
    }

    public static final class Item {
        public static final String MATERIAL = "material";
        public static final String AMOUNT = "amount";
        public static final String NAME = "name";
        public static final String LORE = "lore";
        public static final String CUSTOM_MODEL_DATA = "custom-model-data";
        public static final String GLOW = "glow";
        public static final String ITEM_FLAGS = "item-flags";

        private Item() {
        }
    }

    public static final class Config {
        public static final String SERVER_ID = "server.id";
        public static final String SERVER_ROLE = "server.role";
        public static final String SERVER_MODE_ID = "server.mode-id";
        public static final String LOBBY_DISTRIBUTION_ENABLED = "lobby-distribution.enabled";
        public static final String LOBBY_DISTRIBUTION_MODE_ID = "lobby-distribution.mode-id";
        public static final String LOBBY_DISTRIBUTION_STRATEGY = "lobby-distribution.strategy";
        public static final String LOBBY_DISTRIBUTION_AUTO_LOAD_WORLDS_ON_START =
                "lobby-distribution.auto-load-worlds-on-start";
        public static final String LOBBY_DISTRIBUTION_PRELOAD_SPAWN_CHUNKS_ON_START =
                "lobby-distribution.preload-spawn-chunks-on-start";
        public static final String LOBBY_DISTRIBUTION_PRELOAD_RADIUS_CHUNKS =
                "lobby-distribution.preload-radius-chunks";
        public static final String LOBBY_DISTRIBUTION_DEFAULT_WORLD = "lobby-distribution.default-world";
        public static final String LOBBY_DISTRIBUTION_WORLDS = "lobby-distribution.worlds";
        public static final String HUBCORE_PERMISSION = "commands.hubcore.permission";
        public static final String HUB_PERMISSION = "commands.hub.permission";
        public static final String HUB_MODE_LOBBY_TARGET_SERVER = "commands.hub.mode-lobby-target-server";
        public static final String SETHUB_PERMISSION = "commands.sethub.permission";
        public static final String DEBUG_ENABLED = "debug.enabled";
        public static final String WORLDS_MODE = "worlds.mode";
        public static final String WORLDS_NAMES = "worlds.names";
        public static final String SPAWN_TELEPORT_ON_JOIN = "spawn.teleport-on-join";
        public static final String SPAWN_TELEPORT_ON_RESPAWN = "spawn.teleport-on-respawn";
        public static final String SPAWN_VOID_RESCUE = "spawn.void-rescue";
        public static final String JOIN_HEAL = "join.heal";
        public static final String JOIN_FEED = "join.feed";
        public static final String JOIN_EXTINGUISH = "join.extinguish";
        public static final String JOIN_CLEAR_INVENTORY = "join.clear-inventory";
        public static final String JOIN_CLEANUP_CLEAR_CURSOR = "join.cleanup.clear-cursor";
        public static final String JOIN_CLEANUP_RESET_EXP = "join.cleanup.reset-exp";
        public static final String JOIN_CLEANUP_CLEAR_POTION_EFFECTS = "join.cleanup.clear-potion-effects";
        public static final String JOIN_GAMEMODE = "join.gamemode";
        public static final String JOIN_ACTIONS = "join.actions";
        public static final String PROXY_MODE = "proxy.mode";
        public static final String PROXY_CHANNEL = "proxy.channel";
        public static final String PROXY_REQUEST_TIMEOUT_MS = "proxy.request-timeout-ms";
        public static final String PROXY_CONNECT_COOLDOWN_MS = "proxy.connect-cooldown-ms";
        public static final String PROXY_FALLBACK_ENABLED = "proxy.fallback.enabled";
        public static final String PROXY_FALLBACK_MODE = "proxy.fallback.mode";
        public static final String PROXY_FALLBACK_CHANNEL = "proxy.fallback.channel";
        public static final String SERVER_STATUS_ENABLED = "server-status.enabled";
        public static final String SERVER_STATUS_CHANNEL = "server-status.channel";
        public static final String SERVER_STATUS_UPDATE_INTERVAL_SECONDS = "server-status.update-interval-seconds";
        public static final String SERVER_STATUS_REQUEST_TIMEOUT_MS = "server-status.request-timeout-ms";
        public static final String SERVER_STATUS_STALE_AFTER_SECONDS = "server-status.stale-after-seconds";
        public static final String SERVER_STATUS_MAX_SERVERS_PER_REQUEST = "server-status.max-servers-per-request";
        public static final String SERVER_STATUS_SHOW_IN_MENU = "server-status.show-in-menu";
        public static final String SERVER_STATUS_CLICK_BLOCK_OFFLINE = "server-status.click.block-offline";
        public static final String SERVER_STATUS_CLICK_BLOCK_NOT_REGISTERED =
                "server-status.click.block-not-registered";
        public static final String SERVER_STATUS_CLICK_UNKNOWN_POLICY = "server-status.click.unknown-policy";
        public static final String PROTECTION_BLOCK_BREAK = "protection.block-break";
        public static final String PROTECTION_BLOCK_PLACE = "protection.block-place";
        public static final String PROTECTION_BLOCK_INTERACT = "protection.block-interact";
        public static final String PROTECTION_ITEM_DROP = "protection.item-drop";
        public static final String PROTECTION_ITEM_PICKUP = "protection.item-pickup";
        public static final String PROTECTION_PVP = "protection.pvp";
        public static final String PROTECTION_HUNGER = "protection.hunger";
        public static final String PROTECTION_WEATHER = "protection.weather";
        public static final String PROTECTION_DAMAGE = "protection.damage";
        public static final String PROTECTION_MOB_SPAWN = "protection.mob-spawn";
        public static final String PROTECTION_DEATH_MESSAGE = "protection.death-message";
        public static final String PROTECTION_OFFHAND_SWAP = "protection.offhand-swap";
        public static final String PROTECTION_MESSAGE_COOLDOWN_MS = "protection.message-cooldown-ms";
        public static final String VISIBILITY_ENABLED = "visibility.enabled";
        public static final String VISIBILITY_DEFAULT_MODE = "visibility.default-mode";
        public static final String VISIBILITY_TOGGLE_COOLDOWN_MS = "visibility.toggle-cooldown-ms";
        public static final String PLACEHOLDERS_PLACEHOLDERAPI = "placeholders.placeholderapi";

        private Config() {
        }
    }

    public static final class Hotbar {
        public static final String ROOT = "hotbar";
        public static final String LOCK_MANAGED_ITEMS = "hotbar.lock-managed-items";
        public static final String ITEMS = "hotbar.items";
        public static final String BEHAVIOR = "behavior";
        public static final String STATES = "states";
        public static final String STATE_SHOWN = "shown";
        public static final String STATE_HIDDEN = "hidden";

        private Hotbar() {
        }
    }

    public static final class Menu {
        public static final String FILLER = "filler";
        public static final String FILLER_ENABLED = "filler.enabled";
        public static final String FILLER_ITEM = "filler.item";

        private Menu() {
        }
    }

    public static final class Data {
        public static final String SPAWNS = "spawns";
        public static final String SPAWNS_GLOBAL = "spawns.global";
        public static final String SPAWNS_WORLDS = "spawns.worlds";
        public static final String SPAWN_WORLD_LOCAL = "world";
        public static final String SPAWN_X_LOCAL = "x";
        public static final String SPAWN_Y_LOCAL = "y";
        public static final String SPAWN_Z_LOCAL = "z";
        public static final String SPAWN_YAW_LOCAL = "yaw";
        public static final String SPAWN_PITCH_LOCAL = "pitch";
        public static final String SPAWN = "spawn";
        public static final String SPAWN_WORLD = "spawn.world";
        public static final String SPAWN_X = "spawn.x";
        public static final String SPAWN_Y = "spawn.y";
        public static final String SPAWN_Z = "spawn.z";
        public static final String SPAWN_YAW = "spawn.yaw";
        public static final String SPAWN_PITCH = "spawn.pitch";

        private Data() {
        }
    }

    public static final class Messages {
        public static final String PREFIX = "prefix";

        private Messages() {
        }
    }
}
