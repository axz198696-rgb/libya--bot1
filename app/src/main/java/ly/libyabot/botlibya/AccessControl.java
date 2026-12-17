package ly.libyabot.botlibya;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Local, persistent authorization lists for the Talkinchat bot on this device. */
final class AccessControl {
    static final String OWNER = "abdo";
    private static final String VIP_KEY = "talkinchat_vip_members";
    private static final String CONTROLLER_KEY = "talkinchat_controllers";
    private final SharedPreferences prefs;

    AccessControl(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    boolean isOwner(String sender) {
        return OWNER.equals(normalize(sender));
    }

    boolean isVip(String sender) {
        return isOwner(sender) || members(VIP_KEY).contains(normalize(sender));
    }

    boolean isController(String sender) {
        return members(CONTROLLER_KEY).contains(normalize(sender));
    }

    boolean canManageRoom(String sender) {
        return isOwner(sender) || isController(sender);
    }

    boolean grantVip(String name) { return add(VIP_KEY, name); }
    boolean revokeVip(String name) { return remove(VIP_KEY, name); }
    boolean grantController(String name) { return add(CONTROLLER_KEY, name); }
    boolean revokeController(String name) { return remove(CONTROLLER_KEY, name); }

    String vipList() {
        ArrayList<String> names = new ArrayList<>(members(VIP_KEY));
        Collections.sort(names);
        return names.isEmpty() ? "قائمة VIP فارغة حالياً." : "أعضاء VIP:\n" + join(names);
    }

    private String join(ArrayList<String> names) {
        StringBuilder out = new StringBuilder();
        for (String name : names) {
            if (out.length() > 0) out.append("، ");
            out.append(name);
        }
        return out.toString();
    }

    private boolean add(String key, String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty() || OWNER.equals(normalized)) return false;
        Set<String> values = new HashSet<>(members(key));
        boolean changed = values.add(normalized);
        if (changed) prefs.edit().putStringSet(key, values).apply();
        return changed;
    }

    private boolean remove(String key, String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty() || OWNER.equals(normalized)) return false;
        Set<String> values = new HashSet<>(members(key));
        boolean changed = values.remove(normalized);
        if (changed) prefs.edit().putStringSet(key, values).apply();
        return changed;
    }

    private Set<String> members(String key) {
        Set<String> stored = prefs.getStringSet(key, Collections.<String>emptySet());
        return stored == null ? Collections.<String>emptySet() : new HashSet<>(stored);
    }
}
