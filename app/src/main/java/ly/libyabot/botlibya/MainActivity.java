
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
import android.content.SharedPreferences;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;

import java.net.InetSocketAddress;
import java.io.OutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import android.util.Base64;

public class MainActivity extends Activity {

    private LinearLayout box;
    private TextView status;
    private TextView log;

    private EditText username;
    private EditText password;
    private EditText room;
    private EditText welcome;

    private CheckBox autoWelcome;

    private final int gold = Color.rgb(218, 170, 55);
    private final int black = Color.rgb(10, 10, 10);

    private SharedPreferences prefs;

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

        Button websocket = makeButton("اختبار WebSocket");
        box.addView(websocket);
        websocket.setOnClickListener(v -> testWebSocket());

        Button disconnect = makeButton("إيقاف الاختبار");
        box.addView(disconnect);

        disconnect.setOnClickListener(v -> {
            status.setText("● غير متصل");
            status.setTextColor(Color.RED);
            addLog("تم إيقاف الاختبار.");
        });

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
        autoWelcome.setButtonTintList(
            ColorStateList.valueOf(gold)
        );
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

        status.setText("● جاري اختبار الخادم...");
        status.setTextColor(gold);

        addLog("بدء اختبار الاتصال بـ chatp.net:5335");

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

                    addLog("نجح الاتصال بالخادم.");
                    addLog("TLS: " + protocol);
                    addLog("Cipher: " + cipher);
                    addLog("هذا الاختبار لا يعني تسجيل الدخول أو دخول الغرفة.");
                });

            } catch (Exception e) {

                runOnUiThread(() -> {
                    status.setText("● فشل الاتصال");
                    status.setTextColor(Color.RED);
                    addLog("خطأ الاتصال: " + e.getMessage());
                });

            } finally {

                try {
                    if (socket != null) socket.close();
                } catch (Exception ignored) {}
            }

        }).start();
    }

    private void testWebSocket() {

        status.setText("● جاري اختبار WebSocket...");
        status.setTextColor(gold);

        addLog("بدء اختبار WebSocket على chatp.net:5333");
        addLog("اختبار قياسي دون بيانات حساب أو رسائل.");

        new Thread(() -> {

            SSLSocket socket = null;

            try {

                SSLSocketFactory factory =
                    (SSLSocketFactory) SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket(
                    "chatp.net",
                    5333
                );

                socket.setSoTimeout(10000);

                SSLParameters sslParameters =
                    socket.getSSLParameters();

                sslParameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(sslParameters);

                socket.startHandshake();

                byte[] randomKey = new byte[16];
                new SecureRandom().nextBytes(randomKey);

                String key = Base64.encodeToString(
                    randomKey,
                    Base64.NO_WRAP
                );

                String request =
                    "GET /server HTTP/1.1\r\n" +
                    "Host: chatp.net:5333\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: " + key + "\r\n" +
                    "Sec-WebSocket-Version: 13\r\n" +
                    "\r\n";

                OutputStream output = socket.getOutputStream();

                output.write(request.getBytes(StandardCharsets.UTF_8));
                output.flush();

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        socket.getInputStream(),
                        StandardCharsets.UTF_8
                    )
                );

                String response = reader.readLine();

                if (response == null) {
                    throw new Exception("لم تصل استجابة من الخادم.");
                }

                final String result = response;

                runOnUiThread(() -> {

                    addLog("استجابة WebSocket: " + result);

                    if (result.contains("101")) {
                        status.setText("● WebSocket: تم قبول الاتصال");
                        status.setTextColor(Color.GREEN);
                        addLog("الخادم قبل طلب Upgrade القياسي.");
                    } else {
                        status.setText("● استجابة WebSocket غير مقبولة");
                        status.setTextColor(Color.RED);
                        addLog("الطلب القياسي لم يُقبل بهذه الصيغة.");
                        addLog("هذا لا يثبت فشل WebSocket الخاص بالتطبيق الأصلي.");
                    }

                });

            } catch (Exception e) {

                runOnUiThread(() -> {
                    status.setText("● تعذر اختبار WebSocket");
                    status.setTextColor(Color.RED);
                    addLog("خطأ WebSocket: " + e.getMessage());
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
