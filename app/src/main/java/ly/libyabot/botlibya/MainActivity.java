
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;

public class MainActivity extends Activity {

    private TextView result;
    private Button connect;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(25, 40, 25, 40);
        layout.setBackgroundColor(Color.rgb(8, 9, 12));

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextSize(32);
        title.setTextColor(Color.rgb(224, 180, 65));
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("لوحة إدارة البوتات والغرف");
        subtitle.setTextSize(18);
        subtitle.setTextColor(Color.WHITE);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        connect = new Button(this);
        connect.setText("اختبار اتصال chatp.net");
        layout.addView(connect);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(16);
        result.setGravity(Gravity.CENTER);
        result.setPadding(10, 25, 10, 10);
        layout.addView(result);

        connect.setOnClickListener(v -> {
            connect.setEnabled(false);
            result.setText("جارٍ اختبار اتصال الخادم...");

            new Thread(() -> {
                String message =
                    BotEngine.testConnection("chatp.net", 443);

                runOnUiThread(() -> {
                    result.setText(message);
                    connect.setEnabled(true);
                });
            }).start();
        });

        setContentView(layout);
    }
}
