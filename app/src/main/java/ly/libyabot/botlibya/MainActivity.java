package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Toast;

public class MainActivity extends Activity {

    TextView result;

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

        Button connect = new Button(this);
        connect.setText("اختبار الخادم chatp.net");
        layout.addView(connect);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(16);
        result.setGravity(Gravity.CENTER);
        layout.addView(result);

        connect.setOnClickListener(v -> {
            connect.setEnabled(false);
            result.setText("جارٍ اختبار الخادم...");

            new Thread(() -> {
                String message = BotEngine.testHost("chatp.net");

                runOnUiThread(() -> {
                    result.setText(message);
                    connect.setEnabled(true);
                });
            }).start();
        });

        setContentView(layout);
    }
}