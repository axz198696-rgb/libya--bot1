
package ly.libyabot.botlibya;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;

public class TalkinchatAccessibilityService
        extends AccessibilityService {

    public static final String ACTION_SCREEN_TEXT =
            "ly.libyabot.botlibya.SCREEN_TEXT";

    public static final String EXTRA_SCREEN_TEXT = "screen_text";
    public static final String ACTION_FILL_COMPOSER =
            "ly.libyabot.botlibya.FILL_COMPOSER";
    public static final String EXTRA_MESSAGE = "message";

    private BroadcastReceiver commandReceiver;

    private static final String TAG = "BOT-LIBYA";
    private static final String TALKINCHAT_PACKAGE = "net.chatp";

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        commandReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null ||
                        !ACTION_FILL_COMPOSER.equals(intent.getAction())) return;
                String message = intent.getStringExtra(EXTRA_MESSAGE);
                if (message == null || message.trim().isEmpty()) return;
                fillComposer(message);
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_FILL_COMPOSER);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(commandReceiver, filter);
        }
        Log.d(TAG, "BOT-LIBYA command receiver ready");
    }

    private void fillComposer(String message) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            sendStatus("لم أجد شاشة Talkinchat مفتوحة.");
            return;
        }
        AccessibilityNodeInfo field = findEditable(root);
        if (field == null) {
            root.recycle();
            sendStatus("لم أجد خانة كتابة قابلة للتحرير في الشاشة الحالية.");
            return;
        }
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                message);
        boolean success = field.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        field.recycle();
        root.recycle();
        sendStatus(success
                ? "تم تجهيز الرسالة في خانة الكتابة. اضغط إرسال يدوياً بعد مراجعتها."
                : "تعذر وضع النص في خانة الكتابة.");
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isEnabled()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo found = findEditable(child);
                child.recycle();
                if (found != null) return found;
            }
        }
        return null;
    }

    private void sendStatus(String message) {
        Intent result = new Intent(ACTION_SCREEN_TEXT);
        result.setPackage(getPackageName());
        result.putExtra(EXTRA_SCREEN_TEXT, message);
        sendBroadcast(result);
    }

    @Override
    public void onDestroy() {
        if (commandReceiver != null) {
            try { unregisterReceiver(commandReceiver); }
            catch (IllegalArgumentException ignored) {}
            commandReceiver = null;
        }
        super.onDestroy();
    }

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
