package com.yourserver.hub.proxy;

import com.yourserver.hub.message.MessageKey;
import com.yourserver.network.shared.proxy.ProxyConnectStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class VelocityProxyServiceTest {
    @Test
    void alreadyConnectedUsesDedicatedMessage() {
        assertEquals(MessageKey.PROXY_ALREADY_CONNECTED,
                VelocityProxyService.failureMessageKey(ProxyConnectStatus.ALREADY_CONNECTED));
    }

    @Test
    void successHasNoFailureMessage() {
        assertNull(VelocityProxyService.failureMessageKey(ProxyConnectStatus.SUCCESS));
    }
}
