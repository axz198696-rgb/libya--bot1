package ly.libyabot.botlibya.core;

/**
 * Small platform-independent engine shell.
 *
 * It deliberately does not implement Talkinchat authentication or wire
 * messages until the required protocol serializers and server responses
 * have been verified.
 */
public final class BotEngineCore implements BotTransport.Listener {

    public interface EngineListener {
        void onStatus(String status);
        void onIncomingMessage(String message);
    }

    private final BotTransport transport;
    private EngineListener listener;

    public BotEngineCore(BotTransport transport) {
        if (transport == null) {
            throw new IllegalArgumentException("transport is required");
        }
        this.transport = transport;
        this.transport.setListener(this);
    }

    public void setListener(EngineListener listener) {
        this.listener = listener;
    }

    public void connect(String host, int port) {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) {
            notifyStatus("بيانات الخادم غير صحيحة");
            return;
        }
        notifyStatus("جارٍ الاتصال بالخادم...");
        transport.connect(host.trim(), port);
    }

    public void send(String message) {
        if (message == null || message.trim().isEmpty()) {
            notifyStatus("لا توجد رسالة لإرسالها");
            return;
        }
        if (!transport.isConnected()) {
            notifyStatus("لا يوجد اتصال نشط");
            return;
        }
        transport.send(message);
    }

    public void disconnect() {
        transport.disconnect();
    }

    public boolean isConnected() {
        return transport.isConnected();
    }

    @Override
    public void onConnected() {
        notifyStatus("تم الاتصال بالنقل؛ تسجيل الدخول لم يُنفذ");
    }

    @Override
    public void onMessage(String message) {
        if (listener != null) {
            listener.onIncomingMessage(message);
        }
    }

    @Override
    public void onDisconnected(String reason) {
        notifyStatus("انقطع الاتصال: " + safe(reason));
    }

    @Override
    public void onError(String message) {
        notifyStatus("خطأ اتصال: " + safe(message));
    }

    private void notifyStatus(String status) {
        if (listener != null) {
            listener.onStatus(status);
        }
    }

    private String safe(String value) {
        return value == null || value.trim().isEmpty() ? "غير محدد" : value;
    }
}
