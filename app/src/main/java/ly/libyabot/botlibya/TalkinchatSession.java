package ly.libyabot.botlibya;

/**
 * Non-secret account/session metadata returned by auth_new.
 * No access token or authenticated WebSocket credential was identified
 * in the recovered AuthResult fields; this object must not be treated as
 * proof that the persistent room connection is authenticated.
 */
public final class TalkinchatSession {
    public final String userId;
    public final String server;
    public final String method;
    public final String photoUrl;
    public final String photoVersion;
    /** AuthResult field 5, stored by the client as captcha_id. */
    public final String captchaId;
    public final Boolean enablePing;
    public final Boolean enableRoomAck;

    TalkinchatSession(String userId, String server, String method,
                      String photoUrl, String photoVersion, String captchaId,
                      Boolean enablePing, Boolean enableRoomAck) {
        this.userId = userId;
        this.server = server;
        this.method = method;
        this.photoUrl = photoUrl;
        this.photoVersion = photoVersion;
        this.captchaId = captchaId;
        this.enablePing = enablePing;
        this.enableRoomAck = enableRoomAck;
    }
}
