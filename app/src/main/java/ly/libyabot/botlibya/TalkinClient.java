package ly.libyabot.botlibya;

import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import okhttp3.*;
import okio.ByteString;

/** Unofficial Talkinchat client. All state lives on one worker thread. */
final class TalkinClient {
    interface Listener { void onStatus(String text, boolean online); }

    private static final String AUTH_URL = "https://chatp.net/api?auth_new";
    private static final String MODEL = "444$BOT-LIBYA$34";

    private final OkHttpClient http = new OkHttpClient.Builder()
            .pingInterval(30, TimeUnit.SECONDS).build();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final String user, pass, room, deviceId;
    private final Listener listener;
    private WebSocket socket;
    private boolean stopped;
    private int delay = 2;
    private long lastSend;

    TalkinClient(String user, String pass, String room, String deviceId, Listener listener) {
        this.user = user;
        this.pass = pass;
        this.room = room;
        this.deviceId = deviceId;
        this.listener = listener;
    }

    private final Runnable connectTask = new Runnable() {
        @Override public void run() { connect(); }
    };

    void start() { worker.execute(connectTask); }

    void stop() {
        worker.execute(new Runnable() { @Override public void run() {
            stopped = true;
            if (socket != null) {
                socket.send(ByteString.of(new Proto().put(1, "room_leave").put(6, room).bytes()));
                socket.close(1000, "stop");
            }
            worker.shutdown();
        }});
    }

    private void connect() {
        if (stopped) return;
        listener.onStatus("جاري تسجيل الدخول...", false);
        byte[] body = new Proto().put(1, "login").put(2, user).put(3, pass).put(4, "").put(5, "")
                .put(6, UUID.randomUUID().toString()).put(7, "34").put(8, "android@")
                .put(9, "444").put(10, "2").put(11, deviceId).put(12, MODEL)
                .put(13, "en").put(14, "1").bytes();
        Request auth = new Request.Builder().url(AUTH_URL)
                .post(RequestBody.create(MediaType.get("application/octet-stream"), body)).build();
        try (Response response = http.newCall(auth).execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            Proto r = Proto.parse(response.body().bytes());
            if (!"ok".equals(r.text(1))) {
                // Wrong credentials or captcha: do not retry.
                stopped = true;
                listener.onStatus("رفض الخادم الدخول: " + r.text(1) + " " + r.text(6), false);
                worker.shutdown();
                return;
            }
            if (!r.text(7).matches("\\d{1,5}")) throw new IOException("منفذ غير صالح");
            open(r);
        } catch (IOException | IllegalArgumentException e) {
            retry(e.getMessage());
        }
    }

    private static String b64(String s) {
        return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private void open(Proto auth) {
        Request.Builder request = new Request.Builder()
                .url("https://chatp.net:" + auth.text(7) + "/server");
        if ("n".equals(auth.text(8))) {
            request.header("b", b64(auth.text(5) + "@" + deviceId + "@" + MODEL
                    + "@android@en@" + auth.text(4) + "@"));
        } else {
            request.header("action", "login").header("os", "android")
                    .header("api_ver", "2").header("client_ver", "1")
                    .header("username", b64(user)).header("password", b64(pass))
                    .header("captcha_text", "").header("captcha_id", b64(auth.text(5)))
                    .header("captcha_url", "").header("m", b64(MODEL))
                    .header("i", b64(deviceId)).header("ver", b64("444")).header("sdk", b64("34"));
        }
        socket = http.newWebSocket(request.build(), new WebSocketListener() {
            @Override public void onOpen(final WebSocket ws, Response response) {
                run(ws, new Runnable() { @Override public void run() {
                    listener.onStatus("متصل، جاري دخول الغرفة...", true); join(); } });
            }
            @Override public void onMessage(WebSocket ws, final ByteString frame) {
                run(ws, new Runnable() { @Override public void run() { handle(frame.toByteArray()); } });
            }
            @Override public void onClosing(WebSocket ws, final int code, String reason) {
                ws.close(1000, null);
                run(ws, new Runnable() { @Override public void run() { retry("أغلق الخادم الاتصال " + code); } });
            }
            @Override public void onFailure(WebSocket ws, final Throwable t, Response response) {
                run(ws, new Runnable() { @Override public void run() { retry(t.getMessage()); } });
            }
        });
    }

    /** Runs on the worker, ignoring callbacks from stopped or replaced sockets. */
    private void run(final WebSocket ws, final Runnable task) {
        if (worker.isShutdown()) return;
        worker.execute(new Runnable() { @Override public void run() {
            if (!stopped && ws == socket) task.run(); } });
    }

    private void retry(String why) {
        if (stopped) return;
        socket = null;
        listener.onStatus("انقطع: " + why + " — إعادة المحاولة بعد " + delay + " ث", false);
        worker.schedule(connectTask, delay, TimeUnit.SECONDS);
        delay = Math.min(delay * 2, 60);
    }

    private void join() {
        socket.send(ByteString.of(new Proto().put(1, "room_join").put(6, room)
                .put(9, "").put(13, 0L).bytes()));
    }

    private void say(String text) {
        long now = System.currentTimeMillis();
        if (text == null || text.isEmpty() || now - lastSend < 1500) return; // anti-flood
        lastSend = now;
        socket.send(ByteString.of(new Proto().put(1, "room_message").put(2, "text")
                .put(6, room).put(5, text).bytes()));
    }

    private void handle(byte[] frame) {
        try {
            Proto f = Proto.parse(frame);
            if (f.number(1) == 16) {
                join();
            } else if (f.number(1) == 6 && f.has(10)) {
                Proto e = Proto.parse(f.raw(10));
                String type = e.text(1);
                String from = e.text(2).isEmpty() ? e.text(22) : e.text(2);
                if (type.equals("you_joined") || type.equals("you_rejoined")) {
                    delay = 2;
                    listener.onStatus("البوت داخل الغرفة: " + room, true);
                } else if (!from.equalsIgnoreCase(user) && room.equalsIgnoreCase(e.text(13))) {
                    if (type.equals("user_joined") || type.equals("joined")) {
                        say(BotEngine.getWelcomeMessage(from));
                    } else if (type.equals("text")) {
                        say(BotEngine.processCommand(e.text(6)));
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Frame format we do not understand.
        }
    }
}
