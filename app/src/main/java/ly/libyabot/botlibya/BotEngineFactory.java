package ly.libyabot.botlibya;

import ly.libyabot.botlibya.core.BotEngineCore;
import ly.libyabot.botlibya.core.Rfc6455WebSocketTransport;

/**
 * Android composition root for the platform-independent bot engine.
 *
 * This factory wires the generic secure WebSocket transport to the engine.
 * It does not authenticate or speak Talkinchat's application protocol.
 */
public final class BotEngineFactory {

    private BotEngineFactory() {
    }

    public static BotEngineCore create() {
        return new BotEngineCore(
                new AndroidBotTransportAdapter(
                        new Rfc6455WebSocketTransport()
                )
        );
    }
}
