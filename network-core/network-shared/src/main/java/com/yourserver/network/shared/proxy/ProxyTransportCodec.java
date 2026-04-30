package com.yourserver.network.shared.proxy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ProxyTransportCodec {
    public static final int PROTOCOL_VERSION = 1;

    private ProxyTransportCodec() {
    }

    public static byte[] encodeRequest(ProxyConnectRequest request) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(PROTOCOL_VERSION);
            writeUuid(output, request.requestId());
            writeUuid(output, request.playerId());
            output.writeUTF(request.targetServer());
        }
        return bytes.toByteArray();
    }

    public static ProxyConnectRequest decodeRequest(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            validateProtocolVersion(input.readInt());
            UUID requestId = readUuid(input);
            UUID playerId = readUuid(input);
            String targetServer = input.readUTF();
            return new ProxyConnectRequest(requestId, playerId, targetServer);
        }
    }

    public static byte[] encodeResponse(ProxyConnectResponse response) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(PROTOCOL_VERSION);
            writeUuid(output, response.requestId());
            output.writeUTF(response.status().name());
            output.writeUTF(response.message());
        }
        return bytes.toByteArray();
    }

    public static ProxyConnectResponse decodeResponse(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            validateProtocolVersion(input.readInt());
            UUID requestId = readUuid(input);
            ProxyConnectStatus status = readStatus(input.readUTF());
            String message = input.readUTF();
            return new ProxyConnectResponse(requestId, status, message);
        }
    }

    public static byte[] encodeStatusRequest(ProxyServerStatusRequest request) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(PROTOCOL_VERSION);
            writeUuid(output, request.requestId());
            output.writeInt(request.serverIds().size());
            for (String serverId : request.serverIds()) {
                output.writeUTF(serverId);
            }
        }
        return bytes.toByteArray();
    }

    public static ProxyServerStatusRequest decodeStatusRequest(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            validateProtocolVersion(input.readInt());
            UUID requestId = readUuid(input);
            int count = readStatusEntryCount(input, false);
            List<String> serverIds = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                serverIds.add(input.readUTF());
            }
            try {
                return new ProxyServerStatusRequest(requestId, serverIds);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid proxy status request payload", exception);
            }
        }
    }

    public static byte[] encodeStatusResponse(ProxyServerStatusResponse response) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(PROTOCOL_VERSION);
            writeUuid(output, response.requestId());
            validateStatusEntryCount(response.servers().size());
            output.writeInt(response.servers().size());
            for (ProxyServerStatusEntry entry : response.servers()) {
                output.writeUTF(entry.serverId());
                output.writeUTF(entry.status().name());
                output.writeInt(entry.players());
                output.writeInt(entry.maxPlayers());
                output.writeUTF(entry.message());
            }
        }
        return bytes.toByteArray();
    }

    public static ProxyServerStatusResponse decodeStatusResponse(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            validateProtocolVersion(input.readInt());
            UUID requestId = readUuid(input);
            int count = readStatusEntryCount(input, true);
            List<ProxyServerStatusEntry> servers = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                String serverId = input.readUTF();
                ProxyServerStatus status = readServerStatus(input.readUTF());
                int players = input.readInt();
                int maxPlayers = input.readInt();
                String message = input.readUTF();
                try {
                    servers.add(new ProxyServerStatusEntry(serverId, status, players, maxPlayers, message));
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Invalid proxy status response entry for server: " + serverId, exception);
                }
            }
            return new ProxyServerStatusResponse(requestId, servers);
        }
    }

    private static void writeUuid(DataOutputStream output, UUID uuid) throws IOException {
        output.writeLong(uuid.getMostSignificantBits());
        output.writeLong(uuid.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream input) throws IOException {
        return new UUID(input.readLong(), input.readLong());
    }

    private static void validateProtocolVersion(int version) throws IOException {
        if (version != PROTOCOL_VERSION) {
            throw new IOException("Unsupported proxy transport protocol version: " + version);
        }
    }

    private static void validateStatusEntryCount(int count) throws IOException {
        if (count > ProxyServerStatusRequest.MAX_SERVER_IDS) {
            throw new IOException("Proxy status entry count exceeds limit: " + count);
        }
    }

    private static int readStatusEntryCount(DataInputStream input, boolean allowEmpty) throws IOException {
        int count = input.readInt();
        if (count < 0) {
            throw new IOException("Proxy status entry count cannot be negative: " + count);
        }
        if (!allowEmpty && count == 0) {
            throw new IOException("Proxy status request must contain at least one server id");
        }
        validateStatusEntryCount(count);
        return count;
    }

    private static ProxyConnectStatus readStatus(String rawStatus) throws IOException {
        try {
            return ProxyConnectStatus.valueOf(rawStatus);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Unknown proxy connect status: " + rawStatus, exception);
        }
    }

    private static ProxyServerStatus readServerStatus(String rawStatus) throws IOException {
        try {
            return ProxyServerStatus.valueOf(rawStatus);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Unknown proxy server status: " + rawStatus, exception);
        }
    }
}
