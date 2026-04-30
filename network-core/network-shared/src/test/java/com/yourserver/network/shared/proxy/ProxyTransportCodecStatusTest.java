package com.yourserver.network.shared.proxy;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ProxyTransportCodecStatusTest {
    @Test
    void connectResponseRoundTripKeepsAlreadyConnectedStatus() throws IOException {
        UUID requestId = UUID.randomUUID();
        ProxyConnectResponse response = new ProxyConnectResponse(
                requestId,
                ProxyConnectStatus.ALREADY_CONNECTED,
                "ALREADY_CONNECTED"
        );

        ProxyConnectResponse decoded = ProxyTransportCodec.decodeResponse(
                ProxyTransportCodec.encodeResponse(response)
        );

        assertEquals(requestId, decoded.requestId());
        assertEquals(ProxyConnectStatus.ALREADY_CONNECTED, decoded.status());
        assertEquals("ALREADY_CONNECTED", decoded.message());
    }

    @Test
    void statusRequestRoundTripNormalizesServerIds() throws IOException {
        UUID requestId = UUID.randomUUID();
        ProxyServerStatusRequest request = new ProxyServerStatusRequest(
                requestId,
                List.of(" lobby-tntrun ", "bedwars", "lobby-tntrun")
        );

        ProxyServerStatusRequest decoded = ProxyTransportCodec.decodeStatusRequest(
                ProxyTransportCodec.encodeStatusRequest(request)
        );

        assertEquals(requestId, decoded.requestId());
        assertEquals(List.of("lobby-tntrun", "bedwars"), decoded.serverIds());
    }

    @Test
    void statusResponseRoundTripKeepsEntriesAndDerivedFlags() throws IOException {
        UUID requestId = UUID.randomUUID();
        ProxyServerStatusResponse response = new ProxyServerStatusResponse(
                requestId,
                List.of(
                        new ProxyServerStatusEntry("lobby-tntrun", ProxyServerStatus.ONLINE, 7, 80, ""),
                        new ProxyServerStatusEntry("missing", ProxyServerStatus.NOT_REGISTERED, 0, 0,
                                "Server not registered in Velocity")
                )
        );

        ProxyServerStatusResponse decoded = ProxyTransportCodec.decodeStatusResponse(
                ProxyTransportCodec.encodeStatusResponse(response)
        );

        assertEquals(requestId, decoded.requestId());
        assertEquals(2, decoded.servers().size());
        assertEquals(ProxyServerStatus.ONLINE, decoded.servers().get(0).status());
        assertTrue(decoded.servers().get(0).registered());
        assertTrue(decoded.servers().get(0).online());
        assertEquals(7, decoded.servers().get(0).players());
        assertEquals(80, decoded.servers().get(0).maxPlayers());
        assertEquals(ProxyServerStatus.NOT_REGISTERED, decoded.servers().get(1).status());
        assertFalse(decoded.servers().get(1).registered());
        assertFalse(decoded.servers().get(1).online());
    }

    @Test
    void emptyServerIdIsInvalid() {
        assertThrows(IllegalArgumentException.class, () ->
                new ProxyServerStatusRequest(UUID.randomUUID(), List.of("lobby-tntrun", " "))
        );
    }

    @Test
    void negativeStatusRequestCountIsInvalid() throws IOException {
        byte[] payload = statusRequestPayload(UUID.randomUUID(), -1, List.of());

        assertThrows(IOException.class, () -> ProxyTransportCodec.decodeStatusRequest(payload));
    }

    @Test
    void tooManyServerIdsAreInvalid() {
        List<String> serverIds = new ArrayList<>();
        for (int index = 0; index <= ProxyServerStatusRequest.MAX_SERVER_IDS; index++) {
            serverIds.add("server-" + index);
        }

        assertThrows(IllegalArgumentException.class, () ->
                new ProxyServerStatusRequest(UUID.randomUUID(), serverIds)
        );
    }

    @Test
    void unknownStatusIsInvalid() throws IOException {
        UUID requestId = UUID.randomUUID();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(ProxyTransportCodec.PROTOCOL_VERSION);
            writeUuid(output, requestId);
            output.writeInt(1);
            output.writeUTF("lobby-tntrun");
            output.writeUTF("BROKEN");
            output.writeInt(0);
            output.writeInt(0);
            output.writeUTF("");
        }

        assertThrows(IOException.class, () -> ProxyTransportCodec.decodeStatusResponse(bytes.toByteArray()));
    }

    @Test
    void invalidProtocolVersionIsInvalid() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(ProxyTransportCodec.PROTOCOL_VERSION + 1);
            writeUuid(output, UUID.randomUUID());
            output.writeInt(1);
            output.writeUTF("lobby-tntrun");
        }

        assertThrows(IOException.class, () -> ProxyTransportCodec.decodeStatusRequest(bytes.toByteArray()));
    }

    @Test
    void nonOnlineStatusesMustNotCarryPlayerCounts() {
        assertThrows(IllegalArgumentException.class, () ->
                new ProxyServerStatusEntry("offline", ProxyServerStatus.OFFLINE, 1, 80, "")
        );
        assertThrows(IllegalArgumentException.class, () ->
                new ProxyServerStatusEntry("unknown", ProxyServerStatus.UNKNOWN, 0, 80, "")
        );
        assertThrows(IllegalArgumentException.class, () ->
                new ProxyServerStatusEntry("missing", ProxyServerStatus.NOT_REGISTERED, 1, 80, "")
        );
    }

    private byte[] statusRequestPayload(UUID requestId, int count, List<String> serverIds) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(ProxyTransportCodec.PROTOCOL_VERSION);
            writeUuid(output, requestId);
            output.writeInt(count);
            for (String serverId : serverIds) {
                output.writeUTF(serverId);
            }
        }
        return bytes.toByteArray();
    }

    private static void writeUuid(DataOutputStream output, UUID uuid) throws IOException {
        output.writeLong(uuid.getMostSignificantBits());
        output.writeLong(uuid.getLeastSignificantBits());
    }
}
