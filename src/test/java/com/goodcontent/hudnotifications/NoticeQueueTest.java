package com.goodcontent.hudnotifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goodcontent.hudnotifications.diagnostics.PlaytestLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

final class NoticeQueueTest {
    @Test void onlyPillagerEvidenceReplacesTheStandardCombatGlyph() {
        var text = Component.literal("evidence");
        assertTrue(NoticeClient.usesPillagerIcon(new GameplayNotice("traces:pillagers_nearby", NoticeTheme.COMBAT, text, text)));
        assertFalse(NoticeClient.usesPillagerIcon(new GameplayNotice("campaign:warning", NoticeTheme.COMBAT, text, text)));
        assertFalse(NoticeClient.usesPillagerIcon(new GameplayNotice("traces:nearby", NoticeTheme.TRACES, text, text)));
    }

    @Test void statusReportsTheRegisteredProtocolValue() {
        assertTrue(BetterGameplayNotices.statusFields().contains("network_protocol=" + NoticeNetwork.VERSION));
    }

    @Test void packedFontAlphaNeverRoutesOpaqueSentinelsIntoTextDrawing() {
        long duration = NoticeQueue.THREAD_DURATION_MS;
        for (long elapsed : new long[]{0, 1, duration - 1, duration}) {
            int alpha = NoticeClient.textAlphaByte(NoticeClient.alpha(elapsed, duration));
            assertFalse(NoticeClient.drawsText(alpha));
        }
        assertFalse(NoticeClient.drawsText(3));
        assertTrue(NoticeClient.drawsText(4));
        assertTrue(NoticeClient.drawsText(NoticeClient.textAlphaByte(NoticeClient.alpha(30, duration))));
    }

    @Test void longLocalizedTitleFitsEntireSmallViewportIncludingOutline() {
        float scale = NoticeClient.fittingTextScale(320 - 24, 600, NoticeClient.TITLE_SCALE);
        assertTrue(scale < 0.55f && scale > 0);
        assertTrue(scale * 602 <= 296.0001f);
        assertEquals(NoticeClient.TITLE_SCALE, NoticeClient.fittingTextScale(296, 80, NoticeClient.TITLE_SCALE));
        assertEquals(0f, NoticeClient.fittingTextScale(0, 600, NoticeClient.TITLE_SCALE));
    }
    @Test
    void noticesFromBothThemesShareOneQueueWithoutDuplicates() {
        var queue = new NoticeQueue();
        var thread = new GameplayNotice("thread:one:1", NoticeTheme.THREADS,
                Component.literal("Card discovered"), Component.literal("Open Threads"));
        var combat = new GameplayNotice("style:sword", NoticeTheme.COMBAT,
                Component.literal("Sword learned"), Component.literal("Open Fighting Styles"));
        assertTrue(queue.add(thread));
        assertFalse(queue.add(thread));
        assertTrue(queue.add(combat));
        assertEquals(2, queue.size());
        assertTrue(queue.advance(0).started());
        assertEquals(thread, queue.advance(300).notice());
        assertEquals(thread, queue.advance(NoticeQueue.COMBAT_DURATION_MS).notice());
        assertNull(queue.advance(NoticeQueue.THREAD_DURATION_MS));
        assertEquals(combat, queue.advance(0).notice());
        assertEquals(combat, queue.advance(NoticeQueue.COMBAT_DURATION_MS - 1).notice());
        assertNull(queue.advance(1));
        queue.add(combat);
        assertEquals(combat, queue.advance(0).notice());
        assertFalse(queue.advance(1).started());
        assertEquals(1, queue.clear());
        assertEquals(0, queue.size());
        assertEquals(0, queue.clear());
        assertNull(queue.advance(0));
        assertTrue(queue.add(combat));
        assertTrue(queue.advance(0).started());
    }

    @Test
    void diagnosticsDescribeRealQueueOutcomesWithoutPrivateIdentityOrText() {
        List<String> records = new ArrayList<>();
        PlaytestLog.Sink sink = new PlaytestLog.Sink() {
            public boolean enabled(String category, String level) { return true; }
            public void write(String category, String level, String message) { records.add(message); }
        };
        var queue = new NoticeQueue(new PlaytestLog("hud_notifications", sink, () -> 0, new Properties()));
        var notice = new GameplayNotice("private-caller-identity", NoticeTheme.THREADS,
                Component.literal("private-title"), Component.literal("private-hint"));
        assertTrue(queue.add(notice));
        assertFalse(queue.add(notice));
        assertTrue(queue.advance(0).started());
        // Repeated render advances are not records.
        for (int i = 0; i < 100; i++) queue.advance(1);
        assertEquals(2, records.size());
        assertNull(queue.advance(NoticeQueue.THREAD_DURATION_MS));
        assertEquals(3, records.size());
        assertTrue(records.get(0).contains("result=accepted"));
        assertTrue(records.get(1).contains("reason=duplicate_identity"));
        assertTrue(records.get(2).contains("event=notice.expired"));
        assertTrue(records.stream().noneMatch(line -> line.contains("private-")));
    }

    @Test
    void disabledDiagnosticsPreserveQueueDecisionsAndTiming() {
        PlaytestLog.Sink disabled = new PlaytestLog.Sink() {
            public boolean enabled(String category, String level) { return false; }
            public void write(String category, String level, String message) { throw new AssertionError("disabled sink"); }
        };
        var queue = new NoticeQueue(new PlaytestLog("hud_notifications", disabled, () -> 0, new Properties()));
        var notice = new GameplayNotice("one", NoticeTheme.COMBAT, Component.literal("t"), Component.literal("h"));
        assertTrue(queue.add(notice));
        assertFalse(queue.add(notice));
        assertEquals(new NoticeQueue.Frame(notice, 0, true), queue.advance(0));
        assertEquals(new NoticeQueue.Frame(notice, 3_199, false), queue.advance(3_199));
        assertNull(queue.advance(1));
        assertEquals(0, queue.clear());
    }

    @Test
    void everyShippedThemeSurvivesTheNetworkCodecAndQueue() {
        var queue = new NoticeQueue();
        for (var theme : NoticeTheme.values()) {
            var style = NoticeStyle.forTheme(theme);
            var original = new GameplayNotice("guidance:" + theme, theme,
                    Component.literal("Title"), Component.literal("Hint"));
            assertEquals(theme == NoticeTheme.COMBAT || theme == NoticeTheme.TRACES ? 3_200L : 8_000L,
                    style.durationMs());
            assertEquals(style.accent(), original.accentRgb());
            assertEquals(8, style.glyph().length);
            var bytes = new FriendlyByteBuf(Unpooled.buffer());
            try {
                NoticeCodec.encode(original, bytes);
                var decoded = NoticeCodec.decode(bytes);
                assertEquals(original.theme(), decoded.theme());
                assertEquals(original.identity(), decoded.identity());
                assertEquals(original.accentRgb(), decoded.accentRgb());
                assertEquals(original.title().getString(), decoded.title().getString());
                assertEquals(original.hint().getString(), decoded.hint().getString());
                assertTrue(queue.add(decoded));
            } finally {
                bytes.release();
            }
        }
        assertEquals(NoticeTheme.values().length, queue.size());
        assertFalse(NoticeStyle.forTheme(NoticeTheme.SPAWN).accent() == NoticeStyle.forTheme(NoticeTheme.LIFE).accent());
    }

    @Test
    void queuedComponentsOwnNestedSiblingsAndTranslatedArguments() {
        var nested = Component.literal("nested");
        var argument = Component.literal("original ").append(nested);
        var mutableTitle = Component.translatableWithFallback("test.notice.title", "%s", argument);
        var notice = new GameplayNotice("test:owned", NoticeTheme.COMBAT, mutableTitle, Component.literal("hint"));
        var queue = new NoticeQueue();
        assertTrue(queue.add(notice));
        nested.append(" changed externally");
        var callerCopy = (net.minecraft.network.chat.MutableComponent) notice.title();
        ((net.minecraft.network.chat.MutableComponent) ((net.minecraft.network.chat.contents.TranslatableContents)
                callerCopy.getContents()).getArgs()[0]).append(" changed through accessor");
        assertEquals("original nested", queue.advance(0).notice().title().getString());
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            NoticeCodec.encode(notice, bytes);
            assertEquals("original nested", NoticeCodec.decode(bytes).title().getString());
        } finally { bytes.release(); }
    }

    @Test
    void wireLimitsUseSerializedComponentNotLocalizedLength() {
        var fallback = "wide translation ".repeat(24);
        var title = Component.translatableWithFallback("test.notice.translation", fallback);
        var notice = new GameplayNotice("test:locale", NoticeTheme.COMBAT, title, Component.empty());
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            NoticeCodec.encode(notice, bytes);
            assertEquals(fallback, NoticeCodec.decode(bytes).title().getString());
        } finally { bytes.release(); }
        assertThrows(IllegalArgumentException.class, () -> new GameplayNotice("test:large", NoticeTheme.COMBAT,
                Component.literal("x".repeat(GameplayNotice.MAX_WIRE_TEXT + 1)), Component.empty()));
    }

    @Test
    void fadeTracksEachThemeDuration() {
        assertEquals(1.0f, NoticeClient.alpha(7_399, NoticeQueue.THREAD_DURATION_MS));
        assertEquals(0.5f, NoticeClient.alpha(7_700, NoticeQueue.THREAD_DURATION_MS));
        assertEquals(0.0f, NoticeClient.alpha(8_000, NoticeQueue.THREAD_DURATION_MS));
        assertEquals(0.5f, NoticeClient.alpha(2_900, NoticeQueue.COMBAT_DURATION_MS));
    }
}
