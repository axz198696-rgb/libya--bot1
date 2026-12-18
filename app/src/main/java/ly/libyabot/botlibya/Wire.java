package ly.libyabot.botlibya;

import com.neovisionaries.ws.client.WebSocket;

/** Thin wrapper over nv-websocket-client, the same library the official app uses. */
final class Wire {
    private final WebSocket ws;

    Wire(WebSocket ws) { this.ws = ws; }

    void connect() { ws.connectAsynchronously(); }

    boolean send(byte[] data) {
        try { ws.sendBinary(data); return true; } catch (RuntimeException e) { return false; }
    }

    /** WebSocket ping; the official app sends an increasing counter as payload every 60 s. */
    void ping(String payload) {
        try { ws.sendPing(payload); } catch (RuntimeException ignored) { }
    }

    void close(int code, String reason) {
        try { ws.disconnect(code, reason); } catch (RuntimeException ignored) { }
    }
}
