
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.res.ColorStateList;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;

import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.io.InputStream;

public class MainActivity extends Activity {

    private final int GOLD = Color.rgb(235, 190, 55);
    private final int BLACK = Color.rgb(10, 10, 10);
    private final int GREEN = Color.rgb(0, 220, 50);

    private TextView result;
    private Button testButton;

    private LinearLayout layout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BLACK);

        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(18, 25, 18, 25);

        scroll.addView(layout);
        setContentView(scroll);

        createHeader();
        createStatus();
        createRoomSection();
        createWelcomeSection();
        createLogSection();
        createConnectionSection();
        createFooter();
    }

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(18, 18, 18));
        bg.setCornerRadius(22);
        bg.setStroke(2, GOLD);
        return bg;
    }

    private TextView makeText(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private Button makeButton(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextColor(Color.BLACK);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setBackgroundTintList(ColorStateList.valueOf(GOLD));
        return b;
    }

    private void addPanel(View view) {
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(
                -1, -2
            );
        p.setMargins(0, 12, 0, 12);
        view.setBackground(panelBackground());
        view.setPadding(14, 15, 14, 15);
        layout.addView(view, p);
    }

    private void createHeader() {
        TextView title = makeText("👑 BOT-LIBYA", 32, GOLD);
        layout.addView(title);

        TextView sub = makeText(
            "Talkinchat Bot Manager",
            16,
            Color.WHITE
        );
        layout.addView(sub);

        TextView line = makeText(
            "━━━━━━━━━━━━━━━━━━━━",
            18,
            GOLD
        );
        layout.addView(line);
    }

    private void createStatus() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(makeText("حالة البوت", 21, Color.WHITE));

        TextView status = makeText(
            "● جاهز للاختبار",
            22,
            GREEN
        );
        box.addView(status);

        box.addView(makeText(
            "الخادم: chatp.net",
            15,
            Color.WHITE
        ));

        box.addView(makeText(
            "المنفذ: 5335",
            15,
            Color.WHITE
        ));

        addPanel(box);
    }

    private void createRoomSection() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(makeText(
            "إدارة الغرف",
            21,
            GOLD
        ));

        Spinner rooms = new Spinner(this);

        String[] roomNames = {
            "اختر الغرفة",
            "ليبيا"
        };

        ArrayAdapter<String> adapter =
            new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                roomNames
            );

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        );

        rooms.setAdapter(adapter);
        box.addView(rooms);

        Button enter = makeButton(
            "دخول الغرفة - قيد التطوير"
        );

        enter.setEnabled(false);
        box.addView(enter);

        TextView note = makeText(
            "سيتم تفعيل الدخول بعد استكمال واختبار آلية تسجيل الدخول.",
            13,
            Color.LTGRAY
        );

        box.addView(note);

        addPanel(box);
    }

    private void createWelcomeSection() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(makeText(
            "رسالة الترحيب",
            21,
            GOLD
        ));

        EditText message = new EditText(this);
        message.setText("أهلاً وسهلاً بك في غرفة ليبيا 🌹");
        message.setTextColor(Color.WHITE);
        message.setTextSize(17);
        message.setGravity(Gravity.CENTER);
        message.setSingleLine(false);

        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.rgb(30, 30, 30));
        inputBg.setCornerRadius(12);
        inputBg.setStroke(1, GOLD);
        message.setBackground(inputBg);

        box.addView(message);

        CheckBox welcome = new CheckBox(this);
        welcome.setText("الترحيب عند دخول عضو جديد");
        welcome.setTextColor(Color.WHITE);
        welcome.setButtonTintList(
            ColorStateList.valueOf(GOLD)
        );
        welcome.setChecked(true);

        box.addView(welcome);

        CheckBox repeat = new CheckBox(this);
        repeat.setText("منع تكرار الترحيب");
        repeat.setTextColor(Color.WHITE);
        repeat.setButtonTintList(
            ColorStateList.valueOf(GOLD)
        );
        repeat.setChecked(true);

        box.addView(repeat);

        addPanel(box);
    }

    private void createLogSection() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(makeText(
            "سجل النشاط",
            21,
            GOLD
        ));

        result = new TextView(this);
        result.setText(
            "BOT-LIBYA جاهز.\n" +
            "لم يتم تسجيل دخول إلى أي غرفة بعد."
        );
        result.setTextColor(Color.WHITE);
        result.setTextSize(14);
        result.setPadding(10, 15, 10, 15);
        result.setGravity(Gravity.RIGHT);

        box.addView(result);

        addPanel(box);
    }

    private void createConnectionSection() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(makeText(
            "اختبار اتصال الخادم",
            20,
            GOLD
        ));

        testButton = makeButton(
            "اختبار الاتصال الآمن"
        );

        box.addView(testButton);

        testButton.setOnClickListener(
            v -> monitorConnection()
        );

        addPanel(box);
    }

    private void createFooter() {
        TextView footer = makeText(
            "★ BOT-LIBYA ★\nإدارة البوتات وغرف الدردشة",
            17,
            GOLD
        );

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, -2);

        p.setMargins(0, 20, 0, 10);
        layout.addView(footer, p);
    }

    private void monitorConnection() {

        testButton.setEnabled(false);
        result.setText("جاري الاتصال بالخادم...");

        new Thread(() -> {

            SSLSocket socket = null;
            StringBuilder report = new StringBuilder();

            long receivedBytes = 0;
            boolean serverClosed = false;
            String error = null;

            try {
                InetAddress address =
                    InetAddress.getByName("chatp.net");

                SSLSocketFactory factory =
                    (SSLSocketFactory)
                    SSLSocketFactory.getDefault();

                socket = (SSLSocket)
                    factory.createSocket(address, 5335);

                socket.setSoTimeout(1000);

                SSLParameters parameters =
                    socket.getSSLParameters();

                parameters.setEndpointIdentificationAlgorithm(
                    "HTTPS"
                );

                socket.setSSLParameters(parameters);
                socket.startHandshake();

                report.append("نجح الاتصال الآمن\n");
                report.append("الخادم: chatp.net\n");

                report.append("IP: ")
                    .append(address.getHostAddress())
                    .append("\n");

                report.append("TLS: ")
                    .append(socket.getSession().getProtocol())
                    .append("\n");

                report.append("Cipher: ")
                    .append(socket.getSession().getCipherSuite())
                    .append("\n\n");

                report.append(
                    "بدأت مراقبة الاستقبال لمدة 30 ثانية...\n"
                );

                InputStream input = socket.getInputStream();
                byte[] buffer = new byte[4096];

                long start = System.currentTimeMillis();
                long nextReport = start + 5000;

                while (
                    System.currentTimeMillis() - start < 30000
                ) {

                    try {
                        int count = input.read(buffer);

                        if (count == -1) {
                            serverClosed = true;
                            report.append(
                                "\nأغلق الخادم الاتصال.\n"
                            );
                            break;
                        }

                        receivedBytes += count;

                    } catch (SocketTimeoutException timeout) {
                        // لا توجد بيانات خلال مهلة القراءة.
                    }

                    long now = System.currentTimeMillis();

                    if (now >= nextReport) {
                        long seconds = (now - start) / 1000;

                        report.append("الثانية ")
                            .append(seconds)
                            .append(": المستلم ")
                            .append(receivedBytes)
                            .append(" بايت\n");

                        nextReport = now + 5000;
                    }
                }

                report.append("\nانتهت المراقبة.\n");

                report.append(
                    "إجمالي البيانات المستقبلة: "
                ).append(receivedBytes).append(" بايت\n");

                if (receivedBytes == 0 && !serverClosed) {
                    report.append(
                        "لم تصل بيانات تطبيق خلال فترة الاختبار.\n"
                    );
                }

            } catch (Exception e) {
                error = e.toString();

            } finally {

                try {
                    if (socket != null) {
                        socket.close();
                    }
                } catch (Exception ignored) {}

                report.append(
                    "\nتم إغلاق الاتصال من التطبيق."
                );

                if (error != null) {
                    report.append("\nالخطأ: ")
                        .append(error);
                }

                final String finalReport = report.toString();

                runOnUiThread(() -> {
                    result.setText(finalReport);
                    testButton.setEnabled(true);
                });
            }

        }).start();
    }
}
