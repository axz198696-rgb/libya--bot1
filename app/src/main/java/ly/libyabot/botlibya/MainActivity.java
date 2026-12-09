
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.text.InputType;

public class MainActivity extends Activity {

    EditText server, port, account, token, room;
    TextView result;
    Button connect;

    int gold = Color.rgb(224, 180, 65);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(25, 30, 25, 30);
        layout.setBackgroundColor(Color.rgb(8, 9, 12));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextSize(32);
        title.setTextColor(gold);
        title.setGravity(Gravity.CENTER);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("إعداد اتصال Talkinchat");
        subtitle.setTextSize(18);
        subtitle.setTextColor(Color.WHITE);
        subtitle.setGravity(Gravity.CENTER);
        content.addView(subtitle);

        server = addField(content, "اسم الخادم", "chatp.net");
        port = addField(content, "منفذ الاتصال", "5335");

        account = addField(content, "اسم الحساب", "");
        token = addField(content, "رمز الدخول", "");
        token.setInputType(
            InputType.TYPE_CLASS_TEXT |
            InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        room = addField(content, "اسم الغرفة", "");

        TextView warning = new TextView(this);
        warning.setText(
            "تنبيه: الاختبار الحالي يفحص TLS فقط. " +
            "بيانات الحساب والرمز والغرفة لا يتم إرسالها."
        );
        warning.setTextColor(Color.YELLOW);
        warning.setTextSize(13);
        content.addView(warning);

        connect = new Button(this);
        connect.setText("اختبار الاتصال");
        content.addView(connect);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(15);
        result.setPadding(10, 25, 10, 20);
        result.setText("حالة الاتصال: غير متصل");
        content.addView(result);

        connect.setOnClickListener(v -> {

            String host = server.getText().toString().trim();
            String portText = port.getText().toString().trim();

            if (host.isEmpty() || portText.isEmpty()) {
                result.setText("أدخل اسم الخادم والمنفذ");
                return;
            }

            int portNumber;

            try {
                portNumber = Integer.parseInt(portText);

                if (portNumber < 1 || portNumber > 65535) {
                    result.setText("المنفذ غير صالح");
                    return;
                }

            } catch (Exception e) {
                result.setText("المنفذ يجب أن يكون رقماً");
                return;
            }

            connect.setEnabled(false);
            result.setText("جارٍ اختبار الاتصال...");

            new Thread(() -> {

                String response =
                    BotEngine.testTls(host, portNumber);

                runOnUiThread(() -> {
                    result.setText(response);
                    connect.setEnabled(true);
                });

            }).start();
        });

        scroll.addView(content);
        layout.addView(scroll);
        setContentView(layout);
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
        parent.addView(text);

        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(value);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(Color.GRAY);
        field.setHint(label);
        parent.addView(field);

        return field;
    }
}
