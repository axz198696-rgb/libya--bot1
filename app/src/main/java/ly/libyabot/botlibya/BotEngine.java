
package ly.libyabot.botlibya;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;
import java.net.InetSocketAddress;

public class BotEngine {

    private static boolean welcomeEnabled = true;

    private static String welcomeMessage =
            "أهلاً وسهلاً بك في الغرفة 🌹";

    public static String testTls(String hostname, int port) {
        SSLSocket socket = null;

        try {
            SSLSocketFactory factory =
                    (SSLSocketFactory) SSLSocketFactory.getDefault();

            socket = (SSLSocket) factory.createSocket();

            socket.connect(
                    new InetSocketAddress(hostname, port),
                    10000
            );

            socket.setSoTimeout(5000);

            SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);

            socket.startHandshake();

            return "نجح الاتصال الآمن\n\n"
                    + "الخادم: " + hostname + "\n"
                    + "المنفذ: " + port + "\n"
                    + "TLS: " + socket.getSession().getProtocol()
                    + "\nCipher: " + socket.getSession().getCipherSuite()
                    + "\n\nتسجيل الدخول: لم يُختبر"
                    + "\nدخول الغرف: لم يُنفذ بعد.";

        } catch (Exception e) {
            return "فشل الاتصال\n"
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

    public static void setWelcomeEnabled(boolean enabled) {
        welcomeEnabled = enabled;
    }

    public static boolean isWelcomeEnabled() {
        return welcomeEnabled;
    }

    public static void setWelcomeMessage(String message) {
        if (message != null && !message.trim().isEmpty()) {
            welcomeMessage = message;
        }
    }

    public static String getWelcomeMessage(String username) {
        if (!welcomeEnabled) {
            return null;
        }

        String name = username == null ? "صديقنا" : username;

        return welcomeMessage.replace("{name}", name);
    }

    public static String processCommand(String message) {
        if (message == null) {
            return "";
        }

        String command = message.trim();

        switch (command) {
            case "!help":
                return "أوامر LIBYA BOT:\n"
                        + "!help - المساعدة\n"
                        + "!welcome - اختبار الترحيب\n"
                        + "!status - حالة البوت";

            case "!welcome":
                return "أهلاً وسهلاً بك في LIBYA BOT 🌹";

            case "!status":
                return "LIBYA BOT يعمل. "
                        + "الترحيب: "
                        + (welcomeEnabled ? "مفعل" : "متوقف");

            default:
                return "";
        }
    }
}
