
package ly.libyabot.botlibya;

public class BotEngine {

    public static String processCommand(String message) {
        if (message == null) {
            return "";
        }

        String command = message.trim();

        switch (command) {
            case "!help":
                return "أوامر BOT-LIBYA:\n!help - المساعدة\n!status - حالة البوت";

            case "!status":
                return "BOT-LIBYA يعمل.";

            default:
                return "";
        }
    }
}
