
package ly.libyabot.botlibya;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;
import java.net.InetAddress;

public class MainActivity extends Activity {

    private TextView result;
    private Button testButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 30, 24, 24);
        layout.setBackgroundColor(Color.rgb(12, 12, 12));

        TextView title = new TextView(this);
        title.setText("BOT-LIBYA");
        title.setTextColor(Color.rgb(220, 180, 60));
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("اختبار استقرار الاتصال لمدة 30 ثانية");
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(17);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        testButton = new Button(this);
        testButton.setText("بدء اختبار الاتصال");
        layout.addView(testButton);

        ScrollView scroll = new ScrollView(this);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(15);
        result.setPadding(8, 20, 8, 20);
        scroll.addView(result);

        layout.addView(scroll);
        setContentView(layout);

        testButton.setOnClickListener(v -> testConnection());
    }

    private void testConnection() {

        testButton.setEnabled(false);
        result.setText("جاري الاتصال بالخادم...\n");

        new Thread(() -> {

            SSLSocket socket = null;
            StringBuilder report = new StringBuilder();

            try {
                long start = System.currentTimeMillis();

                InetAddress address =
                    InetAddress.getByName("chatp.net");

                SSLSocketFactory factory =
                    (SSLSocketFactory) SSLSocketFactory.getDefault();

                socket = (SSLSocket) factory.createSocket(
                    address, 5335
                );

                socket.setSoTimeout(1000);

                SSLParameters parameters =
                    socket.getSSLParameters();

                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);

                socket.startHandshake();

                report.append("نجح الاتصال الآمن\n");
                report.append("الخادم: chatp.net\n");
                report.append("IP: ")
                    .append(address.getHostAddress()).append("\n");
                report.append("TLS: ")
                    .append(socket.getSession().getProtocol()).append("\n");
                report.append("Cipher: ")
                    .append(socket.getSession().getCipherSuite()).append("\n\n");

                report.append("بدأ اختبار الثلاثين ثانية...\n");

                long connectedAt = System.currentTimeMillis();

                for (int i = 1; i <= 30; i++) {

                    Thread.sleep(1000);

                    if (socket.isClosed() || !socket.isConnected()) {
                        report.append("انتهى الاتصال محلياً.\n");
                        break;
                    }

                    long elapsed =
                        (System.currentTimeMillis() - connectedAt) / 1000;

                    report.append("ثانية ")
                        .append(elapsed)
                        .append(": المقبس مفتوح محلياً\n");

                    final String current = report.toString();

                    runOnUiThread(() -> result.setText(current));
                }

                long total =
                    System.currentTimeMillis() - start;

                report.append("\nانتهت مدة الاختبار.\n");
                report.append("الوقت الإجمالي: ")
                    .append(total / 1000).append(" ثانية\n");

                report.append("ملاحظة: بقاء المقبس مفتوحاً محلياً لا يثبت وحده أن الخادم ما زال متصلاً.\n");

            } catch (Exception e) {

                report.append("\nحدث خطأ:\n");
                report.append(e.toString());

            } finally {

                try {
                    if (socket != null) {
                        socket.close();
                    }
                } catch (Exception ignored) {}

                report.append("\nتم إغلاق الاتصال.");

                final String finalReport = report.toString();

                runOnUiThread(() -> {
                    result.setText(finalReport);
                    testButton.setEnabled(true);
                });
            }

        }).start();
    }
}
