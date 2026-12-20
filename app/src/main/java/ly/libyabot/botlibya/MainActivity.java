
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.content.SharedPreferences;
import android.util.Base64;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;

import java.net.InetSocketAddress;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

public class MainActivity extends Activity {

    private LinearLayout box;
    private ScrollView mainScroll;
    private View accountAnchor;
    private View welcomeAnchor;
    private View publishAnchor;
    private View logAnchor;
    private TextView status;
    private TextView log;

    private EditText username;
    private EditText password;
    private EditText room;
    private EditText roomPassword;
    private CheckBox specialPhoto;
    private EditText specialField, profileStatus, farewellField, dmReplyField, badWordsField, autoRepliesField,
            announceField, announceMinField;
    private EditText welcome;

    private CheckBox autoWelcome;
    private static TalkinClient client;
    private static final java.util.List<TalkinClient> roomClients = new java.util.ArrayList<>();
    private static MainActivity ui;
    private android.net.ConnectivityManager.NetworkCallback netCallback;
    private String lastNet = "";

    /** Logs network changes, to tell apart a network drop from a server disconnect. */
    private void watchNetwork() {
        final android.net.ConnectivityManager cm =
                (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        unwatchNetwork();
        netCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(android.net.Network n) { note("الشبكة متاحة #" + n); }
            @Override public void onLost(android.net.Network n) { note("الشبكة فُقدت #" + n); }
            @Override public void onCapabilitiesChanged(android.net.Network n,
                                                       android.net.NetworkCapabilities c) {
                String type = c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                        : c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ? "بيانات"
                        : c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) ? "VPN" : "أخرى";
                String now = "#" + n + " " + type;
                if (!now.equals(lastNet)) { lastNet = now; note("الشبكة: " + now); }
            }
        };
        try {
            cm.registerNetworkCallback(new android.net.NetworkRequest.Builder()
                    .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), netCallback);
        } catch (Exception e) { netCallback = null; }
    }

    private void unwatchNetwork() {
        if (netCallback == null) return;
        try {
            ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE))
                    .unregisterNetworkCallback(netCallback);
        } catch (Exception ignored) { }
        netCallback = null;
    }

    private void note(String text) {
        MainActivity a = ui;
        if (a != null) a.runOnUiThread(() -> a.addLog(text));
    }

    private final int gold = Color.rgb(218, 170, 55);
    private final int black = Color.rgb(10, 10, 10);

    private SharedPreferences prefs;
    private TalkinchatConnection talkinchatConnection;

    private final BroadcastReceiver screenTextReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String captured = intent.getStringExtra(
                TalkinchatAccessibilityService.EXTRA_SCREEN_TEXT
            );
            if (captured != null && !captured.trim().isEmpty()) {
                addLog("نص شاشة Talkinchat:\n" + captured);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = this;
        installCrashReport();

        prefs = getSharedPreferences("BOT_SETTINGS", MODE_PRIVATE);

        mainScroll = new ScrollView(this);
        mainScroll.setBackgroundColor(black);

        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(22, 28, 22, 25);

        mainScroll.addView(box);
        setContentView(mainScroll);

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextColor(gold);
        title.setTextSize(32);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView subtitle = makeText("مدير بوت Talkinchat");
        subtitle.setGravity(Gravity.CENTER);
        box.addView(subtitle);

        addSpace();

        status = makeText("● غير متصل");
        status.setTextColor(Color.RED);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(18);
        box.addView(status);

        addSpace();

        TextView dashboardTitle = makeText("لوحة التحكم الرئيسية");
        dashboardTitle.setTextSize(21);
        dashboardTitle.setTypeface(null, Typeface.BOLD);
        dashboardTitle.setGravity(Gravity.CENTER);
        box.addView(dashboardTitle);
        TextView dashboardHint = makeText("اختر القسم للانتقال مباشرة إلى أدواته");
        dashboardHint.setTextColor(Color.LTGRAY);
        dashboardHint.setTextSize(13);
        dashboardHint.setGravity(Gravity.CENTER);
        box.addView(dashboardHint);
        addDashboardNavigation();

        accountAnchor = addSectionAnchor();
        box.addView(makeText("الحساب والاتصال بالغرفة"));


        username = makeInput("معرّف البوت");
        username.setText(prefs.getString("username", ""));
        box.addView(username);

        password = makeInput("كلمة مرور البوت");
        password.setInputType(129);
        password.setText(loadSavedPassword());
        box.addView(password);

        Button save = makeButton("حفظ بيانات الحساب");
        box.addView(save);
        save.setOnClickListener(v -> saveSettings());

        addSpace();

        box.addView(makeText("اسم الغرفة"));

        room = makeInput("اسم الغرفة");
        room.setSingleLine(false);
        room.setMinLines(2);
        room.setHint("أسماء الغرف (افصل بينها بفاصلة أو سطر جديد)");
        room.setText(prefs.getString("room", "ليبيا"));
        box.addView(room);
        roomPassword = makeInput("كلمة مرور الغرفة (اختياري)");
        roomPassword.setText(prefs.getString("roomPassword", ""));
        box.addView(roomPassword);

        Button connect = makeButton("اختبار اتصال الخادم TLS");
        box.addView(connect);
        connect.setOnClickListener(v -> testTLS());

        Button websocket = makeButton("اتصال WebSocket بالخادم");
        box.addView(websocket);
        websocket.setOnClickListener(v -> testWebSocket());

        Button prepareMessage = makeButton("تجهيز رسالة اختبار للغرفة");
        box.addView(prepareMessage);
        prepareMessage.setOnClickListener(v -> prepareTestMessage());

        Button httpTest = makeButton("اختبار HTTP");
        box.addView(httpTest);
        httpTest.setOnClickListener(v -> testHTTP());

        Button disconnect = makeButton("قطع اتصال WebSocket");
        box.addView(disconnect);
        disconnect.setOnClickListener(v -> {
            if (talkinchatConnection != null) {
                talkinchatConnection.disconnect();
            } else {
                status.setText("● غير متصل");
                status.setTextColor(Color.RED);
            }
            addLog("تم طلب قطع اتصال WebSocket.");
        });

        welcomeAnchor = addSectionAnchor();
        addSpace();
        box.addView(makeText("الترحيب وحالة الحساب"));


        welcome = makeInput("رسالة الترحيب");
        welcome.setText(
            prefs.getString(
                "welcome",
                "أهلاً وسهلاً بك في غرفة ليبيا 🌹"
            )
        );
        box.addView(welcome);

        autoWelcome = new CheckBox(this);
        autoWelcome.setText("تشغيل الترحيب التلقائي");
        autoWelcome.setTextColor(Color.WHITE);
        autoWelcome.setButtonTintList(ColorStateList.valueOf(gold));
        autoWelcome.setChecked(
            prefs.getBoolean("autoWelcome", false)
        );
        box.addView(autoWelcome);

        box.addView(makeText("حالة حساب البوت (تظهر في ملفه الشخصي)"));
        profileStatus = makeInput("اكتب الحالة هنا");
        profileStatus.setText(prefs.getString("profileStatus", ""));
        box.addView(profileStatus);
        Button saveStatus = makeButton("تحديث حالة الحساب");
        box.addView(saveStatus);
        saveStatus.setOnClickListener(v -> {
            String text = profileStatus.getText().toString().trim();
            prefs.edit().putString("profileStatus", text).apply();
            if (client != null) client.setStatus(text);
            else addLog("حُفظت الحالة، وتُرسل عند تشغيل البوت.");
        });

        box.addView(makeText("مزايا البوت (اتركها فارغة لتعطيلها). استخدم {name} لاسم العضو"));
        farewellField = featureInput(box, "رسالة وداع عند خروج عضو", "farewell", false);
        dmReplyField = featureInput(box, "رد تلقائي على الرسائل الخاصة", "dmReply", false);
        badWordsField = featureInput(box, "كلمات ممنوعة (مفصولة بفاصلة)", "badWords", true);
        autoRepliesField = featureInput(box, "ردود تلقائية: سطر لكل رد بصيغة كلمة=الرد", "autoReplies", true);
        announceField = featureInput(box, "نص الإعلان الدوري (فارغ = حكمة عشوائية)", "announce", false);
        announceMinField = featureInput(box, "كل كم دقيقة؟ (0 = إيقاف، الحد الأدنى 5)", "announceMin", false);
        announceMinField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(makeText("ترحيب خاص بأعضاء: سطر لكل عضو بصيغة اسم=الرسالة أو اسم فقط. "
                + "استخدم | لسطر جديد، و{name} {role} {points} {rank}"));
        specialField = featureInput(box, "مثال: abdo=أهلاً {name} | رتبتك {role}", "special", true);
        specialPhoto = new CheckBox(this);
        specialPhoto.setText("إرسال صورة العضو مع الترحيب الخاص");
        specialPhoto.setTextColor(Color.WHITE);
        specialPhoto.setButtonTintList(ColorStateList.valueOf(gold));
        specialPhoto.setChecked(prefs.getBoolean("specialPhoto", true));
        box.addView(specialPhoto);

        Button saveFeatures = makeButton("حفظ مزايا البوت");
        box.addView(saveFeatures);
        saveFeatures.setOnClickListener(v -> {
            saveFeatures();
            if (client != null) client.setBrain(brainConfig(), brainStore());
            addLog("تم حفظ مزايا البوت.");
        });

        Button battery = makeButton("السماح بالعمل في الخلفية (تعطيل توفير البطارية)");
        box.addView(battery);
        battery.setOnClickListener(v -> {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                addLog("التطبيق مستثنى من توفير البطارية بالفعل.");
                return;
            }
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });

        Button startBot = makeButton("تشغيل البوت");
        box.addView(startBot);
        startBot.setOnClickListener(v -> startBot());

        Button stopBot = makeButton("إيقاف البوت");
        box.addView(stopBot);
        stopBot.setOnClickListener(v -> stopBot());

        Button saveWelcome = makeButton("حفظ إعدادات الترحيب");
        box.addView(saveWelcome);

        saveWelcome.setOnClickListener(v -> {
            prefs.edit()
                .putString("welcome", welcome.getText().toString())
                .putBoolean("autoWelcome", autoWelcome.isChecked())
                .apply();
            applyWelcome();

            addLog("تم حفظ إعدادات الترحيب محلياً.");
        });

        publishAnchor = addSectionAnchor();
        addSpace();
        box.addView(makeText("النشر النصي في الغرفة الحالية"));

        EditText roomPost = new EditText(this);
        roomPost.setHint("اكتب المنشور الذي تريد إرساله إلى أعضاء الغرفة...");
        roomPost.setHintTextColor(Color.GRAY);
        roomPost.setTextColor(Color.WHITE);
        roomPost.setTextSize(16);
        roomPost.setMinLines(3);
        roomPost.setMaxLines(6);
        roomPost.setGravity(Gravity.TOP | Gravity.RIGHT);
        roomPost.setPadding(15, 12, 15, 12);
        roomPost.setBackgroundColor(Color.rgb(35, 35, 35));
        box.addView(roomPost, new LinearLayout.LayoutParams(-1, -2));

        Button publishPost = makeButton("نشر الآن في الغرفة");
        box.addView(publishPost);
        publishPost.setOnClickListener(v -> {
            String post = roomPost.getText().toString().trim();
            if (post.isEmpty()) {
                Toast.makeText(this, "اكتب نص المنشور أولاً", Toast.LENGTH_SHORT).show();
            } else if (client == null) {
                addLog("لم يُرسل المنشور: شغّل البوت وادخل به الغرفة أولاً.");
                Toast.makeText(this, "البوت غير متصل بالغرفة", Toast.LENGTH_SHORT).show();
            } else {
                RoomBroadcastHub.broadcastText(post);
                addLog("تم وضع المنشور النصي في طابور الإرسال لكل الغرف المتصلة.");
                roomPost.setText("");
            }
        });

        Button chooseImage = makeButton("اختيار صورة ونشرها");
        box.addView(chooseImage);
        chooseImage.setOnClickListener(v -> {
            if (client == null) {
                Toast.makeText(this, "شغّل البوت وادخل به الغرفة أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(pick, "اختر صورة للنشر"), 731);
        });

        logAnchor = addSectionAnchor();
        addSpace();
        box.addView(makeText("سجل النشاط"));


        log = new TextView(this);
        log.setTextColor(gold);
        log.setTextSize(14);
        log.setText("التطبيق جاهز.\n");
        box.addView(log);

        IntentFilter screenTextFilter = new IntentFilter(
            TalkinchatAccessibilityService.ACTION_SCREEN_TEXT
        );
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenTextReceiver, screenTextFilter,
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenTextReceiver, screenTextFilter);
        }
        addLog("مستقبل نص شاشة Talkinchat جاهز.");
    }


    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 731 || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (client == null) {
            Toast.makeText(this, "البوت غير متصل بالغرفة", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.net.Uri uri = data.getData();
            String mime = getContentResolver().getType(uri);
            if (mime == null || !mime.startsWith("image/")) {
                Toast.makeText(this, "الملف المحدد ليس صورة", Toast.LENGTH_SHORT).show();
                return;
            }
            byte[] bytes;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) throw new java.io.IOException("تعذر فتح الصورة");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    if (out.size() + count > 6 * 1024 * 1024) {
                        throw new java.io.IOException("حجم الصورة أكبر من 6 ميجابايت");
                    }
                    out.write(buffer, 0, count);
                }
                bytes = out.toByteArray();
            }
            for (TalkinClient roomClient : new java.util.ArrayList<>(roomClients)) {
                roomClient.publishImage(bytes, mime);
            }
            addLog("تم استلام الصورة ووضعها في طابور الرفع والنشر لكل الغرف المتصلة.");
            Toast.makeText(this, "جاري رفع الصورة ونشرها", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            addLog("تعذر تجهيز الصورة: " + error.getMessage());
            Toast.makeText(this, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show();
        }
    }

    /** Adds a compact dashboard navigation row without changing the existing controls. */
    private void addDashboardNavigation() {
        addNavigationRow("الحساب والاتصال", 1, "الترحيب والحالة", 2);
        addNavigationRow("النشر النصي", 3, "سجل النشاط", 4);
    }

    private View sectionAnchor(int section) {
        switch (section) {
            case 1: return accountAnchor;
            case 2: return welcomeAnchor;
            case 3: return publishAnchor;
            case 4: return logAnchor;
            default: return null;
        }
    }

    private void addNavigationRow(String firstLabel, int firstSection,
                                  String secondLabel, int secondSection) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.setMargins(0, 2, 0, 2);
        box.addView(row, rowParams);
        row.addView(makeNavigationButton(firstLabel, firstSection),
                new LinearLayout.LayoutParams(0, -2, 1f));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(8, 1));
        row.addView(makeNavigationButton(secondLabel, secondSection),
                new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private Button makeNavigationButton(String label, int section) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(gold);
        button.setTextSize(13);
        button.setAllCaps(false);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.rgb(28, 28, 28));
        shape.setCornerRadius(16);
        shape.setStroke(1, gold);
        button.setBackground(shape);
        button.setOnClickListener(v -> {
            View target = sectionAnchor(section);
            if (target != null && mainScroll != null) {
                mainScroll.post(() -> mainScroll.smoothScrollTo(0, target.getTop()));
            }
        });
        return button;
    }

    private View addSectionAnchor() {
        View anchor = new View(this);
        box.addView(anchor, new LinearLayout.LayoutParams(1, 1));
        return anchor;
    }

    private void startBot() {
        saveSettings();
        String user = username.getText().toString().trim();
        String pass = password.getText().toString();
        String roomsText = room.getText().toString().trim();
        java.util.LinkedHashMap<String, String> selectedRooms = new java.util.LinkedHashMap<>();
        for (String item : roomsText.split("[,;\\n]+")) {
            String name = item.trim();
            if (!name.isEmpty()) {
                selectedRooms.put(name.toLowerCase(java.util.Locale.ROOT), name);
            }
        }
        if (user.isEmpty() || pass.isEmpty() || selectedRooms.isEmpty()) {
            addLog("أدخل معرّف الحساب وكلمة المرور واسم غرفة واحدة على الأقل.");
            return;
        }
        stopBot();
        applyWelcome();

        String deviceId = android.provider.Settings.Secure.getString(
                getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        if (deviceId == null) deviceId = "unknown-android-id";

        ui = this;
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        android.content.Intent service = new android.content.Intent(this, BotService.class);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);

        saveFeatures();
        for (String selectedRoom : selectedRooms.values()) {
            TalkinClient roomClient = new TalkinClient(user, pass, selectedRoom,
                    roomPassword.getText().toString().trim(), deviceId, prefs, getApplicationContext(), (text, online) -> {
                MainActivity a = ui;
                if (a != null) a.runOnUiThread(() -> a.show(text, online));
            });
            roomClients.add(roomClient);
            RoomBroadcastHub.register(roomClient);
            roomClient.setBrain(brainConfig(), brainStore());
            roomClient.setStatus(profileStatus.getText().toString());
            roomClient.start();
        }
        client = roomClients.isEmpty() ? null : roomClients.get(0);
        addLog("بدأ تشغيل الحساب نفسه عبر " + roomClients.size() + " اتصال غرفة.");
        watchNetwork();
    }

    private EditText featureInput(LinearLayout box, String hint, String key, boolean multiline) {
        EditText field = makeInput(hint);
        field.setText(prefs.getString(key, ""));
        if (multiline) {
            field.setSingleLine(false);
            field.setMinLines(3);
        }
        box.addView(field);
        return field;
    }

    private void saveFeatures() {
        prefs.edit()
                .putString("farewell", farewellField.getText().toString())
                .putString("dmReply", dmReplyField.getText().toString())
                .putString("badWords", badWordsField.getText().toString())
                .putString("autoReplies", autoRepliesField.getText().toString())
                .putString("announce", announceField.getText().toString())
                .putString("announceMin", announceMinField.getText().toString())
                .putString("special", specialField.getText().toString())
                .putBoolean("specialPhoto", specialPhoto.isChecked())
                .apply();
    }

    private BotBrain.Config brainConfig() {
        BotBrain.Config c = new BotBrain.Config();
        c.farewell = farewellField.getText().toString();
        c.dmReply = dmReplyField.getText().toString();
        c.badWords = badWordsField.getText().toString();
        c.autoReplies = autoRepliesField.getText().toString();
        c.announce = announceField.getText().toString();
        c.special = specialField.getText().toString();
        c.specialPhoto = specialPhoto.isChecked();
        try { c.announceMinutes = Integer.parseInt(announceMinField.getText().toString().trim()); }
        catch (NumberFormatException e) { c.announceMinutes = 0; }
        return c;
    }

    private BotBrain.Store brainStore() {
        return new BotBrain.Store() {
            @Override public String load() { return prefs.getString("points", ""); }
            @Override public void save(String data) { prefs.edit().putString("points", data).apply(); }
        };
    }

    private void show(String text, boolean online) {
        status.setText("● " + text);
        status.setTextColor(online ? Color.GREEN : Color.RED);
        addLog(text);
        if (text != null && text.startsWith("رفض الخادم الدخول:")) {
            addLog("تعذر دخول إحدى الغرف؛ تستمر الاتصالات الأخرى إن كانت متصلة.");
        }
    }

    /** Saves a crash trace and shows it on the next launch. */
    private void installCrashReport() {
        final android.content.SharedPreferences p = getSharedPreferences("crash", MODE_PRIVATE);
        String last = p.getString("trace", null);
        if (last != null) {
            p.edit().remove("trace").apply();
            TextView view = new TextView(this);
            view.setText(last);
            view.setTextIsSelectable(true);
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(view);
            new android.app.AlertDialog.Builder(this).setTitle("سبب الإغلاق السابق")
                    .setView(scroll).setPositiveButton("حسناً", null).show();
        }
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                String trace = android.util.Log.getStackTraceString(e);
                p.edit().putString("trace",
                        trace.substring(0, Math.min(trace.length(), 3000))).commit();
                if (old != null) old.uncaughtException(t, e);
            }
        });
    }


    private void stopBot() {
        for (TalkinClient roomClient : new java.util.ArrayList<>(roomClients)) {
            RoomBroadcastHub.unregister(roomClient);
            roomClient.stop();
        }
        roomClients.clear();
        client = null;
        unwatchNetwork();
        stopService(new android.content.Intent(this, BotService.class));
    }

    private void applyWelcome() {
        BotEngine.setWelcomeMessage(welcome.getText().toString());
        BotEngine.setWelcomeEnabled(autoWelcome.isChecked());
    }

    @Override
    protected void onDestroy() {
        if (ui == this) ui = null;
        if (talkinchatConnection != null) {
            talkinchatConnection.shutdown();
            talkinchatConnection = null;
        }
        try {
            unregisterReceiver(screenTextReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        super.onDestroy();
    }

    private void prepareTestMessage() {
        String message = "رسالة اختبار من BOT-LIBYA";
        Intent command = new Intent(
            TalkinchatAccessibilityService.ACTION_FILL_COMPOSER
        );
        command.setPackage(getPackageName());
        command.putExtra(TalkinchatAccessibilityService.EXTRA_MESSAGE, message);
        sendBroadcast(command);
        addLog("أرسلنا طلب تجهيز رسالة إلى خدمة إمكانية الوصول.");
        Toast.makeText(this, "افتح Talkinchat على الغرفة أولاً", Toast.LENGTH_LONG).show();
    }

    private static final String PASSWORD_KEY_ALIAS = "botlibya_password_key";

    private String encryptPassword(String plain) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key;
        if (store.containsAlias(PASSWORD_KEY_ALIAS)) {
            key = (SecretKey) store.getKey(PASSWORD_KEY_ALIAS, null);
        } else {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(PASSWORD_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true).build());
            key = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        byte[] packed = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, packed, 0, iv.length);
        System.arraycopy(encrypted, 0, packed, iv.length, encrypted.length);
        return Base64.encodeToString(packed, Base64.NO_WRAP);
    }

    private String decryptPassword(String encoded) throws Exception {
        byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
        if (packed.length <= 12) throw new IllegalArgumentException("بيانات كلمة المرور غير صالحة");
        byte[] iv = java.util.Arrays.copyOfRange(packed, 0, 12);
        byte[] encrypted = java.util.Arrays.copyOfRange(packed, 12, packed.length);
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(PASSWORD_KEY_ALIAS, null);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private String loadSavedPassword() {
        String encrypted = prefs.getString("password_secure", null);
        if (encrypted != null) { try { return decryptPassword(encrypted); } catch (Exception e) { return ""; } }
        String legacy = prefs.getString("password", "");
        if (!legacy.isEmpty()) {
            try { prefs.edit().putString("password_secure", encryptPassword(legacy)).remove("password").apply(); return legacy; }
            catch (Exception ignored) { prefs.edit().remove("password").apply(); return ""; }
        }
        return "";
    }

    private void saveSettings() {

        String user = username.getText().toString().trim();
        String pass = password.getText().toString();
        String selectedRoom = room.getText().toString().trim();

        android.content.SharedPreferences.Editor editor = prefs.edit()
            .putString("username", user)
            .putString("room", selectedRoom)
            .putString("roomPassword", roomPassword.getText().toString().trim())
            .remove("password");
        try { editor.putString("password_secure", encryptPassword(pass)); }
        catch (Exception e) { editor.remove("password_secure"); addLog("تعذر تشفير كلمة المرور؛ لن تُحفظ، لكن يمكن تشغيل البوت بها الآن."); }
        editor.apply();

        addLog("تم حفظ بيانات الحساب على الهاتف.");

        Toast.makeText(
            this,
            "تم الحفظ",
            Toast.LENGTH_SHORT
        ).show();
    }

    private void testTLS() {

        status.setText("● جاري اختبار TLS...");
        status.setTextColor(gold);

        addLog("بدء اختبار chatp.net:5335");

        new Thread(() -> {

            SSLSocket socket = null;

            try {

                SSLSocketFactory factory =
                    (SSLSocketFactory) SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket();

                socket.connect(
                    new InetSocketAddress("chatp.net", 5335),
                    10000
                );

                socket.setSoTimeout(5000);
                socket.startHandshake();

                String protocol = socket.getSession().getProtocol();
                String cipher = socket.getSession().getCipherSuite();

                runOnUiThread(() -> {
                    status.setText("● اتصال TLS ناجح");
                    status.setTextColor(Color.GREEN);
                    addLog("TLS: " + protocol);
                    addLog("Cipher: " + cipher);
                    addLog("هذا لا يعني تسجيل الدخول أو دخول الغرفة.");
                });

            } catch (Exception e) {

                runOnUiThread(() -> {
                    status.setText("● فشل TLS");
                    status.setTextColor(Color.RED);
                    addLog("خطأ TLS: " + e.getMessage());
                });

            } finally {

                try {
                    if (socket != null) socket.close();
                } catch (Exception ignored) {}
            }

        }).start();
    }

    private void testWebSocket() {
        if (talkinchatConnection != null &&
                talkinchatConnection.isConnectingOrConnected()) {
            addLog("الاتصال جارٍ بالفعل أو متصل.");
            return;
        }

        talkinchatConnection = new TalkinchatConnection(
                new TalkinchatConnection.Listener() {
                    @Override
                    public void onConnecting() {
                        runOnUiThread(() -> {
                            status.setText("● جاري الاتصال عبر WebSocket...");
                            status.setTextColor(gold);
                            addLog("بدء اتصال WSS مع chatp.net:5333/server");
                        });
                    }

                    @Override
                    public void onConnected(String message) {
                        runOnUiThread(() -> {
                            status.setText("● WebSocket متصل");
                            status.setTextColor(Color.GREEN);
                            addLog(message);
                            addLog("نجاح الاتصال لا يعني تسجيل الدخول أو دخول غرفة.");
                        });
                    }

                    @Override
                    public void onTextMessage(String text) {
                        runOnUiThread(() -> addLog("رسالة نصية: " + text));
                    }

                    @Override
                    public void onBinaryMessage(byte[] data) {
                        runOnUiThread(() ->
                                addLog("وصلت رسالة Binary بحجم " + data.length + " بايت."));
                    }

                    @Override
                    public void onDisconnected(String reason) {
                        runOnUiThread(() -> {
                            status.setText("● غير متصل");
                            status.setTextColor(Color.RED);
                            addLog(reason);
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            status.setText("● فشل اتصال WebSocket");
                            status.setTextColor(Color.RED);
                            addLog("خطأ الاتصال: " + message);
                        });
                    }
                }
        );

        talkinchatConnection.connect();
    }

    private void testHTTP() {

        status.setText("● جاري اختبار HTTP...");
        status.setTextColor(gold);

        addLog("بدء اختبار HTTP على chatp.net:5333");

        new Thread(() -> {

            SSLSocket socket = null;

            try {

                SSLSocketFactory factory =
                    (SSLSocketFactory) SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket();

                socket.connect(
                    new InetSocketAddress("chatp.net", 5333),
                    10000
                );

                socket.setSoTimeout(10000);

                SSLParameters parameters = socket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);

                socket.startHandshake();

                String request =
                    "GET / HTTP/1.1\r\n" +
                    "Host: chatp.net:5333\r\n" +
                    "Connection: close\r\n" +
                    "\r\n";

                OutputStream output = socket.getOutputStream();

                output.write(
                    request.getBytes(StandardCharsets.UTF_8)
                );
                output.flush();

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        socket.getInputStream(),
                        StandardCharsets.UTF_8
                    )
                );

                String response = reader.readLine();

                if (response == null) {
                    throw new Exception("لم تصل استجابة HTTP.");
                }

                final String result = response;

                runOnUiThread(() -> {
                    addLog("HTTP: " + result);
                    status.setText("● وصل رد HTTP من الخادم");
                    status.setTextColor(Color.GREEN);
                    addLog("هذا اختبار HTTP فقط وليس تسجيل دخول.");
                });

            } catch (Exception e) {

                runOnUiThread(() -> {
                    status.setText("● فشل اختبار HTTP");
                    status.setTextColor(Color.RED);
                    addLog("خطأ HTTP: " + e.getMessage());
                });

            } finally {

                try {
                    if (socket != null) socket.close();
                } catch (Exception ignored) {}
            }

        }).start();
    }

    private EditText makeInput(String hint) {

        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(Color.GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setPadding(15, 10, 15, 10);
        input.setBackgroundColor(Color.rgb(35, 35, 35));

        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(-1, -2);

        params.setMargins(0, 7, 0, 7);
        input.setLayoutParams(params);

        return input;
    }

    private TextView makeText(String text) {

        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(gold);
        t.setTextSize(17);
        t.setPadding(0, 10, 0, 8);

        return t;
    }

    private Button makeButton(String text) {

        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.BLACK);
        b.setTextSize(15);
        b.setAllCaps(false);

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(gold);
        shape.setCornerRadius(18);
        b.setBackground(shape);

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, -2);

        p.setMargins(0, 8, 0, 8);
        b.setLayoutParams(p);

        return b;
    }

    private void addSpace() {

        View space = new View(this);

        box.addView(
            space,
            new LinearLayout.LayoutParams(1, 18)
        );
    }

    private void addLog(String message) {

        if (log != null) {
            log.append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()) + " " + message + "\n");
        }
    }
}
