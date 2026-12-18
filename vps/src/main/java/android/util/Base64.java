package android.util;

/** Minimal stand-in for android.util.Base64 so the shared bot code runs on a plain JVM. */
public final class Base64 {
    public static final int NO_WRAP = 2;

    private Base64() { }

    public static String encodeToString(byte[] input, int flags) {
        return java.util.Base64.getEncoder().encodeToString(input);
    }
}
