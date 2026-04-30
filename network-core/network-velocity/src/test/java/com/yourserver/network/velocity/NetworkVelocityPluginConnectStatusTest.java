package com.yourserver.network.velocity;

import com.velocitypowered.api.proxy.ConnectionRequestBuilder;
import com.yourserver.network.shared.proxy.ProxyConnectStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class NetworkVelocityPluginConnectStatusTest {
    @Test
    void alreadyConnectedMapsToDedicatedStatus() {
        ProxyConnectStatus status = NetworkVelocityPlugin.mapStatus(
                ConnectionRequestBuilder.Status.ALREADY_CONNECTED,
                true
        );

        assertEquals(ProxyConnectStatus.ALREADY_CONNECTED, status);
    }

    @Test
    void successMapsToSuccess() {
        ProxyConnectStatus status = NetworkVelocityPlugin.mapStatus(
                ConnectionRequestBuilder.Status.SUCCESS,
                true
        );

        assertEquals(ProxyConnectStatus.SUCCESS, status);
    }
}
