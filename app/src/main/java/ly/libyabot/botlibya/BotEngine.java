package ly.libyabot.botlibya;

import java.net.Socket;
import java.net.InetSocketAddress;

public class BotEngine {

    public static String testConnection(String hostname, int port) {
        try {
            Socket socket = new Socket();

            socket.connect(
                new InetSocketAddress(hostname, port),
                5000
            );

            socket.close();

            return "نجح اتصال TCP\n"
                    + "Server: " + hostname
                    + "\nPort: " + port;

        } catch (Exception e) {
            return "فشل اتصال TCP\n" + e.getMessage();
        }
    }
}