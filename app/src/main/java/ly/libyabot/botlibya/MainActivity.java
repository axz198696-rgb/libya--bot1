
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
import java.net.SocketTimeoutException;
import java.io.InputStream;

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
        subtitle.setText("مراقبة استقبال البيانات لمدة 30 ثانية");
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        layout.addView(subtitle);

        testButton = new Button(this);
        testButton.setText("بدء مراقبة الاستقبال");
        layout.addView(testButton);

        ScrollView scroll = new ScrollView(this);

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(15);
        result.setPadding(8, 20, 8, 20);
        scroll.addView(result);

        layout.addView(scroll);
        setContentView(layout);

        testButton.setOnClickListener(v -> monitorConnection());
    }

    private void monitorConnection() {

        testButton.setEnabled(false);
        result.setText("جاري الاتصال بالخادم...\n");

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
                    .append(socket.getSession().getProtocol())
                    .append("\n");

                report.append("Cipher: ")
                    .append(socket.getSession().getCipherSuite())
                    .append("\n\n");

                report.append("بدأت مراقبة الاستقبال...\n");

                InputStream input = socket.getInputStream();
                byte[] buffer = new byte[4096];

                long start = System.currentTimeMillis();
                long nextReport = start + 5000;

                while (System.currentTimeMillis() - start < 30000) {

                    try {
                        int count = input.read(buffer);

                        if (count == -1) {
                            serverClosed = true;
                            report.append("\nأغلق الخادم الاتصال.\n");
                            break;
                        }

                        receivedBytes += count;

                    } catch (SocketTimeoutException timeout) {
                        // انتهت مهلة القراءة دون وصول بيانات.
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

                        final String current = report.toString();

                        runOnUiThread(() ->
                            result.setText(current)
                        );
                    }
                }

                report.append("\nانتهت المراقبة.\n");

                if (serverClosed) {
                    report.append("حالة الخادم: أغلق الاتصال.\n");
                } else {
                    report.append("حالة المقبس: انتهت مدة الاختبار.\n");
                }

                report.append("إجمالي البيانات المستقبلة: ")
                    .append(receivedBytes)
                    .append(" بايت\n");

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

                report.append("\nتم إغلاق الاتصال من التطبيق.");

                if (error != null) {
                    report.append("\nالخطأ: ").append(error);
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
