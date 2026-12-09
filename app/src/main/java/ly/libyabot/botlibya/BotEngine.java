package ly.libyabot.botlibya;

import java.net.InetAddress;

public class BotEngine {

    public static String testHost(String hostname) {
        try {
            InetAddress address = InetAddress.getByName(hostname);

            return "تم الوصول إلى DNS بنجاح\n"
                    + "Server: " + hostname + "\n"
                    + "IP: " + address.getHostAddress();

        } catch (Exception e) {
            return "فشل اختبار الخادم: " + e.getMessage();
        }
    }
}