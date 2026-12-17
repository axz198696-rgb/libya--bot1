package ly.libyabot.botlibya;

import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import okio.ByteString;

/** Safe first-stage room-entry probe: joins named rooms on one authenticated socket. */
final class MultiRoomProbe {
    interface Listener { void onLog(String text, boolean online); }

    private static final String AUTH_URL = "https://chatp.net/api?auth_new";
    private static final String VERSION = "519";
    private static final String SDK = String.valueOf(android.os.Build.VERSION.SDK_INT);
    private static String clean(String v) { return v == null ? "null" : v.replace("@", "_"); }

    private final OkHttpClient http = new OkHttpClient.Builder().pingInterval(0, TimeUnit.SECONDS).build();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final String user, pass, deviceId, model;
    private final List<String> rooms;
    private final Listener listener;
    private final java.util.Set<String> joined = new java.util.LinkedHashSet<>();
    private final java.util.Set<String> failed = new java.util.LinkedHashSet<>();
    private WebSocket socket;
    private volatile boolean stopped;
    private int nextRoom;
    private String pendingRoom;
    private boolean loginReady;
    private boolean joinWaiting;

    MultiRoomProbe(String user, String pass, String deviceId, List<String> rooms, Listener listener) {
        this.user = user;
        this.pass = pass == null ? "" : pass.trim();
        this.deviceId = deviceId == null ? "unknown-android-id" : deviceId;
        this.model = VERSION + "$" + clean(android.os.Build.MANUFACTURER) + "-"
                + clean(android.os.Build.MODEL) + "$" + SDK;
        this.rooms = new ArrayList<>(rooms);
        this.listener = listener;
    }

    void start() { worker.execute(this::authenticate); }

    private void authenticate() {
        if (stopped) return;
        log("اختبار الغرف: تسجيل الدخول إلى الحساب...", false);
        byte[] body = new Proto().put(1, "login").put(2, user).put(3, pass).put(4, "").put(5, "")
                .put(6, UUID.randomUUID().toString()).put(7, SDK).put(8, "android-test")
                .put(9, VERSION).put(10, "2").put(11, deviceId).put(12, model)
                .put(13, java.util.Locale.getDefault().getLanguage()).put(14, "1").bytes();
        Request request = new Request.Builder().url(AUTH_URL)
                .post(RequestBody.create(MediaType.get("application/octet-stream"), body)).build();
        try (Response response = http.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            Proto auth = Proto.parse(response.body().bytes());
            if (!"ok".equals(auth.text(1))) {
                log("رفض الخادم تسجيل الدخول: " + auth.text(1) + " " + auth.text(6), false);
                stop();
                return;
            }
            if (!auth.text(7).matches("\\d{1,5}")) throw new IOException("منفذ غير صالح");
            open(auth);
        } catch (Exception e) {
            log("فشل اختبار الغرف: " + e.getMessage(), false);
            stop();
        }
    }

    private void open(Proto auth) {
        String port = "n".equals(auth.text(8)) ? auth.text(7) : "5333";
        String token = (auth.text(5).isEmpty() ? "0" : auth.text(5)) + "@" + deviceId + "@" + model
                + "@android@" + java.util.Locale.getDefault().getLanguage() + "@"
                + (auth.text(4).isEmpty() ? "0" : auth.text(4)) + "@0@0";
        String header = Base64.encodeToString(token.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        Request request = new Request.Builder().url("https://chatp.net:" + port + "/server")
                .header("b", header).build();
        socket = http.newWebSocket(request, new WebSocketListener() {
            @Override public void onOpen(WebSocket ws, Response response) {
                runOnWorker(() -> {
                    log("اتصال WebSocket ناجح؛ انتظار تأكيد تسجيل الدخول...", true);
                    worker.schedule(() -> {
                        if (!stopped && !loginReady) {
                            loginReady = true;
                            log("لم يصل إطار تأكيد الدخول؛ نجرب متابعة المصادقة الاحتياطية.", false);
                            scheduleNextJoin();
                        }
                    }, 3, TimeUnit.SECONDS);
                });
            }
            @Override public void onMessage(WebSocket ws, ByteString frame) {
                runOnWorker(() -> handle(frame.toByteArray()));
            }
            @Override public void onClosing(WebSocket ws, int code, String reason) {
                ws.close(1000, null);
                runOnWorker(() -> { log("أغلق الخادم الاتصال: " + code + " " + reason, false); finish(); });
            }
            @Override public void onFailure(WebSocket ws, Throwable t, Response response) {
                runOnWorker(() -> { log("فشل WebSocket: " + t.getMessage(), false); finish(); });
            }
        });
    }

    private void scheduleNextJoin() {
        if (stopped || socket == null || !loginReady || joinWaiting) return;
        if (nextRoom >= rooms.size()) {
            log("انتهى فحص الغرف. دخول مؤكد: " + joined.size() + "، رفض/غير مؤكد: "
                    + failed.size() + " من أصل " + rooms.size(), true);
            return;
        }
        String name = rooms.get(nextRoom++);
        pendingRoom = name;
        joinWaiting = true;
        boolean queued = socket.send(ByteString.of(new Proto().put(1, "room_join").put(6, name)
                .put(9, "").put(13, 0L).bytes()));
        if (!queued) {
            failed.add(name);
            log("تعذر إرسال طلب دخول: " + name, false);
            pendingRoom = null;
            joinWaiting = false;
            worker.schedule(this::scheduleNextJoin, 1200, TimeUnit.MILLISECONDS);
            return;
        }
        log("أُرسل طلب دخول، ننتظر رد الخادم: " + name, true);
        worker.schedule(() -> {
            if (!stopped && joinWaiting && name.equals(pendingRoom)) {
                failed.add(name);
                pendingRoom = null;
                joinWaiting = false;
                log("لم يصل رد دخول مؤكد خلال المهلة: " + name, false);
                scheduleNextJoin();
            }
        }, 10, TimeUnit.SECONDS);
    }

    private void handle(byte[] bytes) {
        try {
            Proto frame = Proto.parse(bytes);
            if (frame.number(1) == 99) {
                if (socket != null) socket.send(ByteString.of(new Proto().put(1, "ok").bytes()));
                return;
            }
            // Match the production client handshake: wait for the server login-ready frame.
            if (frame.number(1) == 16) {
                if (!loginReady) {
                    loginReady = true;
                    log("أكد الخادم تسجيل الدخول؛ بدء دخول الغرف بالتتابع.", true);
                    scheduleNextJoin();
                }
                return;
            }
            if (frame.number(1) == 6 && frame.has(10)) {
                Proto event = Proto.parse(frame.raw(10));
                String type = event.text(1);
                String eventRoom = event.text(13);
                String target = eventRoom.isEmpty() ? pendingRoom : eventRoom;
                if (type.equals("you_joined") || type.equals("you_rejoined")) {
                    if (target != null && !target.isEmpty()) {
                        joined.add(target);
                        log("أكد الخادم دخول الغرفة: " + target, true);
                    } else {
                        log("وصل تأكيد دخول غرفة لكن اسمها غير موجود في الحدث.", false);
                    }
                    if (pendingRoom != null && (eventRoom.isEmpty() || pendingRoom.equals(eventRoom))) {
                        pendingRoom = null;
                        joinWaiting = false;
                        worker.schedule(this::scheduleNextJoin, 1200, TimeUnit.MILLISECONDS);
                    }
                } else if (type.startsWith("room_") && !type.equals("room_message")) {
                    String reason = type;
                    if (target == null) target = "(اسم غير محدد)";
                    failed.add(target);
                    log("رفض/تعذر دخول " + target + ": " + reason, false);
                    if (pendingRoom != null && (eventRoom.isEmpty() || pendingRoom.equals(eventRoom))) {
                        pendingRoom = null;
                        joinWaiting = false;
                        worker.schedule(this::scheduleNextJoin, 1200, TimeUnit.MILLISECONDS);
                    }
                }
            }
        } catch (RuntimeException e) {
            log("وصل إطار غير معروف أثناء اختبار الغرف.", false);
        }
    }

    private void runOnWorker(Runnable task) {
        if (stopped || worker.isShutdown()) return;
        worker.execute(() -> { if (!stopped) task.run(); });
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        if (socket != null) {
            for (String name : joined) {
                socket.send(ByteString.of(new Proto().put(1, "room_leave").put(6, name).bytes()));
            }
            socket.close(1000, "room probe stopped");
        }
        log("تم إيقاف اختبار الغرف. دخل بنجاح: " + joined.size() + "، تعذر/لم يتأكد: " + failed.size(), false);
        worker.shutdown();
    }

    private void finish() {
        if (stopped) return;
        stopped = true;
        log("انتهى الاختبار. دخل بنجاح: " + joined.size() + "، تعذر/لم يتأكد: " + failed.size(), false);
        worker.shutdown();
    }

    private void log(String text, boolean online) {
        if (listener != null) listener.onLog(text, online);
    }
}