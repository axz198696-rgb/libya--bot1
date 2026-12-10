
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
import android.content.Context;
import android.content.SharedPreferences;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.net.InetSocketAddress;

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
        password.setInputType(
            129
        );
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

        Button connect = makeButton("اختبار اتصال الخادم");
        box.addView(connect);

        connect.setOnClickListener(v -> testTLS());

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
                    (SSLSocketFactory)
                    SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket();

                socket.connect(
                    new InetSocketAddress("chatp.net", 5335),
                    10000
                );

                socket.setSoTimeout(5000);
                socket.startHandshake();

                String protocol =
                    socket.getSession().getProtocol();

                String cipher =
                    socket.getSession().getCipherSuite();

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
