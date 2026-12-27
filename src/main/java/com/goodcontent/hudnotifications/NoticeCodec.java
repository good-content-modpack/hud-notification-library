package com.goodcontent.hudnotifications;

import net.minecraft.network.FriendlyByteBuf;

/** Wire codec kept independent of channel initialization for isolated verification. */
final class NoticeCodec {
    private NoticeCodec() {}

    static void encode(GameplayNotice notice, FriendlyByteBuf buffer) {
        buffer.writeUtf(notice.identity(), 160);
        buffer.writeEnum(notice.theme());
        buffer.writeUtf(notice.wireTitle(), GameplayNotice.MAX_WIRE_TEXT);
        buffer.writeUtf(notice.wireHint(), GameplayNotice.MAX_WIRE_TEXT);
        buffer.writeInt(notice.accentRgb());
    }

    static GameplayNotice decode(FriendlyByteBuf buffer) {
        return new GameplayNotice(buffer.readUtf(160), buffer.readEnum(NoticeTheme.class),
                GameplayNotice.decodeText(buffer.readUtf(GameplayNotice.MAX_WIRE_TEXT)),
                GameplayNotice.decodeText(buffer.readUtf(GameplayNotice.MAX_WIRE_TEXT)), buffer.readInt());
    }
}
