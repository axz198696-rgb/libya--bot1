package ly.libyabot.botlibya;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Transport for the official client's auth_new HTTP endpoint.
 * Execute on a worker thread. This does not establish the later room socket.
 */
public final class TalkinchatAuthApi {
    private static final String AUTH_URL = "https://chatp.net/api?auth_new";
    private static final MediaType PROTOBUF =
            MediaType.parse("application/octet-stream");

    private final OkHttpClient client;

    public TalkinchatAuthApi() {
        client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    public AuthResult authenticate(TalkinchatProtobuf.AuthRequest auth)
            throws IOException {
        if (auth == null) throw new IllegalArgumentException("AuthRequest is required");
        if (!auth.hasRequiredAuthSelectors()) {
            throw new IllegalArgumentException(
                    "Only verified type=login/register and method=1/2 are accepted");
        }
        if (!auth.hasRequiredClientMetadata()) {
            throw new IllegalArgumentException(
                    "Complete verified sid/sdk/device/client metadata is required");
        }
        if (auth.username == null || auth.username.isEmpty()
                || auth.password == null || auth.password.isEmpty()) {
            throw new IllegalArgumentException("Username and password are required");
        }

        byte[] payload = auth.encode();
        RequestBody body = RequestBody.create(payload, PROTOBUF);
        Request request = new Request.Builder()
                .url(AUTH_URL)
                .post(body)
                .header("Accept", "application/octet-stream")
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (response.body() == null) {
                throw new IOException("auth_new returned an empty HTTP body");
            }
            byte[] responseBytes = response.body().bytes();
            if (!response.isSuccessful()) {
                throw new IOException("auth_new HTTP status: " + response.code());
            }
            if (responseBytes.length == 0) {
                throw new IOException("auth_new returned an empty protobuf response");
            }
            return AuthResult.parse(responseBytes);
        }
    }

    public static final class AuthResult {
        public String result;
        public String userId;
        public String photoUrl;
        public String photoVersion;
        public String id;
        public String message;
        public String server;
        public String method;
        public Boolean enablePing;
        public Boolean enableRoomAck;

        static AuthResult parse(byte[] bytes) {
            List<TalkinchatProtobuf.Field> fields =
                    TalkinchatProtobuf.decode(bytes);
            AuthResult result = new AuthResult();

            for (TalkinchatProtobuf.Field field : fields) {
                switch (field.number) {
                    case 1: result.result = stringValue(field); break;
                    case 2: result.userId = stringValue(field); break;
                    case 3: result.photoUrl = stringValue(field); break;
                    case 4: result.photoVersion = stringValue(field); break;
                    case 5: result.id = stringValue(field); break;
                    case 6: result.message = stringValue(field); break;
                    case 7: result.server = stringValue(field); break;
                    case 8: result.method = stringValue(field); break;
                    case 9: result.enablePing = boolValue(field); break;
                    case 10: result.enableRoomAck = boolValue(field); break;
                    default: break;
                }
            }
            return result;
        }

        private static String stringValue(TalkinchatProtobuf.Field field) {
            return field.wireType == 2 ? field.asUtf8() : null;
        }

        private static Boolean boolValue(TalkinchatProtobuf.Field field) {
            return field.wireType == 0 ? field.varint != 0 : null;
        }

        /** The official coroutine treats result == "ok" as auth success. */
        public boolean isSuccessfulLogin() {
            return "ok".equals(result) && userId != null && !userId.isEmpty();
        }

        /** Convert only verified successful response data into a local session record. */
        public TalkinchatSession toSession() {
            if (!isSuccessfulLogin()) return null;
            return new TalkinchatSession(
                    userId, server, method, photoUrl, photoVersion, id,
                    enablePing, enableRoomAck);
        }

        public boolean hasServerResponse() {
            return result != null || message != null || server != null
                    || userId != null || id != null;
        }
    }
}
