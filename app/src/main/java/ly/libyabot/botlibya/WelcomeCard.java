package ly.libyabot.botlibya;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.HttpURLConnection;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * Builds a single black-and-gold welcome image and uploads it to Talkinchat.
 * Call from a background executor: avatar download and upload are blocking I/O.
 */
final class WelcomeCard {
    private static final String UPLOAD_URL = "https://talkinchat.com/upload";
    private static final int MAX_AVATAR_BYTES = 4 * 1024 * 1024;
    private static final int MAX_UPLOAD_BYTES = 6 * 1024 * 1024;
    private static final int WIDTH = 1200;
    private static final int HEIGHT = 700;
    private static final int GOLD = Color.rgb(235, 190, 74);
    private static final int LIGHT_GOLD = Color.rgb(255, 224, 143);

    private WelcomeCard() { }

    /** Returns the uploaded public image URL, or throws when creation/upload fails. */
    static String createAndUpload(Context context, String username, String room, String avatarUrl) throws Exception {
        Bitmap avatar = loadAvatar(avatarUrl);
        Bitmap card = null;
        File file = null;
        try {
            card = drawCard(username, room, avatar);
            file = new File(context.getCacheDir(), "welcome-" + UUID.randomUUID() + ".png");
            try (FileOutputStream out = new FileOutputStream(file)) {
                if (!card.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new IllegalStateException("تعذر إنشاء صورة الترحيب");
                }
                out.flush();
            }
            if (file.length() <= 0 || file.length() > MAX_UPLOAD_BYTES) {
                throw new IllegalStateException("حجم بطاقة الترحيب غير صالح");
            }
            return upload(file, username, room);
        } finally {
            if (avatar != null && !avatar.isRecycled()) avatar.recycle();
            if (card != null && !card.isRecycled()) card.recycle();
            if (file != null && file.exists()) file.delete();
        }
    }

    private static Bitmap loadAvatar(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        HttpURLConnection connection = null;
        try {
            URL url = new URL(value.trim());
            if (!"https".equalsIgnoreCase(url.getProtocol())) return null;
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "image/*");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) return null;
            String type = connection.getContentType();
            if (type == null || !type.toLowerCase(java.util.Locale.ROOT).startsWith("image/")) return null;
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int total = 0, count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_AVATAR_BYTES) return null;
                    bytes.write(buffer, 0, count);
                }
                byte[] data = bytes.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                        || bounds.outWidth > 10000 || bounds.outHeight > 10000) return null;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = Math.max(1, Math.max(bounds.outWidth, bounds.outHeight) / 700);
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static Bitmap drawCard(String name, String room, Bitmap avatar) {
        Bitmap image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        p.setShader(new LinearGradient(0, 0, WIDTH, HEIGHT,
                new int[]{Color.rgb(8, 9, 13), Color.rgb(24, 20, 12), Color.rgb(7, 8, 11)},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, HEIGHT, p);
        p.setShader(null);

        RectF outer = new RectF(18, 18, WIDTH - 18, HEIGHT - 18);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setColor(GOLD);
        canvas.drawRoundRect(outer, 38, 38, p);
        p.setStrokeWidth(2);
        p.setColor(LIGHT_GOLD);
        canvas.drawRoundRect(new RectF(31, 31, WIDTH - 31, HEIGHT - 31), 30, 30, p);
        p.setStyle(Paint.Style.FILL);

        // Gold ornaments and a subtle divider.
        p.setColor(GOLD);
        canvas.drawCircle(75, 78, 7, p);
        canvas.drawCircle(WIDTH - 75, 78, 7, p);
        canvas.drawCircle(75, HEIGHT - 78, 7, p);
        canvas.drawCircle(WIDTH - 75, HEIGHT - 78, 7, p);
        p.setStrokeWidth(2);
        canvas.drawLine(570, 145, 570, 555, p);

        // Circular member avatar with a gold ring.
        float cx = 300, cy = 350, radius = 195;
        p.setColor(GOLD);
        canvas.drawCircle(cx, cy, radius + 12, p);
        p.setColor(Color.rgb(12, 12, 14));
        canvas.drawCircle(cx, cy, radius + 5, p);
        if (avatar != null && !avatar.isRecycled()) {
            Rect src = centerCrop(avatar.getWidth(), avatar.getHeight(), 300, 300);
            RectF dst = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
            Path clip = new Path();
            clip.addCircle(cx, cy, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            canvas.drawBitmap(avatar, src, dst, p);
            canvas.restore();
        } else {
            p.setColor(Color.rgb(45, 38, 22));
            canvas.drawCircle(cx, cy, radius, p);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(175);
            p.setColor(LIGHT_GOLD);
            String initial = (name == null || name.trim().isEmpty()) ? "?" : name.trim().substring(0, 1);
            canvas.drawText(initial, cx, cy + 60, p);
        }

        p.setTextAlign(Paint.Align.RIGHT);
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setColor(LIGHT_GOLD);
        p.setTextSize(38);
        canvas.drawText("أهلاً وسهلاً بك", 1100, 245, p);

        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setColor(Color.WHITE);
        p.setTextSize(68);
        drawFitted(canvas, p, safeName(name), 1100, 365, 490, 42);

        p.setColor(GOLD);
        p.setTextSize(60);
        canvas.drawText("نورت الغرفة", 1100, 485, p);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(56);
        canvas.drawText("🌹", 650, 485, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(LIGHT_GOLD);
        p.setTextSize(34);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        drawFitted(canvas, p, "الغرفة: " + safeRoom(room), WIDTH / 2f, 625, 980, 24);
        return image;
    }

    private static String safeRoom(String room) {
        if (room == null || room.trim().isEmpty()) return "الغرفة";
        String s = room.trim();
        return s.length() > 48 ? s.substring(0, 47) + "…" : s;
    }

    private static String safeName(String name) {
        if (name == null || name.trim().isEmpty()) return "عضو جديد";
        String s = name.trim();
        return s.length() > 36 ? s.substring(0, 35) + "…" : s;
    }

    private static void drawFitted(Canvas canvas, Paint paint, String text,
                                   float x, float y, float maxWidth, float minSize) {
        float original = paint.getTextSize();
        while (paint.measureText(text) > maxWidth && paint.getTextSize() > minSize) {
            paint.setTextSize(paint.getTextSize() - 2);
        }
        canvas.drawText(text, x, y, paint);
        paint.setTextSize(original);
    }

    private static Rect centerCrop(int width, int height, int targetW, int targetH) {
        float scale = Math.max((float) targetW / width, (float) targetH / height);
        int cropW = Math.max(1, Math.round(targetW / scale));
        int cropH = Math.max(1, Math.round(targetH / scale));
        int left = Math.max(0, (width - cropW) / 2);
        int top = Math.max(0, (height - cropH) / 2);
        return new Rect(left, top, Math.min(width, left + cropW), Math.min(height, top + cropH));
    }

    private static String upload(File file, String username, String room) throws Exception {
        String boundary = "----BOTLIBYA" + UUID.randomUUID().toString().replace("-", "");
        URL url = new URL(UPLOAD_URL);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setRequestProperty("Accept", "*/*");
            connection.setChunkedStreamingMode(8192);
            try (OutputStream out = connection.getOutputStream()) {
                writeField(out, boundary, "jid", username);
                writeField(out, boundary, "is_private", "no");
                writeField(out, boundary, "room", room);
                writeField(out, boundary, "device_id", UUID.randomUUID().toString());
                writeAscii(out, "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"welcome.png\"\r\n"
                        + "Content-Type: image/png\r\n\r\n");
                try (InputStream in = new java.io.FileInputStream(file)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                }
                writeAscii(out, "\r\n--" + boundary + "--\r\n");
                out.flush();
            }
            int status = connection.getResponseCode();
            InputStream response = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String body = readText(response, 8192).trim();
            if (status < 200 || status >= 300) {
                throw new java.io.IOException("فشل رفع بطاقة الترحيب: HTTP " + status);
            }
            if (!(body.startsWith("https://") || body.startsWith("http://"))) {
                throw new java.io.IOException("استجابة رفع الصورة ليست رابطاً صالحاً");
            }
            return body;
        } finally {
            connection.disconnect();
        }
    }

    private static void writeField(OutputStream out, String boundary, String key, String value)
            throws java.io.IOException {
        writeAscii(out, "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + key + "\"\r\n\r\n"
                + (value == null ? "" : value) + "\r\n");
    }

    private static void writeAscii(OutputStream out, String value) throws java.io.IOException {
        out.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String readText(InputStream in, int limit) throws java.io.IOException {
        if (in == null) return "";
        try (InputStream input = in; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int total = 0, count;
            while ((count = input.read(buffer)) != -1 && total < limit) {
                int keep = Math.min(count, limit - total);
                bytes.write(buffer, 0, keep);
                total += keep;
            }
            return new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
