package ly.libyabot.botlibya.core;

/**
 * Pure Java command parsing. It does not send messages by itself.
 */
public final class BotCommandProcessor {

    private BotCommandProcessor() {
    }

    public static String process(String message) {
        if (message == null) {
            return "";
        }

        String command = message.trim();

        switch (command) {
            case "!help":
                return "أوامر BOT-LIBYA:\n"
                        + "!help - عرض المساعدة\n"
                        + "!status - عرض حالة المحرك";
            case "!status":
                return "محرك BOT-LIBYA جاهز؛ اتصال Talkinchat وتسجيل الدخول لم يُفعّلا بعد.";
            default:
                return "";
        }
    }
}
