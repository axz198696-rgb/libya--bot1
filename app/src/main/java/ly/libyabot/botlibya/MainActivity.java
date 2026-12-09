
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
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;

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

        testButton = new Button(this);
        testButton.setText("اختبار اتصال الخادم");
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
        result.setText("جاري فحص الاتصال...");

        new Thread(() -> {

            SSLSocket socket = null;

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

                StringBuilder info = new StringBuilder();

                info.append("نجح الاتصال بالخادم\n\n");
                info.append("الخادم: chatp.net\n");
                info.append("IP: ")
                    .append(address.getHostAddress()).append("\n");
                info.append("المنفذ: 5335\n");

                info.append("TLS: ")
                    .append(socket.getSession().getProtocol())
                    .append("\n");

                info.append("Cipher: ")
                    .append(socket.getSession().getCipherSuite())
                    .append("\n");

                // فحص ALPN مع معالجة null
                String alpn = socket.getApplicationProtocol();

                info.append("ALPN: ")
                    .append(alpn == null || alpn.isEmpty()
                        ? "غير معلن"
                        : alpn)
                    .append("\n");

                // فحص شهادة الخادم
                Certificate[] certificates =
                    socket.getSession().getPeerCertificates();

                if (certificates.length > 0 &&
                    certificates[0] instanceof X509Certificate) {

                    X509Certificate cert =
                        (X509Certificate) certificates[0];

                    info.append("\nالشهادة:\n");

                    info.append("الاسم: ")
                        .append(cert.getSubjectX500Principal())
                        .append("\n");

                    info.append("الجهة المصدرة: ")
                        .append(cert.getIssuerX500Principal())
                        .append("\n");

                    info.append("صالحة من: ")
                        .append(cert.getNotBefore())
                        .append("\n");

                    info.append("صالحة إلى: ")
                        .append(cert.getNotAfter())
                        .append("\n");
                }

                runOnUiThread(() ->
                    result.setText(info.toString())
                );

            } catch (Exception e) {

                runOnUiThread(() ->
                    result.setText(
                        "فشل الاتصال:\n" + e.toString()
                    )
                );

            } finally {

                try {
                    if (socket != null) {
                        socket.close();
                    }
                } catch (Exception ignored) {}

                runOnUiThread(() ->
                    testButton.setEnabled(true)
                );
            }

        }).start();
    }
}
