
package ly.libyabot.botlibya;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.Intent;
import android.util.Log;

public class TalkinchatAccessibilityService
        extends AccessibilityService {

    public static final String ACTION_SCREEN_TEXT =
            "ly.libyabot.botlibya.SCREEN_TEXT";

    public static final String EXTRA_SCREEN_TEXT = "screen_text";

    private static final String TAG = "BOT-LIBYA";
    private static final String TALKINCHAT_PACKAGE = "net.chatp";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        CharSequence packageName = event.getPackageName();
        if (packageName == null ||
                !TALKINCHAT_PACKAGE.contentEquals(packageName)) {
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        StringBuilder screenText = new StringBuilder();
        readScreen(root, screenText);
        root.recycle();

        String result = screenText.toString().trim();
        if (!result.isEmpty()) {
            Intent intent = new Intent(ACTION_SCREEN_TEXT);
            intent.setPackage(getPackageName());
            intent.putExtra(EXTRA_SCREEN_TEXT, result);
            sendBroadcast(intent);
            Log.d(TAG, "Talkinchat screen text captured for local display");
        }
    }

    private void readScreen(AccessibilityNodeInfo node,
                            StringBuilder output) {
        if (node == null) return;

        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();

        if (text != null && text.length() > 0) {
            output.append(text).append("\n");
        }
        if (description != null && description.length() > 0) {
            output.append(description).append("\n");
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                readScreen(child, output);
                child.recycle();
            }
        }
    }

    @Override
    public void onInterrupt() {
        Log.d(TAG, "BOT-LIBYA service interrupted");
    }
}
