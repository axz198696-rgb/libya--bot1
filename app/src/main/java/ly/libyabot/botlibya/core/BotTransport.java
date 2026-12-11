package ly.libyabot.botlibya.core;

/**
 * Transport boundary for the bot engine.
 *
 * Implementations may use Android networking today or a server-side
 * networking adapter later. This interface contains no Android APIs.
 */
public interface BotTransport {

    interface Listener {
        void onConnected();
        void onMessage(String message);
        void onDisconnected(String reason);
        void onError(String message);
    }

    void setListener(Listener listener);

    void connect(String host, int port);

    void send(String message);

    void disconnect();

    boolean isConnected();
}
