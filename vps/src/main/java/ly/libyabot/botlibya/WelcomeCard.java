package ly.libyabot.botlibya;

import android.content.Context;

/** The picture welcome card needs Android graphics; on a server the bot sends the text welcome instead. */
final class WelcomeCard {
    private WelcomeCard() { }

    static String createAndUpload(Context context, String username, String room, String avatarUrl) throws Exception {
        throw new UnsupportedOperationException("بطاقة الصورة غير متاحة على الخادم");
    }
}
