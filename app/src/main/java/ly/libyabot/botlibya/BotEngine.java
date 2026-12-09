
package ly.libyabot.botlibya;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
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

            socket.setSoTimeout(10000);

            SSLParameters parameters =
                    socket.getSSLParameters();

            parameters.setEndpointIdentificationAlgorithm("HTTPS");

            socket.setSSLParameters(parameters);

            socket.startHandshake();

            SSLSession session = socket.getSession();

            return "نجح اتصال TLS\n"
                    + "Server: " + hostname
                    + "\nPort: " + port
                    + "\nProtocol: " + session.getProtocol()
                    + "\nCipher: " + session.getCipherSuite();

        } catch (Exception e) {

            return "فشل اتصال TLS\n"
                    + e.getClass().getSimpleName()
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
