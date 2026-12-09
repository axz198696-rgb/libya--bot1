
package ly.libyabot.botlibya;

import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;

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

            String contentType =
                    connection.getContentType();

            BufferedReader reader =
                    new BufferedReader(
                        new InputStreamReader(
                            connection.getInputStream()
                        )
                    );

            StringBuilder response = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                response.append(line).append("\n");

                if (response.length() >= 1500) {
                    break;
                }
            }

            reader.close();

            return "HTTP: " + code
                    + "\nContent-Type: " + contentType
                    + "\n\nرد الخادم:\n"
                    + response.toString();

        } catch (Exception e) {
            return "خطأ: " + e.getMessage();

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
