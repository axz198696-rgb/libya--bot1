package ly.libyabot.botlibya;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Uploads an AI/search image through the same Talkinchat upload endpoint used by welcome cards. */
final class RoomImageUpload {
    private static final String UPLOAD_URL = "https://talkinchat.com/upload";
    private static final int MAX_UPLOAD_BYTES = 6 * 1024 * 1024;

    private RoomImageUpload() { }

    static String upload(byte[] bytes, String mimeType, String username, String room) throws Exception {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("حجم الصورة غير صالح");
        }
        String mime = mimeType == null ? "" : mimeType.toLowerCase(java.util.Locale.ROOT);
        final String extension;
        if ("image/jpeg".equals(mime)) extension = "jpg";
        else if ("image/png".equals(mime)) extension = "png";
        else if ("image/webp".equals(mime)) extension = "webp";
        else throw new IllegalArgumentException("نوع الصورة غير مدعوم");

        String boundary = "----BOTLIBYA" + UUID.randomUUID().toString().replace("-", "");
        HttpURLConnection connection = (HttpURLConnection) new URL(UPLOAD_URL).openConnection();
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
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"bot-image." + extension + "\"\r\n"
                        + "Content-Type: " + mime + "\r\n\r\n");
                out.write(bytes);
                writeAscii(out, "\r\n--" + boundary + "--\r\n");
                out.flush();
            }
            int status = connection.getResponseCode();
            InputStream response = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String body = readText(response, 8192).trim();
            if (status < 200 || status >= 300) {
                throw new java.io.IOException("فشل رفع الصورة: HTTP " + status);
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
        out.write(value.getBytes(StandardCharsets.UTF_8));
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
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
