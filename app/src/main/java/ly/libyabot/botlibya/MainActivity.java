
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
        subtitle.setText("اختبار استقرار اتصال الخادم");
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(17);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        testButton = new Button(this);
        testButton.setText("بدء اختبار إعادة الاتصال");
        layout.addView(testButton);

        ScrollView scroll = new ScrollView(this);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(15);
        result.setPadding(8, 20, 8, 20);
        scroll.addView(result);

        layout.addView(scroll);
        setContentView(layout);

        testButton.setOnClickListener(v -> testConnections());
    }

    private void testConnections() {

        testButton.setEnabled(false);
        result.setText("جاري بدء الاختبار...\n");

        new Thread(() -> {

            int success = 0;
            int failed = 0;
            StringBuilder report = new StringBuilder();

            for (int i = 1; i <= 5; i++) {

                SSLSocket socket = null;
                long start = System.currentTimeMillis();

                try {
                    InetAddress address =
                        InetAddress.getByName("chatp.net");

                    SSLSocketFactory factory =
                        (SSLSocketFactory) SSLSocketFactory.getDefault();

                    socket = (SSLSocket) factory.createSocket(
                        address, 5335
                    );

                    socket.setSoTimeout(10000);

                    SSLParameters parameters =
                        socket.getSSLParameters();

                    parameters.setEndpointIdentificationAlgorithm("HTTPS");
                    socket.setSSLParameters(parameters);

                    socket.startHandshake();

                    long duration =
                        System.currentTimeMillis() - start;

                    success++;

                    report.append("المحاولة ")
                        .append(i)
                        .append(": نجحت\n");

                    report.append("الوقت: ")
                        .append(duration)
                        .append(" ms\n");

                    report.append("TLS: ")
                        .append(socket.getSession().getProtocol())
                        .append("\n");

                    report.append("Cipher: ")
                        .append(socket.getSession().getCipherSuite())
                        .append("\n\n");

                } catch (Exception e) {

                    failed++;

                    report.append("المحاولة ")
                        .append(i)
                        .append(": فشلت\n");

                    report.append("السبب: ")
                        .append(e.toString())
                        .append("\n\n");

                } finally {

                    try {
                        if (socket != null) {
                            socket.close();
                        }
                    } catch (Exception ignored) {}
                }

                final String currentReport = report.toString();

                runOnUiThread(() ->
                    result.setText(currentReport)
                );

                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ignored) {}
            }

            report.append("==========\n");
            report.append("النتيجة النهائية\n");
            report.append("الاتصالات الناجحة: ")
                .append(success).append("\n");
            report.append("الاتصالات الفاشلة: ")
                .append(failed).append("\n");

            final String finalReport = report.toString();

            runOnUiThread(() -> {
                result.setText(finalReport);
                testButton.setEnabled(true);
            });

        }).start();
    }
}
