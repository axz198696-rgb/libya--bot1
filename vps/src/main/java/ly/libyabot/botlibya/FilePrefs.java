package ly.libyabot.botlibya;

import android.content.SharedPreferences;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** SharedPreferences stored in a properties file (points, posts, VIP lists...). */
final class FilePrefs implements SharedPreferences {
    private final Path file;
    private final Properties data = new Properties();

    FilePrefs(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                data.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            } catch (IOException e) {
                System.err.println("تعذر قراءة ملف الحالة: " + e.getMessage());
            }
        }
    }

    @Override public synchronized String getString(String key, String def) {
        return data.getProperty(key, def);
    }

    @Override public synchronized boolean getBoolean(String key, boolean def) {
        String v = data.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    @Override public synchronized Set<String> getStringSet(String key, Set<String> def) {
        String v = data.getProperty(key);
        if (v == null) return def;
        Set<String> out = new HashSet<>();
        for (String s : v.split("\n")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    @Override public Editor edit() { return new Ed(); }

    private synchronized boolean write(Map<String, String> puts, Set<String> removes) {
        for (Map.Entry<String, String> e : puts.entrySet()) data.setProperty(e.getKey(), e.getValue());
        for (String k : removes) data.remove(k);
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                data.store(new java.io.OutputStreamWriter(out, java.nio.charset.StandardCharsets.UTF_8), "libya bot state");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            System.err.println("تعذر حفظ ملف الحالة: " + e.getMessage());
            return false;
        }
    }

    private final class Ed implements Editor {
        private final Map<String, String> puts = new HashMap<>();
        private final Set<String> removes = new HashSet<>();

        @Override public Editor putString(String k, String v) { removes.remove(k); puts.put(k, v == null ? "" : v); return this; }
        @Override public Editor putBoolean(String k, boolean v) { return putString(k, String.valueOf(v)); }
        @Override public Editor putStringSet(String k, Set<String> v) {
            StringBuilder sb = new StringBuilder();
            if (v != null) for (String s : v) sb.append(s).append('\n');
            return putString(k, sb.toString());
        }
        @Override public Editor remove(String k) { puts.remove(k); removes.add(k); return this; }
        @Override public void apply() { write(puts, removes); }
        @Override public boolean commit() { return write(puts, removes); }
    }
}
