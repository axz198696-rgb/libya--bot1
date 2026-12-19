package ly.libyabot.botlibya;

import java.io.IOException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Creates one Talkinchat account with the same request the official app sends for "register". */
final class AccountRegistrar {
    private static final String AUTH_URL = "https://chatp.net/api?auth_new";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build();

    static final class Result {
        final boolean ok;
        final String result, message, userId, captchaId;

        Result(Proto r) {
            result = r.text(1);
            ok = "ok".equals(result);
            userId = r.text(2);
            captchaId = r.text(5);
            message = r.text(6);
        }
    }

    private AccountRegistrar() { }

    /** One request, one account. Call off the UI thread. */
    static Result register(String username, String password, String deviceId) throws IOException {
        byte[] body = new Proto().put(1, "register").put(2, username).put(3, password).put(4, "").put(5, "")
                .put(6, UUID.randomUUID().toString()).put(7, TalkinClient.SDK).put(8, "android-test")
                .put(9, TalkinClient.VERSION).put(10, "2").put(11, deviceId).put(12, TalkinClient.MODEL)
                .put(13, Locale.getDefault().getLanguage()).put(14, "1").bytes();
        Request request = new Request.Builder().url(AUTH_URL)
                .post(RequestBody.create(MediaType.get("application/octet-stream"), body)).build();
        try (Response response = HTTP.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            return new Result(Proto.parse(response.body().bytes()));
        } catch (IllegalArgumentException e) {
            throw new IOException("رد غير مفهوم من الخادم");
        }
    }
}
