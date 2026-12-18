package ly.libyabot.botlibya;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

/** Runs the Talkinchat bot on a server: java -jar bot-vps.jar bot.properties */
public final class VpsMain {
    private VpsMain() { }

    public static void main(String[] args) throws Exception {
        Path configPath = Paths.get(args.length > 0 ? args[0] : "bot.properties");
        final Properties c = new Properties();
        if (!Files.exists(configPath)) fail("ملف الإعدادات غير موجود: " + configPath.toAbsolutePath());
        try (InputStream in = Files.newInputStream(configPath)) {
            c.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            fail("تعذر قراءة ملف الإعدادات: " + e.getMessage());
        }

        String user = need(c, "username"), pass = need(c, "password"), room = need(c, "room");
        final FilePrefs prefs = new FilePrefs(Paths.get(c.getProperty("state_file", "state.properties").trim()));

        String deviceId = prefs.getString("deviceId", null);
        if (deviceId == null) {
            deviceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            prefs.edit().putString("deviceId", deviceId).apply();
        }

        BotEngine.setWelcomeEnabled(flag(c, "welcome_enabled", false));
        if (!text(c, "welcome_message").isEmpty()) BotEngine.setWelcomeMessage(text(c, "welcome_message"));

        final TalkinClient client = new TalkinClient(user, pass, room, text(c, "room_password"), deviceId,
                prefs, new Context(), new TalkinClient.Listener() {
            @Override public void onStatus(String message, boolean online) {
                log((online ? "[+] " : "[-] ") + message);
                if (message.contains("رفض الخادم الدخول")) {
                    log("تحقق من username وpassword في ملف الإعدادات، ثم شغّل البرنامج من جديد.");
                    System.exit(2);
                }
            }
        });

        BotBrain.Config cfg = new BotBrain.Config();
        cfg.farewell = text(c, "farewell");
        cfg.dmReply = text(c, "dm_reply");
        cfg.badWords = text(c, "bad_words");
        cfg.autoReplies = text(c, "auto_replies");
        cfg.announce = text(c, "announce");
        cfg.special = text(c, "special");
        cfg.specialPhoto = flag(c, "special_photo", true);
        try { cfg.announceMinutes = Integer.parseInt(text(c, "announce_minutes")); }
        catch (NumberFormatException e) { cfg.announceMinutes = 0; }
        client.setBrain(cfg, new BotBrain.Store() {
            @Override public String load() { return prefs.getString("points", ""); }
            @Override public void save(String data) { prefs.edit().putString("points", data).apply(); }
        });
        client.setStatus(text(c, "status"));

        Runtime.getRuntime().addShutdownHook(new Thread() {
            @Override public void run() {
                log("إيقاف البوت...");
                client.stop();
                try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
            }
        });
        log("تشغيل البوت " + user + " في الغرفة " + room);
        client.start();
    }

    private static String text(Properties c, String key) { return c.getProperty(key, "").trim(); }

    private static boolean flag(Properties c, String key, boolean def) {
        String v = text(c, key);
        return v.isEmpty() ? def : v.equalsIgnoreCase("true") || v.equals("1") || v.equals("نعم");
    }

    private static String need(Properties c, String key) {
        String v = text(c, key);
        if (v.isEmpty() || v.startsWith("ضع_")) fail("القيمة المطلوبة ناقصة في ملف الإعدادات: " + key);
        return v;
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(2);
    }

    private static void log(String message) {
        System.out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + " " + message);
    }
}
