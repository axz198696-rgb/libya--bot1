
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

public class MainActivity extends Activity {

    private LinearLayout box;
    private TextView status;
    private TextView log;

    private EditText username;
    private EditText password;
    private EditText room;
    private EditText welcome;
    private EditText privateRecipient;
    private EditText privateMessage;

    private CheckBox autoWelcome;

    private final int gold = Color.rgb(218, 170, 55);
    private final int black = Color.rgb(10, 10, 10);

    private SharedPreferences prefs;
    private TalkinchatConnection talkinchatConnection;
    private final Handler reconnectHandler = new Handler(Looper.getMainLooper());
    private boolean autoReconnectEnabled = false;
    private int reconnectAttempt = 0;
    private Runnable reconnectRunnable;
    private final Runnable resetReconnectAttempts = () -> reconnectAttempt = 0;

    private long nextReconnectDelayMs() {
        long[] delays = {2000L, 4000L, 8000L, 16000L, 30000L};
        int index = Math.min(reconnectAttempt, delays.length - 1);
        reconnectAttempt++;
        return delays[index];
    }

    private void cancelReconnect() {
        if (reconnectRunnable != null) {
            reconnectHandler.removeCallbacks(reconnectRunnable);
            reconnectRunnable = null;
        }
        reconnectHandler.removeCallbacks(resetReconnectAttempts);
    }

    private void scheduleReconnect(String reason) {
        if (!autoReconnectEnabled || isFinishing() || isDestroyed()) return;
        cancelReconnect();
        long delay = nextReconnectDelayMs();
        addLog(reason);
        addLog("إعادة محاولة WebSocket بعد " + (delay / 1000) + " ث.");
        reconnectRunnable = () -> {
            reconnectRunnable = null;
            if (autoReconnectEnabled && talkinchatConnection != null
                    && !talkinchatConnection.isConnectingOrConnected()) {
                talkinchatConnection.connect();
            }
        };
        reconnectHandler.postDelayed(reconnectRunnable, delay);
    }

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

        prefs = getSharedPreferences("BOT_SETTINGS", MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(black);

        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(22, 28, 22, 25);

        scroll.addView(box);
        setContentView(scroll);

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

        box.addView(makeText("بيانات حساب البوت"));

        username = makeInput("معرّف البوت");
        username.setText(prefs.getString("username", ""));
        box.addView(username);

        password = makeInput("كلمة مرور البوت");
        password.setInputType(129);
        password.setText(prefs.getString("password", ""));
        box.addView(password);

        Button save = makeButton("حفظ بيانات الحساب");
        box.addView(save);
        save.setOnClickListener(v -> saveSettings());

        addSpace();

        box.addView(makeText("اسم الغرفة"));

        room = makeInput("اسم الغرفة");
        room.setText(prefs.getString("room", "ليبيا"));
        box.addView(room);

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
            autoReconnectEnabled = false;
            cancelReconnect();
            if (talkinchatConnection != null) {
                talkinchatConnection.disconnect();
            } else {
                status.setText("● غير متصل");
                status.setTextColor(Color.RED);
            }
            addLog("تم طلب قطع اتصال WebSocket.");
        });

        addSpace();

        box.addView(makeText("اختبار واجهة الرسائل الخاصة"));

        privateRecipient = makeInput("معرّف حساب تجريبي تملكه");
        box.addView(privateRecipient);

        privateMessage = makeInput("نص الرسالة الخاصة التجريبية");
        privateMessage.setSingleLine(false);
        privateMessage.setMinLines(2);
        box.addView(privateMessage);

        Button sendPrivateTest = makeButton("فحص بيانات الرسالة الخاصة");
        box.addView(sendPrivateTest);
        sendPrivateTest.setOnClickListener(v -> preparePrivateMessageTest());

        TextView privateNote = makeText(
            "تنبيه: هذه مرحلة واجهة فقط؛ لا يتم إرسال رسالة إلى Talkinchat حتى نثبت بروتوكول الإرسال."
        );
        privateNote.setTextSize(13);
        privateNote.setTextColor(Color.LTGRAY);
        box.addView(privateNote);

        addSpace();

        box.addView(makeText("إعدادات الترحيب"));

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
        autoWelcome.setEnabled(false);
        box.addView(autoWelcome);

        Button saveWelcome = makeButton("حفظ إعدادات الترحيب");
        box.addView(saveWelcome);

        saveWelcome.setOnClickListener(v -> {
            prefs.edit()
                .putString("welcome", welcome.getText().toString())
                .putBoolean("autoWelcome", autoWelcome.isChecked())
                .apply();

            addLog("تم حفظ إعدادات الترحيب محلياً.");
        });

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
    protected void onDestroy() {
        autoReconnectEnabled = false;
        cancelReconnect();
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

    private void preparePrivateMessageTest() {
        String recipient = privateRecipient.getText().toString().trim();
        String message = privateMessage.getText().toString().trim();

        if (recipient.isEmpty()) {
            privateRecipient.setError("أدخل معرّف حساب الاختبار");
            return;
        }

        if (message.isEmpty()) {
            privateMessage.setError("اكتب نص الرسالة");
            return;
        }

        addLog("تم فحص بيانات الرسالة الخاصة.");
        addLog("المستلم التجريبي: " + recipient);
        addLog("طول الرسالة: " + message.length() + " حرفاً.");
        addLog("لم تُرسل الرسالة: دالة Talkinchat الخاصة لم تُثبت بعد.");
        Toast.makeText(
            this,
            "تم تجهيز البيانات فقط، ولم تُرسل رسالة",
            Toast.LENGTH_LONG
        ).show();
    }

    private void saveSettings() {

        String user = username.getText().toString().trim();
        String pass = password.getText().toString();
        String selectedRoom = room.getText().toString().trim();

        prefs.edit()
            .putString("username", user)
            .putString("password", pass)
            .putString("room", selectedRoom)
            .apply();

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
        autoReconnectEnabled = true;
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
                            reconnectHandler.removeCallbacks(resetReconnectAttempts);
                            reconnectHandler.postDelayed(resetReconnectAttempts, 30000L);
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
                            scheduleReconnect("انقطع اتصال WebSocket.");
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            status.setText("● فشل اتصال WebSocket");
                            status.setTextColor(Color.RED);
                            addLog("خطأ الاتصال: " + message);
                            scheduleReconnect("تعذر اتصال WebSocket.");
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
            log.append(message + "\n");
        }
    }
}
