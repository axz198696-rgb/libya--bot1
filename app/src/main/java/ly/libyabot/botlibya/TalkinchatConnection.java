package ly.libyabot.botlibya;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Stage 1 transport for BOT-LIBYA.
 *
 * This class performs only the standard WSS/WebSocket handshake and reports
 * transport events. It does not imitate Talkinchat login, manufacture the
 * private "b" header, or send undocumented application messages.
 */
public final class TalkinchatConnection {

    public interface Listener {
        void onConnecting();
        void onConnected(String message);
        void onTextMessage(String text);
        void onBinaryMessage(byte[] data);
        void onDisconnected(String reason);
        void onError(String message);
    }

    private static final String ENDPOINT =
            "wss://chatp.net:5333/server";

    private final OkHttpClient client;
    private final Listener listener;
    private WebSocket webSocket;
    private boolean connectingOrConnected;

    public TalkinchatConnection(Listener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("Listener is required");
        }
        this.listener = listener;
        this.client = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .pingInterval(60, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build();
    }

    public synchronized void connect() {
        if (connectingOrConnected) {
            return;
        }

        connectingOrConnected = true;
        listener.onConnecting();

        Request request = new Request.Builder()
                .url(ENDPOINT)
                .header("User-Agent", "BOT-LIBYA/1.0")
                .build();

        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket socket, Response response) {
                listener.onConnected(
                        "WebSocket handshake accepted: HTTP "
                                + response.code()
                );
            }

            @Override
            public void onMessage(WebSocket socket, String text) {
                listener.onTextMessage(text);
            }

            @Override
            public void onMessage(WebSocket socket, ByteString bytes) {
                listener.onBinaryMessage(bytes.toByteArray());
            }

            @Override
            public void onClosing(WebSocket socket, int code, String reason) {
                socket.close(code, reason);
            }

            @Override
            public void onClosed(WebSocket socket, int code, String reason) {
                synchronized (TalkinchatConnection.this) {
                    connectingOrConnected = false;
                    webSocket = null;
                }
                listener.onDisconnected(
                        "WebSocket closed (" + code + "): " + reason
                );
            }

            @Override
            public void onFailure(WebSocket socket, Throwable error,
                                  Response response) {
                synchronized (TalkinchatConnection.this) {
                    connectingOrConnected = false;
                    webSocket = null;
                }
                String detail = error == null
                        ? "Unknown WebSocket error"
                        : error.getClass().getSimpleName()
                                + ": " + error.getMessage();
                if (response != null) {
                    detail += " (HTTP " + response.code() + ")";
                }
                listener.onError(detail);
            }
        });
    }

    /**
     * Sends only bytes supplied by the caller. The Talkinchat Protobuf
     * envelope must be implemented and verified separately before use.
     */
    public synchronized boolean sendBinary(byte[] data) {
        if (webSocket == null || data == null) {
            return false;
        }
        return webSocket.send(ByteString.of(data));
    }

    public synchronized boolean sendText(String text) {
        if (webSocket == null || text == null) {
            return false;
        }
        return webSocket.send(text);
    }

    public synchronized void disconnect() {
        connectingOrConnected = false;
        if (webSocket != null) {
            webSocket.close(1000, "BOT-LIBYA disconnect");
            webSocket = null;
        }
    }

    public synchronized boolean isConnectingOrConnected() {
        return connectingOrConnected;
    }

    public void shutdown() {
        disconnect();
        client.dispatcher().executorService().shutdown();
        client.connectionPool().evictAll();
    }
}
