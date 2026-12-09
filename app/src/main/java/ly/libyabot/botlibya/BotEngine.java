
package ly.libyabot.botlibya;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;
import java.net.InetSocketAddress;

public class BotEngine {

    public static String testTls(String hostname, int port) {

        SSLSocket socket = null;

        try {
            SSLSocketFactory factory =
                    (SSLSocketFactory)
                    SSLSocketFactory.getDefault();

            socket = (SSLSocket) factory.createSocket();

            socket.connect(
                    new InetSocketAddress(hostname, port),
                    10000
            );

            socket.setSoTimeout(5000);

            SSLParameters parameters =
                    socket.getSSLParameters();

            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);

            socket.startHandshake();

            String protocol =
                    socket.getSession().getProtocol();

            String cipher =
                    socket.getSession().getCipherSuite();

            return "نجح الاتصال الآمن\n\n"
                    + "الخادم: " + hostname + "\n"
                    + "المنفذ: " + port + "\n"
                    + "TLS: " + protocol + "\n"
                    + "Cipher: " + cipher + "\n\n"
                    + "حالة الاتصال: ناجح\n"
                    + "تسجيل الدخول: لم يُختبر\n"
                    + "دخول الغرف: لم يُنفذ بعد.";

        } catch (Exception e) {

            return "فشل الاتصال\n"
                    + "الخطأ: "
                    + e.getClass().getSimpleName()
                    + "\n"
                    + e.getMessage();

        } finally {

            if (socket != null) {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
