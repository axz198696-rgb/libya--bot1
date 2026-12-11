package ly.libyabot.botlibya.core;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minimal RFC 6455 secure WebSocket transport for Android API 23+.
 *
 * This implements only the WebSocket transport layer. It does not implement
 * Talkinchat authentication, room commands, CAPTCHA, or application messages.
 */
public final class Rfc6455WebSocketTransport implements BotTransport {

    private static final int MAX_FRAME_BYTES = 1024 * 1024;
    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(true);
    private volatile Listener listener;
    private volatile SSLSocket socket;
    private volatile OutputStream output;

    @Override
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public void connect(String host, int port) {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) {
            notifyError("بيانات الخادم غير صحيحة");
            return;
        }
        if (!closed.compareAndSet(true, false)) {
            notifyError("هناك محاولة اتصال قائمة بالفعل");
            return;
        }

        final String targetHost = host.trim();
        io.execute(() -> openConnection(targetHost, port));
    }

    private void openConnection(String host, int port) {
        try {
            SSLSocket ssl = (SSLSocket) SSLSocketFactory.getDefault()
                    .createSocket();
            socket = ssl;
            ssl.connect(new InetSocketAddress(host, port), 15000);
            ssl.setSoTimeout(20000);

            SSLParameters parameters = ssl.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            ssl.setSSLParameters(parameters);
            ssl.startHandshake();

            InputStream input = ssl.getInputStream();
            output = ssl.getOutputStream();
            performUpgrade(host, port, input);

            ssl.setSoTimeout(0);
            connected.set(true);
            notifyConnected();
            readFrames(input);
        } catch (Exception e) {
            notifyError(messageOf(e));
        } finally {
            connected.set(false);
            closed.set(true);
            closeSocket();
            notifyDisconnected("انتهى الاتصال");
        }
    }

    private void performUpgrade(String host, int port, InputStream input) throws Exception {
        byte[] random = new byte[16];
        new SecureRandom().nextBytes(random);
        String key = encodeBase64(random);

        String request = "GET /server HTTP/1.1\r\n"
                + "Host: " + host + ":" + port + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "\r\n";
        output.write(request.getBytes(StandardCharsets.US_ASCII));
        output.flush();

        String headers = readHttpHeaders(input);
        String[] lines = headers.split("\\r\\n");
        if (lines.length == 0 || !lines[0].matches("HTTP/1\\.[01] 101(?: .*)?")) {
            throw new IllegalStateException("الخادم لم يقبل ترقية WebSocket: " + lines[0]);
        }

        String expected = encodeBase64(
                MessageDigest.getInstance("SHA-1")
                        .digest((key + GUID).getBytes(StandardCharsets.US_ASCII)));

        String actual = null;
        for (String line : lines) {
            int colon = line.indexOf(':');
            if (colon > 0 && "sec-websocket-accept".equals(
                    line.substring(0, colon).trim().toLowerCase(Locale.US))) {
                actual = line.substring(colon + 1).trim();
                break;
            }
        }
        if (actual == null || !expected.equals(actual)) {
            throw new IllegalStateException("فشل التحقق من Sec-WebSocket-Accept");
        }
    }


    private String encodeBase64(byte[] data) {
        final char[] alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuilder encoded = new StringBuilder((data.length + 2) / 3 * 4);
        for (int i = 0; i < data.length; i += 3) {
            int a = data[i] & 0xFF;
            int b = i + 1 < data.length ? data[i + 1] & 0xFF : 0;
            int d = i + 2 < data.length ? data[i + 2] & 0xFF : 0;
            encoded.append(alphabet[a >>> 2]);
            encoded.append(alphabet[((a & 0x03) << 4) | (b >>> 4)]);
            encoded.append(i + 1 < data.length ? alphabet[((b & 0x0F) << 2) | (d >>> 6)] : '=');
            encoded.append(i + 2 < data.length ? alphabet[d & 0x3F] : '=');
        }
        return encoded.toString();
    }

    private String readHttpHeaders(InputStream input) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int matched = 0;
        while (bytes.size() < 16384) {
            int value = input.read();
            if (value == -1) throw new EOFException("انتهى الرد أثناء المصافحة");
            bytes.write(value);
            if ((matched == 0 && value == '\r')
                    || (matched == 1 && value == '\n')
                    || (matched == 2 && value == '\r')
                    || (matched == 3 && value == '\n')) {
                matched++;
                if (matched == 4) {
                    return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
                }
            } else {
                matched = value == '\r' ? 1 : 0;
            }
        }
        throw new IllegalStateException("ترويسات WebSocket أطول من الحد المسموح");
    }

    private void readFrames(InputStream input) throws Exception {
        while (!closed.get()) {
            int first = input.read();
            if (first == -1) break;
            int second = readByte(input);

            boolean fin = (first & 0x80) != 0;
            int opcode = first & 0x0F;
            boolean masked = (second & 0x80) != 0;
            long length = second & 0x7F;

            if (length == 126) {
                length = ((long) readByte(input) << 8) | readByte(input);
            } else if (length == 127) {
                length = 0;
                for (int i = 0; i < 8; i++) {
                    length = (length << 8) | readByte(input);
                }
            }
            if (length < 0 || length > MAX_FRAME_BYTES) {
                throw new IllegalStateException("حجم إطار WebSocket غير مسموح");
            }

            byte[] mask = null;
            if (masked) {
                mask = new byte[4];
                readFully(input, mask);
            }
            byte[] payload = new byte[(int) length];
            readFully(input, payload);
            if (masked) {
                for (int i = 0; i < payload.length; i++) {
                    payload[i] ^= mask[i % 4];
                }
            }

            if (opcode == 0x8) {
                sendControlFrame(0x8, payload);
                break;
            } else if (opcode == 0x9) {
                sendControlFrame(0xA, payload);
            } else if (opcode == 0x1 && fin) {
                notifyMessage(new String(payload, StandardCharsets.UTF_8));
            } else if (opcode == 0x1 || opcode == 0x0) {
                throw new IllegalStateException("الرسائل المجزأة غير مدعومة في هذه النسخة");
            } else if (opcode != 0xA) {
                throw new IllegalStateException("نوع إطار WebSocket غير مدعوم: " + opcode);
            }
        }
    }

    @Override
    public void send(String message) {
        if (!connected.get() || message == null) {
            notifyError("لا يوجد اتصال WebSocket نشط");
            return;
        }
        writer.execute(() -> {
            try {
                sendFrame(0x1, message.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                notifyError(messageOf(e));
                disconnect();
            }
        });
    }

    private synchronized void sendFrame(int opcode, byte[] payload) throws Exception {
        if (output == null || closed.get()) throw new IllegalStateException("الاتصال مغلق");
        if (payload.length > MAX_FRAME_BYTES) throw new IllegalArgumentException("الرسالة كبيرة جداً");

        SecureRandom random = new SecureRandom();
        byte[] mask = new byte[4];
        random.nextBytes(mask);

        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        frame.write(0x80 | opcode);
        if (payload.length < 126) {
            frame.write(0x80 | payload.length);
        } else if (payload.length <= 65535) {
            frame.write(0x80 | 126);
            frame.write((payload.length >>> 8) & 0xFF);
            frame.write(payload.length & 0xFF);
        } else {
            frame.write(0x80 | 127);
            for (int shift = 56; shift >= 0; shift -= 8) {
                frame.write((int) (((long) payload.length >>> shift) & 0xFF));
            }
        }
        frame.write(mask);
        for (int i = 0; i < payload.length; i++) {
            frame.write(payload[i] ^ mask[i % 4]);
        }
        output.write(frame.toByteArray());
        output.flush();
    }

    private void sendControlFrame(int opcode, byte[] payload) throws Exception {
        sendFrame(opcode, payload);
    }

    @Override
    public void disconnect() {
        if (closed.get()) return;
        writer.execute(() -> {
            try {
                if (connected.get()) sendFrame(0x8, new byte[0]);
            } catch (Exception ignored) {
            }
            closed.set(true);
            connected.set(false);
            closeSocket();
        });
    }

    @Override
    public boolean isConnected() {
        return connected.get() && !closed.get();
    }

    private int readByte(InputStream input) throws Exception {
        int value = input.read();
        if (value == -1) throw new EOFException("انقطع إطار WebSocket");
        return value;
    }

    private void readFully(InputStream input, byte[] data) throws Exception {
        int offset = 0;
        while (offset < data.length) {
            int count = input.read(data, offset, data.length - offset);
            if (count == -1) throw new EOFException("إطار WebSocket غير مكتمل");
            offset += count;
        }
    }

    private void closeSocket() {
        try {
            if (socket != null) socket.close();
        } catch (Exception ignored) {
        }
        socket = null;
        output = null;
    }

    private String messageOf(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }

    private void notifyConnected() {
        Listener current = listener;
        if (current != null) current.onConnected();
    }

    private void notifyMessage(String message) {
        Listener current = listener;
        if (current != null) current.onMessage(message);
    }

    private void notifyDisconnected(String reason) {
        Listener current = listener;
        if (current != null) current.onDisconnected(reason);
    }

    private void notifyError(String message) {
        Listener current = listener;
        if (current != null) current.onError(message);
    }
}
