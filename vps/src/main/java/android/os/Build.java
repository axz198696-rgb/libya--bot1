package android.os;

/** Device description sent to the server; on a server it says so honestly. */
public final class Build {
    public static final String MANUFACTURER = "BOT";
    public static final String MODEL = "LIBYA-VPS";

    private Build() { }

    public static final class VERSION {
        public static final int SDK_INT = 34;

        private VERSION() { }
    }
}
