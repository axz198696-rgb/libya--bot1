
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.*;
import android.text.InputType;

public class MainActivity extends Activity {

    private EditText server, port, account, password, room;
    private TextView status;

    private final int gold = Color.rgb(224, 180, 65);
    private final int bg = Color.rgb(8, 9, 12);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(25, 30, 25, 30);
        layout.setBackgroundColor(bg);

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextSize(34);
        title.setTextColor(gold);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("تسجيل الدخول إلى Talkinchat");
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
            "نسخة تجريبية: لا يتم إرسال المعرّف أو كلمة المرور. " +
            "تسجيل الدخول ودخول الغرف يحتاجان بروتوكول مصادقة موثق."
        );
        note.setTextColor(Color.YELLOW);
        note.setTextSize(13);
        layout.addView(note);

        login.setOnClickListener(v -> {
            if (account.getText().toString().trim().isEmpty()
                    || password.getText().length() == 0) {
                status.setText("أدخل اسم المعرّف وكلمة المرور");
                return;
            }

            status.setText(
                "تم استلام البيانات محلياً.\n" +
                "لم يتم إرسالها إلى الخادم."
            );
        });

        join.setOnClickListener(v -> {
            if (room.getText().toString().trim().isEmpty()) {
                status.setText("أدخل اسم الغرفة");
                return;
            }

            status.setText(
                "الغرفة المطلوبة: " +
                room.getText().toString().trim() +
                "\nلم يتم الاتصال بالغرفة بعد."
            );
        });

        scroll.addView(layout);
        setContentView(scroll);
    }

    private EditText addField(
            LinearLayout parent,
            String label,
            String value) {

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
