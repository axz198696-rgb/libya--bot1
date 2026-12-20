package ly.libyabot.botlibya;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Broadcasts one member-submitted text post to every active room connection. */
final class RoomBroadcastHub {
    private static final Set<TalkinClient> CLIENTS = new LinkedHashSet<>();

    private RoomBroadcastHub() { }

    static synchronized void register(TalkinClient client) {
        if (client != null) CLIENTS.add(client);
    }

    static synchronized void unregister(TalkinClient client) {
        CLIENTS.remove(client);
    }

    static synchronized void clear() {
        CLIENTS.clear();
    }

    static void broadcastText(String text) {
        if (text == null || text.trim().isEmpty()) return;
        List<TalkinClient> snapshot;
        synchronized (RoomBroadcastHub.class) {
            snapshot = new ArrayList<>(CLIENTS);
        }
        for (TalkinClient client : snapshot) {
            client.publishText(text);
        }
    }
}
