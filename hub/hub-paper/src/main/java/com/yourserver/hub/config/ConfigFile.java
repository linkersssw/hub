package com.yourserver.hub.config;

public enum ConfigFile {
    CONFIG("config.yml"),
    MESSAGES("messages.yml"),
    ITEMS("items.yml"),
    DATA("data.yml"),
    MENUS_DIRECTORY("menus"),
    DEFAULT_MENU("menus/server_selector.yml");

    private final String path;

    ConfigFile(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }
}
