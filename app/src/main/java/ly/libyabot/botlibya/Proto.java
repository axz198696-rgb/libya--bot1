package ly.libyabot.botlibya;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Minimal protobuf encoder/decoder (varint and length-delimited fields). */
final class Proto {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final Map<Integer, byte[]> data = new HashMap<>();
    private final Map<Integer, Long> numbers = new HashMap<>();
    private final Map<Integer, java.util.List<byte[]>> repeated = new HashMap<>();

    Proto put(int field, String value) {
        byte[] b = value.getBytes(StandardCharsets.UTF_8);
        varint((field << 3) | 2);
        varint(b.length);
        out.write(b, 0, b.length);
        return this;
    }

    Proto put(int field, long value) {
        varint(field << 3);
        varint(value);
        return this;
    }

    byte[] bytes() { return out.toByteArray(); }

    private void varint(long v) {
        while (v > 127) {
            out.write((int) (v & 127) | 128);
            v >>>= 7;
        }
        out.write((int) v);
    }

    static Proto parse(byte[] in) {
        Proto p = new Proto();
        int[] at = {0};
        while (at[0] < in.length) {
            long tag = read(in, at);
            int field = (int) (tag >>> 3);
            if ((tag & 7) == 0) {
                p.numbers.put(field, read(in, at));
            } else if ((tag & 7) == 2) {
                long n = read(in, at);
                if (n < 0 || n > in.length - at[0]) throw new IllegalArgumentException("bad length");
                byte[] b = new byte[(int) n];
                System.arraycopy(in, at[0], b, 0, b.length);
                at[0] += b.length;
                if (!p.data.containsKey(field)) p.data.put(field, b);
                java.util.List<byte[]> list = p.repeated.get(field);
                if (list == null) { list = new java.util.ArrayList<>(); p.repeated.put(field, list); }
                list.add(b);
            } else {
                throw new IllegalArgumentException("bad wire type");
            }
        }
        return p;
    }

    private static long read(byte[] in, int[] at) {
        long v = 0;
        for (int shift = 0; shift < 64 && at[0] < in.length; shift += 7) {
            byte b = in[at[0]++];
            v |= (long) (b & 127) << shift;
            if (b >= 0) return v;
        }
        throw new IllegalArgumentException("bad varint");
    }

    boolean has(int field) { return data.containsKey(field); }
    byte[] raw(int field) { return data.get(field); }
    /** All values of a repeated string field. */
    java.util.List<String> texts(int field) {
        java.util.List<String> out = new java.util.ArrayList<>();
        java.util.List<byte[]> list = repeated.get(field);
        if (list != null) for (byte[] b : list) out.add(new String(b, StandardCharsets.UTF_8));
        return out;
    }

    long number(int field) { Long v = numbers.get(field); return v == null ? 0 : v; }
    String text(int field) {
        byte[] b = data.get(field);
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }
}
