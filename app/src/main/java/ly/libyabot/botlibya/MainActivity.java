
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.StrictMode;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.net.InetSocketAddress;

public class MainActivity extends Activity {

    private LinearLayout box;
    private TextView status;
    private TextView log;
    private static final String TALKINCHAT_PACKAGE = "net.chatp";

    private int gold = Color.rgb(218, 170, 55);
    private int black = Color.rgb(10, 10, 10);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        StrictMode.setThreadPolicy(
            new StrictMode.ThreadPolicy.Builder()
                .permitAll().build()
        );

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

        TextView subtitle = new TextView(this);
        subtitle.setText("مدير بوت Talkinchat");
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        box.addView(subtitle);

        addSpace();

        status = new TextView(this);
        status.setText("● جاهز");
        status.setTextColor(Color.GREEN);
        status.setTextSize(17);
        status.setGravity(Gravity.CENTER);
        box.addView(status);

        addSpace();

        TextView roomTitle = makeText("اختر الغرفة");
        box.addView(roomTitle);

        Spinner rooms = new Spinner(this);
        String[] roomNames = {"ليبيا"};
        ArrayAdapter<String> adapter =
            new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                roomNames);
        rooms.setAdapter(adapter);
        box.addView(rooms);

        addSpace();

        Button open = makeButton("فتح Talkinchat الرسمي");
        box.addView(open);

        open.setOnClickListener(v -> openTalkinchat());

        Button tls = makeButton("اختبار اتصال الخادم");
        box.addView(tls);

        tls.setOnClickListener(v -> testTLS());

        addSpace();

        TextView welcomeTitle = makeText("رسالة الترحيب");
        box.addView(welcomeTitle);

        EditText welcome = new EditText(this);
        welcome.setText("أهلاً وسهلاً بك في غرفة ليبيا 🌹");
        welcome.setTextColor(Color.WHITE);
        welcome.setHintTextColor(Color.GRAY);
        welcome.setHint("اكتب رسالة الترحيب");
        welcome.setBackgroundColor(Color.rgb(30, 30, 30));
        box.addView(welcome);

        addSpace();

        CheckBox auto = new CheckBox(this);
        auto.setText("تفعيل الترحيب التلقائي (قيد التطوير)");
        auto.setTextColor(Color.WHITE);
        auto.setButtonTintList(
            android.content.res.ColorStateList.valueOf(gold));
        auto.setEnabled(false);
        box.addView(auto);

        addSpace();

        TextView logTitle = makeText("سجل النشاط");
        box.addView(logTitle);

        log = new TextView(this);
        log.setTextColor(gold);
        log.setTextSize(14);
        log.setText("التطبيق جاهز.\n");
        box.addView(log);
    }

    private void openTalkinchat() {
        PackageManager pm = getPackageManager();

        Intent intent =
            pm.getLaunchIntentForPackage(TALKINCHAT_PACKAGE);

        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            status.setText("● تم طلب فتح Talkinchat");
            addLog("تم فتح تطبيق Talkinchat الرسمي.");
        } else {
            status.setText("● التطبيق غير موجود");
            addLog("لم يتم العثور على Talkinchat.");
            Toast.makeText(this,
                "تأكد أن Talkinchat مثبت",
                Toast.LENGTH_LONG).show();
        }
    }

    private void testTLS() {
        status.setText("● جاري اختبار الاتصال...");
        addLog("بدء اختبار TLS.");

        new Thread(() -> {
            SSLSocket socket = null;

            try {
                SSLSocketFactory factory =
                    (SSLSocketFactory)
                    SSLSocketFactory.getDefault();

                socket = (SSLSocket)
                    factory.createSocket();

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
                    addLog("TLS: " + protocol);
                    addLog("Cipher: " + cipher);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("● فشل الاتصال");
                    addLog("الخطأ: " + e.getMessage());
                });

            } finally {
                try {
                    if (socket != null) socket.close();
                } catch (Exception ignored) {}
            }
        }).start();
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
            new LinearLayout.LayoutParams(
                -1, -2);
        p.setMargins(0, 8, 0, 8);
        b.setLayoutParams(p);

        return b;
    }

    private void addSpace() {
        View space = new View(this);
        box.addView(space,
            new LinearLayout.LayoutParams(1, 18));
    }

    private void addLog(String message) {
        if (log != null) {
            log.append(message + "\n");
        }
    }
}
