
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.*;
import android.text.InputType;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.net.InetSocketAddress;

public class MainActivity extends Activity {

    private EditText server, port, account, password, room;
    private TextView status;
    private Button test;

    private final int gold = Color.rgb(224, 180, 65);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(25, 30, 25, 30);
        layout.setBackgroundColor(Color.rgb(8, 9, 12));

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextSize(34);
        title.setTextColor(gold);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("اتصال Talkinchat");
        subtitle.setTextSize(18);
        subtitle.setTextColor(Color.WHITE);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        server = addField(layout, "اسم الخادم", "chatp.net");
        port = addField(layout, "منفذ الاتصال", "5335");
        account = addField(layout, "اسم المعرّف", "");

        password = addField(layout, "كلمة المرور", "");
        password.setInputType(
            InputType.TYPE_CLASS_TEXT |
            InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        room = addField(layout, "اسم الغرفة", "ليبيا");

        test = new Button(this);
        test.setText("اختبار اتصال الخادم");
        layout.addView(test);

        Button login = new Button(this);
        login.setText("تسجيل الدخول");
        layout.addView(login);

        Button join = new Button(this);
        join.setText("دخول الغرفة");
        layout.addView(join);

        status = new TextView(this);
        status.setText("الحالة: غير متصل");
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setPadding(10, 25, 10, 25);
        layout.addView(status);

        TextView note = new TextView(this);
        note.setText(
            "اختبار الاتصال يفحص TLS فقط. " +
            "لا يتم إرسال بيانات الحساب أو كلمة المرور."
        );
        note.setTextColor(Color.YELLOW);
        note.setTextSize(13);
        layout.addView(note);

        test.setOnClickListener(v -> testConnection());

        login.setOnClickListener(v -> {
            status.setText(
                "لم يتم تسجيل الدخول بعد. " +
                "نحتاج بروتوكول المصادقة الرسمي."
            );
        });

        join.setOnClickListener(v -> {
            status.setText(
                "لم يتم دخول الغرفة بعد. " +
                "نحتاج بروتوكول Talkinchat."
            );
        });

        scroll.addView(layout);
        setContentView(scroll);
    }

    private void testConnection() {
        String host = server.getText().toString().trim();
        String portValue = port.getText().toString().trim();

        final int portNumber;

        try {
            portNumber = Integer.parseInt(portValue);
            if (host.isEmpty() || portNumber < 1 ||
                    portNumber > 65535) {
                status.setText("تحقق من الخادم والمنفذ");
                return;
            }
        } catch (Exception e) {
            status.setText("المنفذ غير صالح");
            return;
        }

        test.setEnabled(false);
        status.setText("جارٍ الاتصال بالخادم...");

        new Thread(() -> {
            SSLSocket socket = null;
            String message;

            try {
                SSLSocketFactory factory =
                    (SSLSocketFactory)
                    SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket();

                socket.connect(
                    new InetSocketAddress(host, portNumber),
                    10000
                );

                socket.setSoTimeout(5000);
                socket.startHandshake();

                message = "نجح اتصال TLS!\n"
                    + "الخادم: " + host
                    + "\nالمنفذ: " + portNumber
                    + "\nالإصدار: "
                    + socket.getSession().getProtocol()
                    + "\nلم يتم إرسال بيانات الحساب.";

            } catch (Exception e) {
                message = "فشل الاتصال:\n"
                    + e.getClass().getSimpleName()
                    + "\n" + e.getMessage();

            } finally {
                if (socket != null) {
                    try {
                        socket.close();
                    } catch (Exception ignored) {}
                }
            }

            final String result = message;

            runOnUiThread(() -> {
                status.setText(result);
                test.setEnabled(true);
            });
        }).start();
    }

    private EditText addField(
        LinearLayout parent,
        String label,
        String value
    ) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(gold);
        text.setTextSize(15);
        text.setPadding(0, 14, 0, 2);
        parent.addView(text);

        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(value);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(Color.GRAY);
        field.setHint(label);

        parent.addView(field,
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        );

        return field;
    }
}
