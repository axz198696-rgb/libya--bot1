package ly.libyabot.botlibya;

import android.app.*;
import android.content.*;
import android.net.wifi.WifiManager;
import android.os.*;

/** Keeps the process (and the bot connection) alive in the background. */
public class BotService extends Service {
    private PowerManager.WakeLock lock;
    private WifiManager.WifiLock wifiLock;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("bot", "BOT-LIBYA", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "bot") : new Notification.Builder(this);
        startForeground(1, builder
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("BOT-LIBYA").setContentText("البوت يعمل")
                .setContentIntent(open).setOngoing(true).build());
        if (lock == null) {
            lock = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "botlibya:bot");
            lock.acquire();
        }
        if (wifiLock == null) {
            // Keeps Wi-Fi from sleeping while the screen is off (a common cause of silent disconnects).
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "botlibya:wifi");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (lock != null) lock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
