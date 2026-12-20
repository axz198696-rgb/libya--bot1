package ly.libyabot.botlibya;

import android.util.Base64;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.*;
import okhttp3.*;
import okio.ByteString;

/** Unofficial Talkinchat client. All state lives on one worker thread. */
final class TalkinClient {
    interface Listener { void onStatus(String text, boolean online); }

    private static final String AUTH_URL = "https://chatp.net/api?auth_new";
    static final String VERSION = "519";
    static final String SDK = String.valueOf(android.os.Build.VERSION.SDK_INT);
    static final String MODEL = VERSION + "$" + clean(android.os.Build.MANUFACTURER)
            + "-" + clean(android.os.Build.MODEL) + "$" + SDK;

    private static String clean(String v) { return v == null ? "null" : v.replace("@", "_"); }
    private static String orZero(String v) { return v.isEmpty() ? "0" : v; }

    private final OkHttpClient http = new OkHttpClient.Builder()
            .pingInterval(0, TimeUnit.SECONDS) // pings made the server drop the connection
            .build();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final String user, pass, roomPassword, deviceId;
    /** The room being handled right now; replies, games and posts go to it. The first room by default. */
    private String room;
    private final java.util.List<String> roomNames = new java.util.ArrayList<>();
    private final java.util.Map<String, String> roomPasswords = new java.util.HashMap<>();
    private final java.util.Set<String> joinedRooms = new java.util.HashSet<>();
    private final java.util.Set<String> failedRooms = new java.util.HashSet<>();
    /** Key of the configured room being handled (stable even if the server spells the name differently). */
    private String roomId = "";
    /** The server's spelling of a room -> the room as typed in the settings. */
    private final java.util.Map<String, String> roomAliases = new java.util.HashMap<>();
    /** Configured room key -> the name exactly as the server writes it (used when sending). */
    private final java.util.Map<String, String> serverNames = new java.util.HashMap<>();
    private final java.util.Set<String> unknownSeen = new java.util.HashSet<>();
    private final java.util.Map<String, BotBrain> brains = new java.util.HashMap<>();
    private final Context appContext;
    private final ExecutorService welcomeExecutor = Executors.newSingleThreadExecutor();
    // AI network work is isolated from the Talkinchat worker/heartbeat thread.
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private final OkHttpClient aiHttp = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build();
    private final Map<String, Long> aiLastRequest = new HashMap<>();
    // Short in-memory room context; bounded and cleared when the app process restarts.
    private final java.util.ArrayDeque<String> aiRoomHistory = new java.util.ArrayDeque<>();
    private long aiLastAutoRequest;
    private static final String AI_ENDPOINT = "https://bot-libya-ai.axz-1986-96.workers.dev";
    private final Listener listener;
    private Wire socket;
    private boolean stopped;
    private boolean joinSent;
    private boolean loggedIn;
    private String status = "";
    private BotBrain brain;
    private final java.util.Set<Long> seen = new java.util.HashSet<>();
    private final java.util.LinkedHashMap<String, Long> recentWelcomes = new java.util.LinkedHashMap<>();
    // Member-specific, one-minute window for the two-message publish command.
    private final java.util.Map<String, Long> pendingPostRequests = new java.util.HashMap<>();
    private final java.util.Map<String, PendingAdminAction> pendingAdminActions = new java.util.HashMap<>();
    private final AccessControl access;
    private final PostBoard board;
    private boolean roomJoined;
    private int delay = 2;
    private long lastSend;
    // Connection diagnostics: timestamps are updated only on the worker thread.
    private long socketOpenedAt;
    private long lastFrameAt;
    private long lastHeartbeatAt;
    private long heartbeatCount;
    private long lastHeartbeatReplyAt;
    private long lastFrameNumber = -1L;
    private int closingCode = -1;
    private String closingReason = "";
    private long lastOutboundAt;
    private String lastOutboundType = "لا يوجد";
    private boolean lastOutboundAccepted;

    TalkinClient(String user, String pass, String room, String roomPassword,
                 String deviceId, SharedPreferences preferences, Context context, Listener listener) {
        this.roomPassword = roomPassword == null ? "" : roomPassword;
        this.appContext = context.getApplicationContext();
        this.access = new AccessControl(preferences);
        final SharedPreferences prefs = preferences;
        this.board = new PostBoard(new BotBrain.Store() {
            @Override public String load() { return prefs.getString("posts", ""); }
            @Override public void save(String data) { prefs.edit().putString("posts", data).apply(); }
        });
        this.user = user;
        this.pass = pass.trim();
        // Several rooms: "name1, name2=password, name3". The first one is the primary room.
        for (String raw : String.valueOf(room).split("[,،\n]")) {
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            int eq = entry.indexOf('=');
            String name = (eq < 0 ? entry : entry.substring(0, eq)).trim();
            if (name.isEmpty() || roomPasswords.containsKey(roomKey(name))) continue;
            roomNames.add(name);
            roomPasswords.put(roomKey(name), eq < 0 ? this.roomPassword : entry.substring(eq + 1).trim());
        }
        if (roomNames.isEmpty()) roomNames.add(room == null ? "" : room.trim());
        this.room = roomNames.get(0);
        this.deviceId = deviceId;
        this.listener = listener;
    }

    private static String roomKey(String name) { return BotBrain.norm(name == null ? "" : name); }

    /** Makes the named room the current one. Returns false for a room this bot was not asked to join. */
    private boolean enterRoom(String name) {
        String key = roomKey(name);
        if (key.isEmpty() && roomNames.size() == 1) key = roomKey(roomNames.get(0));
        String alias = roomAliases.get(key);
        if (alias != null) key = roomKey(alias);
        for (String n : roomNames) {
            if (roomKey(n).equals(key)) {
                String canonical = serverNames.get(key);
                room = canonical != null ? canonical : n;
                roomId = key;
                brain = brains.get(key);
                return true;
            }
        }
        return false;
    }

    /** The first configured room the server has not confirmed yet, in the order the joins were sent. */
    private String firstPendingRoom() {
        for (String n : roomNames) {
            String key = roomKey(n);
            if (!joinedRooms.contains(key) && !failedRooms.contains(key)) return n;
        }
        return null;
    }

    private void stopAllAnnounce() {
        for (BotBrain b : brains.values()) b.stopAnnounce();
    }

    private final Runnable connectTask = new Runnable() {
        @Override public void run() { connect(); }
    };

    /** Sets the profile status text of the bot account (applied now if logged in, else on login). */
    void setStatus(final String text) {
        if (worker.isShutdown()) return;
        worker.execute(new Runnable() { @Override public void run() {
            status = text == null ? "" : text.trim();
            if (loggedIn && socket != null) sendStatus();
        } });
    }

    private void sendStatus() {
        if (status.isEmpty()) return;
        sendTracked(socket, new Proto().put(1, "profile_update").put(2, "status")
                .put(11, status).bytes());
        listener.onStatus("تم إرسال طلب تحديث حالة الحساب (بانتظار تأكيد الخادم)", true);
    }

    void start() { worker.execute(connectTask); }

    void stop() {
        if (worker.isShutdown()) return; // already ended, e.g. login rejected
        worker.execute(new Runnable() { @Override public void run() {
            stopped = true;
            welcomeExecutor.shutdownNow();
            aiExecutor.shutdownNow();
            if (pingTask != null) pingTask.cancel(false);
            if (keepTask != null) keepTask.cancel(false);
            stopAllAnnounce();
            if (socket != null) {
                for (String n : roomNames) sendTracked(socket, new Proto().put(1, "room_leave").put(6, n).bytes());
                socket.close(1000, "stop");
            }
            worker.shutdown();
        }});
    }

    private void connect() {
        if (stopped) return;
        listener.onStatus("جاري تسجيل الدخول...", false);
        byte[] body = new Proto().put(1, "login").put(2, user).put(3, pass).put(4, "").put(5, "")
                .put(6, UUID.randomUUID().toString()).put(7, SDK).put(8, "android-test")
                .put(9, VERSION).put(10, "2").put(11, deviceId).put(12, MODEL)
                .put(13, java.util.Locale.getDefault().getLanguage()).put(14, "1").bytes();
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

    private void open(Proto auth) throws IOException {
        // Same rule as the official app: the server port counts only when method is exactly "n".
        String port = "n".equals(auth.text(8)) ? auth.text(7) : "5333";
        listener.onStatus("تم قبول المصادقة؛ جاري فتح اتصال الغرفة", false);
        String token = orZero(auth.text(5)) + "@" + deviceId + "@" + MODEL + "@android@"
                + java.util.Locale.getDefault().getLanguage() + "@" + orZero(auth.text(4)) + "@0@0";
        final com.neovisionaries.ws.client.WebSocket nv = new com.neovisionaries.ws.client.WebSocketFactory()
                .setConnectionTimeout(10000).createSocket("wss://chatp.net:" + port + "/server");
        nv.addHeader("b", b64(token));
        // Like the official app: ping every 60 s with an increasing counter, when the server asks for it.
        final boolean pings = auth.number(9) != 0;
        final Wire wire = new Wire(nv);
        socket = wire;
        nv.addListener(new com.neovisionaries.ws.client.WebSocketAdapter() {
            @Override public void onConnected(com.neovisionaries.ws.client.WebSocket w,
                                              java.util.Map<String, java.util.List<String>> headers) {
                run(wire, new Runnable() { @Override public void run() {
                    socketOpenedAt = System.currentTimeMillis();
                    lastOutboundAt = 0L;
                    lastOutboundType = "لا يوجد";
                    lastOutboundAccepted = false;
                    lastFrameAt = 0L;
                    lastHeartbeatAt = 0L;
                    lastHeartbeatReplyAt = 0L;
                    heartbeatCount = 0L;
                    lastFrameNumber = -1L;
                    closingCode = -1;
                    closingReason = "";
                    listener.onStatus("اتصال الخادم قائم، جاري دخول الغرفة...", false);
                    roomJoined = false;
                    joinSent = false;
                    loggedIn = false;
                    seen.clear();
                    // Fallback if no login-success frame arrives.
                    worker.schedule(new Runnable() { @Override public void run() {
                        if (!stopped && wire == socket) join(); } }, 3, TimeUnit.SECONDS);
                    if (pings) startPings(wire);
                    startKeepAlive(wire);
                } });
            }
            @Override public void onBinaryMessage(com.neovisionaries.ws.client.WebSocket w, final byte[] data) {
                run(wire, new Runnable() { @Override public void run() { handle(data); } });
            }
            @Override public void onDisconnected(com.neovisionaries.ws.client.WebSocket w,
                                                 com.neovisionaries.ws.client.WebSocketFrame serverFrame,
                                                 com.neovisionaries.ws.client.WebSocketFrame clientFrame,
                                                 final boolean closedByServer) {
                closingCode = serverFrame == null ? -1 : serverFrame.getCloseCode();
                closingReason = serverFrame == null || serverFrame.getCloseReason() == null
                        ? "" : serverFrame.getCloseReason();
                run(wire, new Runnable() { @Override public void run() {
                    retry("اكتمل إغلاق WebSocket | أغلقه الخادم=" + closedByServer);
                } });
            }
            @Override public void onConnectError(com.neovisionaries.ws.client.WebSocket w,
                                                 final com.neovisionaries.ws.client.WebSocketException e) {
                run(wire, new Runnable() { @Override public void run() {
                    retry("فشل فتح الاتصال: " + e.getMessage()); } });
            }
            @Override public void onError(com.neovisionaries.ws.client.WebSocket w,
                                          final com.neovisionaries.ws.client.WebSocketException e) {
                run(wire, new Runnable() { @Override public void run() {
                    listener.onStatus("خطأ في الاتصال: " + e.getMessage(), false); } });
            }
        });
        wire.connect();
    }

    private ScheduledFuture<?> keepTask;

    /**
     * The server closes connections after ~150 s without an application frame from the client
     * (WebSocket pings do not count), so send the same "ok" frame the official app uses.
     */
    private void startKeepAlive(final Wire w) {
        if (keepTask != null) keepTask.cancel(false);
        keepTask = worker.scheduleWithFixedDelay(new Runnable() { @Override public void run() {
            if (!stopped && w == socket) send(new Proto().put(1, "ok").bytes());
        } }, 45, 60, TimeUnit.SECONDS);
    }

    private ScheduledFuture<?> pingTask;
    private long pingCounter;

    private void startPings(final Wire w) {
        if (pingTask != null) pingTask.cancel(false);
        pingCounter = 0;
        pingTask = worker.scheduleWithFixedDelay(new Runnable() { @Override public void run() {
            if (!stopped && w == socket) w.ping(String.valueOf(++pingCounter));
        } }, 60, 60, TimeUnit.SECONDS);
    }

    private static long ageSeconds(long timestamp) {
        return timestamp > 0L ? Math.max(0L, (System.currentTimeMillis() - timestamp) / 1000L) : -1L;
    }

    /** Records whether OkHttp accepted an outgoing frame for queuing; this is not server delivery. */
    private void sendTracked(Wire ws, byte[] frame) {
        if (ws == null || frame == null) return;
        String type = "إطار غير معروف";
        try {
            Proto parsed = Proto.parse(frame);
            if (!parsed.text(1).isEmpty()) type = parsed.text(1);
            else if (parsed.number(1) >= 0) type = "رقم " + parsed.number(1);
        } catch (IllegalArgumentException ignored) { }
        boolean accepted = ws.send(frame);
        lastOutboundAt = System.currentTimeMillis();
        lastOutboundType = type;
        lastOutboundAccepted = accepted;
    }

    /** Runs on the worker, ignoring callbacks from stopped or replaced sockets. */
    private void run(final Wire ws, final Runnable task) {
        if (worker.isShutdown()) return;
        worker.execute(new Runnable() { @Override public void run() {
            if (!stopped && ws == socket) task.run(); } });
    }

    private void retry(String why) {
        if (stopped) return;
        long now = System.currentTimeMillis();
        long connectionSeconds = socketOpenedAt > 0L ? (now - socketOpenedAt) / 1000L : -1L;
        long frameAgeSeconds = lastFrameAt > 0L ? (now - lastFrameAt) / 1000L : -1L;
        long heartbeatAgeSeconds = lastHeartbeatAt > 0L ? (now - lastHeartbeatAt) / 1000L : -1L;
        String diagnostic = why + " | مدة الاتصال=" + connectionSeconds + "ث"
                + " | آخر إرسال=" + lastOutboundType
                + " | عمر آخر إرسال=" + ageSeconds(lastOutboundAt) + "ث"
                + " | قُبل بالطابور=" + lastOutboundAccepted
                + " | آخر إطار=" + lastFrameNumber
                + " | عمر آخر إطار=" + frameAgeSeconds + "ث"
                + " | نبضات 99=" + heartbeatCount
                + " | عمر آخر نبضة=" + heartbeatAgeSeconds + "ث"
                + " | رد آخر نبضة 99=" + (lastHeartbeatReplyAt > 0L ? "قُبل في طابور الإرسال" : "لا يوجد")
                + " | onClosing=" + closingCode + ":" + closingReason;
        socket = null;
        roomJoined = false;
        if (pingTask != null) pingTask.cancel(false);
        if (keepTask != null) keepTask.cancel(false);
        stopAllAnnounce();
        joinedRooms.clear();
        failedRooms.clear();
        listener.onStatus("انقطع: " + diagnostic + " — إعادة المحاولة بعد " + delay + " ث", false);
        worker.schedule(connectTask, delay, TimeUnit.SECONDS);
        delay = Math.min(delay * 2, 60);
    }

    private void join() {
        if (joinSent) return;
        joinSent = true;
        failedRooms.clear();
        for (int i = 0; i < roomNames.size(); i++) scheduleJoin(roomNames.get(i), i * 1500L);
        scheduleJoinCheck(1);
    }

    /** Asks to join one room, spaced out so the server never sees a burst of joins. */
    private void scheduleJoin(final String name, long delayMs) {
        final Wire w = socket;
        worker.schedule(new Runnable() { @Override public void run() {
            String key = roomKey(name);
            if (stopped || w != socket || joinedRooms.contains(key) || failedRooms.contains(key)) return;
            String password = roomPasswords.get(key);
            sendTracked(w, new Proto().put(1, "room_join").put(6, name)
                    .put(9, password == null ? roomPassword : password).put(13, 0L).bytes());
        } }, delayMs, TimeUnit.MILLISECONDS);
    }

    /** After a while, joins again any room the server did not confirm (up to three times). */
    private void scheduleJoinCheck(final int attempt) {
        final Wire w = socket;
        worker.schedule(new Runnable() { @Override public void run() {
            if (stopped || w != socket) return;
            int delayStep = 0;
            boolean missing = false;
            for (String n : roomNames) {
                String key = roomKey(n);
                if (joinedRooms.contains(key) || failedRooms.contains(key)) continue;
                missing = true;
                if (attempt <= 3) {
                    listener.onStatus("لم يؤكد الخادم دخول الغرفة «" + n + "»؛ إعادة المحاولة " + attempt, false);
                    scheduleJoin(n, delayStep++ * 1500L);
                } else {
                    listener.onStatus("تعذر دخول الغرفة «" + n + "»؛ تحقق من الاسم أو كلمة المرور أو العضوية", false);
                }
            }
            if (missing && attempt <= 3) scheduleJoinCheck(attempt + 1);
        } }, 12, TimeUnit.SECONDS);
    }

    /** Sends frames one at a time, 1.5 s apart, and drops them if the queue grows too long. */
    private void send(final byte[] frame) {
        if (worker.isShutdown() || socket == null) return;
        long now = System.currentTimeMillis();
        long at = Math.max(now, lastSend + 1500);
        if (at - now > 45000) return; // room for a post sent to several rooms
        lastSend = at;
        final Wire ws = socket;
        worker.schedule(new Runnable() { @Override public void run() {
            if (!stopped && ws == socket) sendTracked(ws, frame);
        } }, at - now, TimeUnit.MILLISECONDS);
    }

    private String dmTarget;
    private boolean dmHandled;

    /** Answers in the private chat while handling a DM, otherwise in the room. */
    private void reply(String text) {
        if (text == null || text.isEmpty()) return;
        if (dmTarget == null) { say(text); return; }
        dmHandled = true;
        for (String part : TextChunks.split(text, TextChunks.MAX)) {
            send(new Proto().put(1, "chat_message").put(2, "text").put(4, dmTarget).put(5, part).bytes());
        }
    }

    /** Runs a private message as a command. Returns true if the bot answered or acted. */
    private boolean handleDm(String from, String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return true;
        dmTarget = from;
        dmHandled = false;
        try {
            String k = BotBrain.norm(t).replaceAll("[!.؟?]+$", "");
            if (k.equals("help") || k.equals("اوامر") || k.equals("الاوامر") || k.equals("مساعدة")) {
                reply(dmHelp(from));
            } else {
                handleRoomText(from, t, true);
            }
            return dmHandled;
        } finally {
            dmTarget = null;
        }
    }

    private String dmHelp(String from) {
        StringBuilder sb = new StringBuilder("🤖 أوامر الخاص:\n"
                + "!time  !calc 2+3  !joke  !hikma  !luck  !dice  !coin  !points  !top\n"
                + "قلب / اعجبني / ما اعجبني [رقم المنشور]  |  منشور  |  المنشورات");
        if (access.isVip(from)) sb.append("\nنشر: لنشر منشور في الغرفة (اكتب نشر ثم النص)");
        if (access.isOwner(from)) sb.append("\nالمالك: VIP | إلغاء VIP | قائمة VIP | تحكم | إلغاء تحكم");
        if (access.canManageRoom(from)) sb.append("\nللإدارة: حذف منشور 12 | طرد معرّف | رتبة معرّف admin/member/none");
        return sb.toString();
    }


    /** Builds/uploads the welcome image off the socket worker so heartbeat scheduling is never blocked. */
    private void queueWelcomeCard(final String member, final String avatar, final Wire target) {
        if (target == null || welcomeExecutor.isShutdown()) return;
        final String cardRoom = room;
        try {
            welcomeExecutor.execute(new Runnable() {
                @Override public void run() {
                    try {
                        final String imageUrl = WelcomeCard.createAndUpload(appContext, member, cardRoom, avatar);
                        TalkinClient.this.run(target, new Runnable() {
                            @Override public void run() {
                                enterRoom(cardRoom);
                                send(new Proto().put(1, "room_message").put(2, "image")
                                        .put(6, cardRoom).put(7, imageUrl).bytes());
                                listener.onStatus("تم إرسال بطاقة الترحيب للعضو " + member, true);
                            }
                        });
                    } catch (Exception error) {
                        TalkinClient.this.run(target, new Runnable() {
                            @Override public void run() {
                                enterRoom(cardRoom);
                                say(BotEngine.getWelcomeMessage(member));
                                listener.onStatus("تعذر إنشاء بطاقة الترحيب؛ أُرسلت رسالة نصية بديلة للعضو "
                                        + member, true);
                            }
                        });
                    }
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) { }
    }

    private void say(String text) {
        if (text == null || text.isEmpty()) return;
        if (dmTarget != null) dmHandled = true;
        for (String part : TextChunks.split(text, TextChunks.MAX)) {
            send(new Proto().put(1, "room_message").put(2, "text").put(6, room).put(5, part).bytes());
        }
    }

    /**
     * Sends long AI answers as several small room messages.
     * Each frame stays below 300 UTF-16 code units; send() preserves the
     * existing 1.5-second spacing between outgoing frames.
     */
    private void sayLong(String text) {
        if (text == null || text.trim().isEmpty()) return;
        say(text.trim());
    }

    /** Installs the room features (protection, games, replies). Safe to call again to change settings. */
    void setBrain(final BotBrain.Config cfg, final BotBrain.Store store) {
        if (worker.isShutdown()) return;
        worker.execute(new Runnable() { @Override public void run() {
            stopAllAnnounce();
            brains.clear();
            BotBrain first = null;
            for (final String roomName : roomNames) {
                BotBrain created = new BotBrain(cfg, store, new BotBrain.Out() {
                    @Override public void room(String text) {
                        enterRoom(roomName);
                        say(text);
                    }
                    @Override public void dm(String to, String text) {
                        for (String part : TextChunks.split(text, TextChunks.MAX)) {
                            send(new Proto().put(1, "chat_message").put(2, "text").put(4, to).put(5, part).bytes());
                        }
                    }
                    @Override public void kick(String u) {
                        send(new Proto().put(1, "room_admin").put(2, "kick").put(4, u).put(6, roomName).put(11, "none").bytes());
                    }
                    @Override public void image(String url) {
                        send(new Proto().put(1, "room_message").put(2, "image").put(6, roomName).put(7, url).bytes());
                    }
                    @Override public void ban(String u) {
                        send(new Proto().put(1, "room_admin").put(2, "change_role").put(4, u).put(6, roomName).put(11, "outcast").bytes());
                    }
                }, worker, user, first);
                if (first == null) first = created;
                brains.put(roomKey(roomName), created);
            }
            enterRoom(room);
            for (String n : roomNames) {
                if (joinedRooms.contains(roomKey(n))) brains.get(roomKey(n)).startAnnounce();
            }
        } });
    }

    /** Numbers the post and sends the same text to every room the bot has joined. */
    private void broadcastPost(String author, String text, String originRoom) {
        String message = board.publish(author, text, originRoom);
        String keep = room;
        int sent = 0;
        for (String n : roomNames) {
            if (joinedRooms.contains(roomKey(n)) && enterRoom(n)) {
                say(message);
                sent++;
            }
        }
        enterRoom(keep);
        if (sent == 0) say(message);
        else listener.onStatus("نُشر المنشور في " + sent + " غرفة", true);
    }

    /** Queues a plain-text post to the room this bot has actually joined. */
    void publishText(final String text) {
        if (text == null || text.trim().isEmpty() || worker.isShutdown()) return;
        worker.execute(new Runnable() { @Override public void run() {
            if (!stopped && roomJoined && socket != null) {
                broadcastPost(user, text.trim(), "");
            } else {
                listener.onStatus("لم يُرسل المنشور: البوت ليس داخل الغرفة حالياً", false);
            }
        }});
    }

    /** Extracts an explicit call such as "بوت ..." or "يا بوت ...". */
    private static String aiPrompt(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty()) return null;
        if (t.startsWith("يا")) t = t.substring(2).trim();
        if (!t.startsWith("بوت")) return null;
        if (t.length() > 3) {
            char next = t.charAt(3);
            if (!Character.isWhitespace(next) && "،,:.!؟?".indexOf(next) < 0) return null;
            t = t.substring(4).trim();
        } else {
            t = "";
        }
        return t;
    }

    /** Direct media requests work without requiring the "بوت" prefix. */
    private static boolean isMediaSearchCommand(String text) {
        if (text == null) return false;
        String value = text.trim();
        boolean image = value.startsWith("ابحث عن صور ") || value.startsWith("ابحث لي عن صور ")
                || value.startsWith("ابحث عن صورة ") || value.startsWith("ابحث لي عن صورة ")
                || value.startsWith("دور على صور ") || value.startsWith("دور لي على صور ")
                || value.startsWith("دور على صورة ") || value.startsWith("دور لي على صورة ")
                || value.startsWith("هات صور عن ") || value.startsWith("هات لي صور عن ")
                || value.startsWith("نبي صور عن ") || value.startsWith("صور عن ")
                || value.startsWith("صورة عن ");
        boolean musicWord = value.contains("أغنية") || value.contains("اغنية")
                || value.contains("أغاني") || value.contains("اغاني") || value.contains("موسيقى");
        boolean musicAction = value.startsWith("هات ") || value.startsWith("هات لي ")
                || value.startsWith("جيب ") || value.startsWith("جيب لي ")
                || value.startsWith("ابحث عن ") || value.startsWith("ابحث لي عن ")
                || value.startsWith("نبي ") || value.startsWith("دور على ")
                || value.startsWith("دور لي على ") || value.startsWith("يوتيوب ");
        return image || (musicWord && musicAction);
    }

    /** Cheap local gate; the Worker makes the final decision before speaking. */
    private static boolean isAutoAiCandidate(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 3 || t.length() > 350) return false;
        if (t.indexOf('?') >= 0 || t.indexOf('؟') >= 0) return true;
        String lower = t.toLowerCase(java.util.Locale.ROOT);
        String greeting = lower.replaceAll("[!.,،؟?]+$", "").trim();
        if (greeting.equals("السلام عليكم") || greeting.equals("سلام عليكم")
                || greeting.equals("صباح الخير") || greeting.equals("مساء الخير")
                || greeting.equals("مرحبا") || greeting.equals("مرحبتين")
                || greeting.equals("هلا") || greeting.equals("اهلا")
                || greeting.equals("أهلا") || greeting.equals("شن حالكم")
                || greeting.equals("كيف حالكم")) return true;
        return lower.matches("(?s).*(?:^|\\s)(?:شنو|شن|كيف|علاش|ليش|وين|امتى|متى|منو|هل|كم|قداش|ممكن|تقدر|تعرف|شن رايك|شن رايكم)(?:\\s|$).*");
    }

    private void rememberAiLine(String sender, String message) {
        if (message == null || message.trim().isEmpty()) return;
        String clean = message.trim().replaceAll("\\s+", " ");
        if (clean.length() > 260) clean = clean.substring(0, 260);
        aiRoomHistory.addLast((sender == null ? "عضو" : sender) + ": " + clean);
        while (aiRoomHistory.size() > 8) aiRoomHistory.removeFirst();
    }

    /** Runs Groq through the Cloudflare Worker without blocking Talkinchat's socket worker. */
    private void queueAiReply(final String sender, final String prompt, final Wire target,
                              final boolean auto) {
        if (target == null || aiExecutor.isShutdown() || prompt == null || prompt.trim().isEmpty()) return;
        final String replyRoom = room;
        final String cleanPrompt = prompt.trim();
        if (cleanPrompt.length() > 1000) {
            say("رسالتك طويلة؛ اختصر سؤالك وحاول مرة ثانية.");
            return;
        }
        final String senderKey = AccessControl.normalize(sender);
        Long previous = aiLastRequest.get(senderKey);
        long now = System.currentTimeMillis();
        if (previous != null && now - previous < (auto ? 15000L : 8000L)) return;
        if (auto && now - aiLastAutoRequest < 6000L) return;
        aiLastRequest.put(senderKey, now);
        if (auto) aiLastAutoRequest = now;
        if (aiLastRequest.size() > 300) aiLastRequest.clear();
        final org.json.JSONArray history = new org.json.JSONArray();
        for (String line : aiRoomHistory) history.put(line);

        try {
            aiExecutor.execute(new Runnable() {
                @Override public void run() {
                    String answer = null;
                    String uploadedImageUrl = null;
                    boolean silent = false;
                    try {
                        org.json.JSONObject payload = new org.json.JSONObject();
                        payload.put("message", cleanPrompt);
                        payload.put("auto", auto);
                        payload.put("sender", sender);
                        payload.put("history", history);
                        Request request = new Request.Builder().url(AI_ENDPOINT)
                                .post(RequestBody.create(
                                        MediaType.get("application/json; charset=utf-8"),
                                        payload.toString()))
                                .build();
                        try (Response response = aiHttp.newCall(request).execute()) {
                            String raw = response.body() == null ? "" : response.body().string();
                            org.json.JSONObject result = new org.json.JSONObject(raw);
                            if (response.isSuccessful()) {
                                String type = result.optString("type", "text");
                                if ("silent".equals(type)) {
                                    silent = true;
                                } else {
                                    answer = result.optString("reply", "");
                                }
                                if ("image".equals(type)) {
                                    String encoded = result.optString("imageBase64", "");
                                    if (encoded.isEmpty()) throw new java.io.IOException("لم تصل بيانات الصورة");
                                    byte[] imageBytes = Base64.decode(encoded, Base64.DEFAULT);
                                    uploadedImageUrl = RoomImageUpload.upload(
                                            imageBytes, result.optString("mimeType", "image/jpeg"), user, replyRoom);
                                }
                            } else {
                                answer = result.optString("reply",
                                        "تعذر على المساعد الرد حالياً (HTTP " + response.code() + ").");
                            }
                        }
                    } catch (Exception error) {
                        answer = "تعذر تنفيذ طلب الصورة أو الاتصال بالمساعد حالياً.";
                    }
                    if (silent) return;
                    final String finalAnswer = answer == null || answer.trim().isEmpty()
                            ? (uploadedImageUrl == null ? "لم يصلني رد واضح، حاول مرة أخرى." : "تم تجهيز الصورة.") 
                            : answer.trim();
                    final String finalImageUrl = uploadedImageUrl;
                    TalkinClient.this.run(target, new Runnable() {
                        @Override public void run() {
                            if (!stopped && enterRoom(replyRoom) && joinedRooms.contains(roomId)) {
                                if (finalImageUrl != null) {
                                    send(new Proto().put(1, "room_message").put(2, "image")
                                            .put(6, room).put(7, finalImageUrl).bytes());
                                }
                                sayLong("@" + sender + " " + finalAnswer);
                                rememberAiLine("BOT-LIBYA", finalAnswer);
                            }
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ignored) { }
    }

    /** Arabic explanation for room join failures, or null for other events. */
    private static String roomProblem(String type) {
        if (type.startsWith("room_needs_password")) return "الغرفة تحتاج كلمة مرور، اكتبها في خانة كلمة مرور الغرفة";
        if (type.startsWith("room_wrong_password")) return "كلمة مرور الغرفة غير صحيحة";
        if (type.startsWith("room_needs_captcha")) return "الغرفة تطلب captcha ولا يدعمه البوت";
        if (type.startsWith("room_unauthorized")) return "غير مصرّح للبوت بدخول هذه الغرفة";
        if (type.startsWith("room_membership_required")) return "الغرفة للأعضاء فقط";
        if (type.equals("room_full")) return "الغرفة ممتلئة";
        return null;
    }

    private static final class PendingAdminAction {
        final String action;
        final long expiresAt;
        PendingAdminAction(String action, long expiresAt) {
            this.action = action;
            this.expiresAt = expiresAt;
        }
    }

    /** All privilege decisions use the sender supplied by the Talkinchat event, never message text. */
    private void handleRoomText(String from, String incoming) {
        handleRoomText(from, incoming, false);
    }

    private void handleRoomText(String from, String incoming, boolean dm) {
        if (incoming.isEmpty()) return;
        if (!dm) rememberAiLine(from, incoming);
        String sender = AccessControl.normalize(from);
        long now = System.currentTimeMillis();

        PendingAdminAction pendingAction = pendingAdminActions.get(sender);
        if (pendingAction != null) {
            pendingAdminActions.remove(sender);
            if (pendingAction.expiresAt >= now && access.isOwner(from)) {
                applyOwnerAction(pendingAction.action, incoming);
                return;
            }
        }

        if (incoming.equals("تحكم") || incoming.equals("إلغاء تحكم")
                || incoming.equalsIgnoreCase("VIP") || incoming.equals("إلغاء VIP")) {
            if (!access.isOwner(from)) {
                reply("عذراً، هذا الأمر مخصص للمالك الأساسي فقط.");
                return;
            }
            String action = incoming.equals("تحكم") ? "grant_controller"
                    : incoming.equals("إلغاء تحكم") ? "revoke_controller"
                    : incoming.equalsIgnoreCase("VIP") ? "grant_vip" : "revoke_vip";
            pendingAdminActions.put(sender, new PendingAdminAction(action, now + 60000L));
            reply("اكتب معرّف العضو الآن خلال دقيقة لتنفيذ الأمر.");
            return;
        }

        if (incoming.equals("قائمة VIP")) {
            if (access.isOwner(from)) reply(access.vipList());
            else reply("عذراً، عرض قائمة VIP متاح للمالك الأساسي فقط.");
            return;
        }

        if (handleRoomManagementCommand(from, incoming)) return;

        String senderKey = sender;
        Long pendingUntil = pendingPostRequests.get(senderKey);
        if (pendingUntil != null && pendingUntil >= now) {
            pendingPostRequests.remove(senderKey);
            if (!access.isVip(from)) {
                reply("عذراً، النشر متاح لأعضاء VIP فقط.");
            } else if (!incoming.equals("نشر") && !incoming.equals("!نشر")) {
                broadcastPost(from, incoming, room);
                listener.onStatus("استلم البوت نص النشر من " + from
                        + " ووضعه للإرسال في الغرفة.", true);
            } else {
                reply("لم يتم نشر نص فارغ. اكتب «نشر» للبدء من جديد.");
            }
            return;
        }

        pendingPostRequests.remove(senderKey);
        if (incoming.equals("نشر") || incoming.equals("!نشر")) {
            if (!access.isVip(from)) {
                reply("عذراً، النشر متاح لأعضاء VIP فقط.");
                return;
            }
            pendingPostRequests.put(senderKey, now + 60000L);
            reply(from + "، اكتب نص المنشور الآن خلال دقيقة.");
            return;
        }

        String postReply = board.handle(from, incoming, access.canManageRoom(from), room);
        if (postReply != null) {
            reply(postReply);
            return;
        }

        if (dm) {
            String dmReply = brain == null ? null : brain.dmCommand(from, incoming);
            if (dmReply != null) reply(dmReply);
            return;
        }

        // Explicit calls always work. Smart mode considers likely questions only;
        // the Worker decides whether the message deserves a public answer.
        if (!dm) {
            String prompt = aiPrompt(incoming);
            boolean auto = false;
            if (prompt == null && isMediaSearchCommand(incoming)) {
                prompt = incoming;
            }
            if (prompt == null && isAutoAiCandidate(incoming)) {
                prompt = incoming;
                auto = true;
            }
            if (prompt != null && !prompt.isEmpty()) {
                queueAiReply(from, prompt, socket, auto);
                return;
            }
        }

        // Room features. Admin rights follow the owner/controller list of this bot.
        String role = access.canManageRoom(from) ? "admin" : "member";
        if (brain != null && brain.onRoomText(from, role, incoming)) return;

        String commandReply = BotEngine.processCommand(incoming);
        if (commandReply != null && !commandReply.isEmpty()) reply(commandReply);
    }

    private void applyOwnerAction(String action, String targetText) {
        String target = targetText.trim();
        if (target.isEmpty() || target.length() > 64 || target.contains(" ")) {
            reply("معرّف العضو غير صالح. أعد الأمر واكتب معرّفاً واحداً.");
            return;
        }
        boolean changed;
        switch (action) {
            case "grant_controller":
                changed = access.grantController(target);
                reply(changed ? "تم منح " + target + " صلاحية التحكم."
                        : "العضو يملك صلاحية التحكم بالفعل أو أن المعرّف غير صالح.");
                break;
            case "revoke_controller":
                changed = access.revokeController(target);
                reply(changed ? "تم سحب صلاحية التحكم من " + target + "."
                        : "لم يكن العضو ضمن قائمة المتحكمين.");
                break;
            case "grant_vip":
                changed = access.grantVip(target);
                reply(changed ? "تم منح " + target + " عضوية VIP."
                        : "العضو عضو VIP بالفعل أو أن المعرّف غير صالح.");
                break;
            case "revoke_vip":
                changed = access.revokeVip(target);
                pendingPostRequests.remove(AccessControl.normalize(target));
                reply(changed ? "تم إلغاء عضوية VIP من " + target + "."
                        : "العضو ليس ضمن قائمة VIP.");
                break;
            default:
                break;
        }
    }

    /** Controllers may moderate the current room, but cannot alter controller or VIP lists. */
    private boolean handleRoomManagementCommand(String from, String incoming) {
        if (!incoming.startsWith("طرد ") && !incoming.startsWith("رتبة ")) return false;
        if (!access.canManageRoom(from)) {
            reply("عذراً، هذا الأمر متاح للمالك أو لمن مُنح صلاحية التحكم.");
            return true;
        }
        String[] parts = incoming.trim().split("\\s+");
        if (parts.length == 2 && parts[0].equals("طرد")) {
            String target = parts[1];
            sendTracked(socket, new Proto().put(1, "room_admin").put(2, "kick")
                    .put(4, target).put(6, room).put(11, "none").bytes());
            reply("تم إرسال طلب طرد العضو " + target + " إلى الخادم.");
            return true;
        }
        if (parts.length == 3 && parts[0].equals("رتبة")) {
            String target = parts[1];
            String role = parts[2].toLowerCase(java.util.Locale.ROOT);
            if (!role.equals("admin") && !role.equals("member") && !role.equals("none")) {
                reply("الرتب المسموحة بهذا الأمر: admin أو member أو none.");
                return true;
            }
            sendTracked(socket, new Proto().put(1, "room_admin").put(2, "change_role")
                    .put(4, target).put(6, room).put(11, role).bytes());
            reply("تم إرسال طلب تغيير رتبة " + target + " إلى الخادم.");
            return true;
        }
        reply("الصيغة: طرد معرّف_العضو أو رتبة معرّف_العضو admin/member/none");
        return true;
    }

    private void handle(byte[] frame) {
        try {
            Proto f = Proto.parse(frame);
            long now = System.currentTimeMillis();
            lastFrameAt = now;
            lastFrameNumber = f.number(1);
            if (seen.add(f.number(1))) listener.onStatus("إطار من الخادم رقم " + f.number(1), true);
            if (f.number(1) == 99) {
                // The official app answers every server heartbeat with an "ok" frame, right away.
                heartbeatCount++;
                lastHeartbeatAt = now;
                sendTracked(socket, new Proto().put(1, "ok").bytes());
                return;
            }
            if (f.number(1) == 16) {
                loggedIn = true;
                join();
                sendStatus();
            } else if (f.number(1) == 6 && f.has(10)) {
                Proto e = Proto.parse(f.raw(10));
                String type = e.text(1);
                String from = e.text(2).isEmpty() ? e.text(22) : e.text(2);
                String problem = roomProblem(type);
                String eventRoom = e.text(13);
                boolean known = enterRoom(eventRoom);
                boolean joinType = type.equals("you_joined") || type.equals("you_rejoined");
                if (!known && joinType && !eventRoom.isEmpty()) {
                    // The server writes this room differently from the settings: link it to the next unconfirmed room.
                    String pending = firstPendingRoom();
                    if (pending != null) {
                        roomAliases.put(roomKey(eventRoom), pending);
                        known = enterRoom(eventRoom);
                        listener.onStatus("الخادم يسمّي الغرفة «" + eventRoom + "»؛ ربطتها بالغرفة المكتوبة «" + pending + "»", true);
                    }
                }
                if (known && joinType && !eventRoom.isEmpty() && !eventRoom.equals(room)) {
                    serverNames.put(roomId, eventRoom); // send with the server's own spelling
                    room = eventRoom;
                }
                if (!known && !joinType && problem == null && unknownSeen.size() < 6
                        && unknownSeen.add(eventRoom.isEmpty() ? "(بلا اسم)" : eventRoom)) {
                    listener.onStatus("وصل حدث «" + type + "» من غرفة غير معروفة «"
                            + (eventRoom.isEmpty() ? "بلا اسم" : eventRoom) + "»؛ الغرف المضبوطة: " + roomNames, false);
                }
                if (problem != null) {
                    if (known) {
                        joinedRooms.remove(roomId);
                        failedRooms.add(roomId); // wrong password, full, not allowed: do not keep retrying
                    }
                    roomJoined = !joinedRooms.isEmpty();
                    listener.onStatus(problem + (known && roomNames.size() > 1 ? " (" + room + ")" : ""), false);
                } else if (known && joinType) {
                    delay = 2;
                    joinedRooms.add(roomId);
                    roomJoined = true;
                    if (brain != null) brain.setMembers(e.texts(40));
                    if (brain != null) brain.startAnnounce();
                    listener.onStatus("البوت داخل الغرفة: " + room, true);
                } else if (known && !from.equalsIgnoreCase(user)) {
                    if (!joinedRooms.contains(roomId)) {
                        // Events from this room are arriving, so the bot is in it even without a join confirmation.
                        joinedRooms.add(roomId);
                        roomJoined = true;
                        if (brain != null) brain.startAnnounce();
                        listener.onStatus("وصلت أحداث الغرفة «" + room + "» فاعتبرتها مفتوحة", true);
                    }
                    if (type.equals("user_joined") || type.equals("joined")) {
                        if (brain != null) brain.onJoin(from);
                        long welcomeAt = System.currentTimeMillis();
                        String welcomeKey = from.toLowerCase(java.util.Locale.ROOT);
                        Long previous = recentWelcomes.get(welcomeKey);
                        if (previous == null || welcomeAt - previous > 10000) {
                            recentWelcomes.put(welcomeKey, welcomeAt);
                            if (recentWelcomes.size() > 256) {
                                java.util.Iterator<String> it = recentWelcomes.keySet().iterator();
                                if (it.hasNext()) { it.next(); it.remove(); }
                            }
                            queueWelcomeCard(from, e.text(10), socket);
                        }
                    } else if (type.equals("user_left")) {
                        if (brain != null) brain.onLeave(from);
                    } else if (type.equals("text")) {
                        String incoming = e.text(6) == null ? "" : e.text(6).trim();
                        handleRoomText(from, incoming);
                    }
                }
            } else if (f.number(1) == 12 && f.has(9)) {
                enterRoom(roomNames.get(0));
                Proto m = Proto.parse(f.raw(9));
                String sender = m.text(3);
                if (m.text(1).equals("text") && !sender.equalsIgnoreCase(user)) {
                    if (!handleDm(sender, m.text(5)) && brain != null) brain.onDm(sender, m.text(5));
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Frame format we do not understand.
        }
    }
}