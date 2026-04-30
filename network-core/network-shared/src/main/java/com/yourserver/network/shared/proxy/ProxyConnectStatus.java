package com.yourserver.network.shared.proxy;

public enum ProxyConnectStatus {
    SUCCESS,
    ALREADY_CONNECTED,
    UNKNOWN_SERVER,
    SERVER_OFFLINE,
    PLAYER_NOT_FOUND,
    PROXY_UNAVAILABLE,
    TIMEOUT,
    GENERIC_ERROR
}
