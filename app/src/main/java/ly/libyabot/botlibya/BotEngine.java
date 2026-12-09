package ly.libyabot.botlibya;

import javax.net.ssl.HttpsURLConnection;
import java.net.URL;

public class BotEngine {

    public static String testHttps(String host) {
        HttpsURLConnection connection = null;

        try {
            URL url = new URL("https://" + host);

            connection = (HttpsURLConnection)
                    url.openConnection();

            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestMethod("GET");

            int code = connection.getResponseCode();

            return "استجاب خادم HTTPS بنجاح\n"
                    + "Server: " + host + "\n"
                    + "HTTP: " + code;

        } catch (Exception e) {
            return "فشل اختبار HTTPS\n" + e.getMessage();

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}