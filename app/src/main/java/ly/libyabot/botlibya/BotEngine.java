
package ly.libyabot.botlibya;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;
import java.io.InputStream;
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

            InputStream input = socket.getInputStream();

            byte[] data = new byte[128];

            int count = input.read(data);

            if (count == -1) {
                return "نجح TLS\nالخادم أغلق الاتصال دون إرسال بيانات.";
            }

            if (count == 0) {
                return "نجح TLS\nلم تصل بيانات.";
            }

            StringBuilder hex = new StringBuilder();

            for (int i = 0; i < count; i++) {
                hex.append(String.format("%02X ", data[i] & 0xFF));
            }

            return "نجح TLS\n"
                    + "الخادم أرسل بيانات تلقائية.\n"
                    + "عدد البايتات: " + count
                    + "\nالبيانات HEX:\n" + hex;

        } catch (java.net.SocketTimeoutException e) {
            return "نجح TLS\nلم يرسل الخادم بيانات تلقائية خلال 5 ثوانٍ.";

        } catch (Exception e) {
            return "خطأ: " + e.getClass().getSimpleName()
                    + "\n" + e.getMessage();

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
