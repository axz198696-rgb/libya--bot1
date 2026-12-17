package ly.libyabot.botlibya;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Protocol Buffers fields recovered from the Talkinchat 6.1.5 client.
 * This class only encodes/decodes data; it does not authenticate or connect.
 */
public final class TalkinchatProtobuf {
    private TalkinchatProtobuf() {}

    /** Runtime values supplied by a verified official-client metadata source. */
    public static final class ClientMetadata {
        public final String sid;
        public final String sdk;
        public final String deviceId;
        public final String deviceModel;
        public final String language;

        public ClientMetadata(String sid, String sdk, String deviceId,
                              String deviceModel, String language) {
            this.sid = sid;
            this.sdk = sdk;
            this.deviceId = deviceId;
            this.deviceModel = deviceModel;
            this.language = language;
        }

        public boolean isComplete() {
            return nonEmpty(sid) && nonEmpty(sdk) && nonEmpty(deviceId)
                    && nonEmpty(deviceModel) && nonEmpty(language);
        }
    }

    public static final class AuthRequest {
        public String type;
        public String username;
        public String password;
        public String captchaCode;
        public String captchaUrl;
        public String sid;
        public String sdk;
        public String os;
        public String ver;
        public String clientVer;
        public String deviceId;
        public String deviceModel;
        public String language;
        public String method;

        /**
         * Builds the exact 14-field request shape seen in im.a().
         * sid/sdk/deviceId/deviceModel are deliberately injected, not guessed.
         */
        public static AuthRequest fromOfficialClient(
                String type, String username, String password,
                String captchaCode, String captchaUrl, String method,
                ClientMetadata metadata) {
            if (!"login".equals(type) && !"register".equals(type)) {
                throw new IllegalArgumentException("type must be login or register");
            }
            if (!"1".equals(method) && !"2".equals(method)) {
                throw new IllegalArgumentException("method must be 1 or 2");
            }
            if (metadata == null || !metadata.isComplete()) {
                throw new IllegalArgumentException(
                        "Verified sid/sdk/deviceId/deviceModel/language metadata is required");
            }

            AuthRequest request = new AuthRequest();
            request.type = type;
            request.username = username;
            request.password = password;
            request.captchaCode = captchaCode;
            request.captchaUrl = captchaUrl;
            request.sid = metadata.sid;
            request.sdk = metadata.sdk;
            request.os = "android-test";
            request.ver = "515";
            request.clientVer = "2";
            request.deviceId = metadata.deviceId;
            request.deviceModel = metadata.deviceModel;
            request.language = metadata.language;
            request.method = method;
            return request;
        }

        public byte[] encode() {
            Writer w = new Writer();
            w.string(1, type);
            w.string(2, username);
            w.string(3, password);
            w.string(4, captchaCode);
            w.string(5, captchaUrl);
            w.string(6, sid);
            w.string(7, sdk);
            w.string(8, os);
            w.string(9, ver);
            w.string(10, clientVer);
            w.string(11, deviceId);
            w.string(12, deviceModel);
            w.string(13, language);
            w.string(14, method);
            return w.toByteArray();
        }

        public boolean hasRequiredAuthSelectors() {
            return ("login".equals(type) || "register".equals(type))
                    && ("1".equals(method) || "2".equals(method));
        }

        public boolean hasRequiredClientMetadata() {
            return nonEmpty(sid) && nonEmpty(sdk) && nonEmpty(os)
                    && nonEmpty(ver) && nonEmpty(clientVer)
                    && nonEmpty(deviceId) && nonEmpty(deviceModel)
                    && nonEmpty(language);
        }
    }

    /** Generic decoded field; preserves the protobuf wire type. */
    public static final class Field {
        public final int number;
        public final int wireType;
        public final long varint;
        public final byte[] bytes;

        Field(int number, int wireType, long varint, byte[] bytes) {
            this.number = number;
            this.wireType = wireType;
            this.varint = varint;
            this.bytes = bytes;
        }

        public String asUtf8() {
            return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /** Parses protobuf wire types 0, 1, 2 and 5. Unknown field numbers are retained. */
    public static List<Field> decode(byte[] data) {
        if (data == null) throw new IllegalArgumentException("data is null");
        List<Field> fields = new ArrayList<>();
        int[] p = {0};
        while (p[0] < data.length) {
            long tag = readVarint(data, p);
            int number = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (number <= 0) throw new IllegalArgumentException("Invalid protobuf field number");
            if (wire == 0) {
                fields.add(new Field(number, wire, readVarint(data, p), null));
            } else if (wire == 1) {
                require(data, p[0], 8);
                byte[] b = copy(data, p[0], 8); p[0] += 8;
                fields.add(new Field(number, wire, 0, b));
            } else if (wire == 2) {
                long length = readVarint(data, p);
                if (length < 0 || length > Integer.MAX_VALUE)
                    throw new IllegalArgumentException("Invalid length");
                require(data, p[0], (int) length);
                byte[] b = copy(data, p[0], (int) length); p[0] += (int) length;
                fields.add(new Field(number, wire, 0, b));
            } else if (wire == 5) {
                require(data, p[0], 4);
                byte[] b = copy(data, p[0], 4); p[0] += 4;
                fields.add(new Field(number, wire, 0, b));
            } else {
                throw new IllegalArgumentException("Unsupported protobuf wire type: " + wire);
            }
        }
        return Collections.unmodifiableList(fields);
    }

    public static final class Writer {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        public Writer string(int field, String value) {
            if (value == null) return this;
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            tag(field, 2);
            varint(bytes.length);
            out.write(bytes, 0, bytes.length);
            return this;
        }

        public Writer int32(int field, int value) {
            tag(field, 0);
            varint(value);
            return this;
        }

        public Writer int64(int field, long value) {
            tag(field, 0);
            varint(value);
            return this;
        }

        public Writer bool(int field, boolean value) {
            tag(field, 0);
            varint(value ? 1 : 0);
            return this;
        }

        private void tag(int field, int wire) {
            if (field <= 0) throw new IllegalArgumentException("field must be positive");
            varint(((long) field << 3) | wire);
        }

        private void varint(long value) {
            while ((value & ~0x7FL) != 0) {
                out.write((int) ((value & 0x7F) | 0x80));
                value >>>= 7;
            }
            out.write((int) value);
        }

        public byte[] toByteArray() { return out.toByteArray(); }
    }

    private static boolean nonEmpty(String value) {
        return value != null && !value.isEmpty();
    }

    private static long readVarint(byte[] data, int[] p) {
        long result = 0;
        int shift = 0;
        while (shift < 64) {
            require(data, p[0], 1);
            int b = data[p[0]++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
        }
        throw new IllegalArgumentException("Malformed protobuf varint");
    }

    private static void require(byte[] data, int offset, int count) {
        if (offset < 0 || count < 0 || offset > data.length - count)
            throw new IllegalArgumentException("Truncated protobuf message");
    }

    private static byte[] copy(byte[] data, int offset, int count) {
        byte[] result = new byte[count];
        System.arraycopy(data, offset, result, 0, count);
        return result;
    }
}
