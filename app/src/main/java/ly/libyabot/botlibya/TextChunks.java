package ly.libyabot.botlibya;

import java.util.ArrayList;
import java.util.List;

/** Splits long text so that no single frame sent to the server is long enough to make it drop the connection. */
final class TextChunks {
    /** Longest text (UTF-16 units) allowed in one outgoing message. */
    static final int MAX = 250;

    private TextChunks() { }

    static List<String> split(String text, int max) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String rest = text.trim();
        while (rest.length() > max) {
            int cut = Math.max(rest.lastIndexOf('\n', max), rest.lastIndexOf(' ', max));
            if (cut < max / 2) cut = max;
            // Never split a UTF-16 surrogate pair (emoji).
            if (cut < rest.length() && Character.isHighSurrogate(rest.charAt(cut - 1))
                    && Character.isLowSurrogate(rest.charAt(cut))) {
                cut--;
            }
            String part = rest.substring(0, cut).trim();
            if (!part.isEmpty()) out.add(part);
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }
}
