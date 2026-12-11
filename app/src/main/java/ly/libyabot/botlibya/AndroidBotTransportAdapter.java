package ly.libyabot.botlibya;

import android.os.Handler;
import android.os.Looper;

import ly.libyabot.botlibya.core.BotTransport;

/**
 * Android adapter that keeps engine callbacks on the Android main thread.
 *
 * The actual network transport is injected. This class intentionally does
 * not guess or implement the Talkinchat wire protocol.
 */
public final class AndroidBotTransportAdapter implements BotTransport {

    private final BotTransport delegate;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Listener listener;

    public AndroidBotTransportAdapter(BotTransport delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate is required");
        }
        this.delegate = delegate;
        this.delegate.setListener(new Listener() {
            @Override
            public void onConnected() {
                postConnected();
            }

            @Override
            public void onMessage(String message) {
                postMessage(message);
            }

            @Override
            public void onDisconnected(String reason) {
                postDisconnected(reason);
            }

            @Override
            public void onError(String message) {
                postError(message);
            }
        });
    }

    @Override
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public void connect(String host, int port) {
        delegate.connect(host, port);
    }

    @Override
    public void send(String message) {
        delegate.send(message);
    }

    @Override
    public void disconnect() {
        delegate.disconnect();
    }

    @Override
    public boolean isConnected() {
        return delegate.isConnected();
    }

    private void postConnected() {
        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null) current.onConnected();
        });
    }

    private void postMessage(String message) {
        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null) current.onMessage(message);
        });
    }

    private void postDisconnected(String reason) {
        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null) current.onDisconnected(reason);
        });
    }

    private void postError(String message) {
        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null) current.onError(message);
        });
    }
}
