package com.goodcontent.hudnotifications;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static com.goodcontent.hudnotifications.PersistentNotices.*;
import static org.junit.jupiter.api.Assertions.*;

class PersistentNoticesTest {
    private static Row row(String label) {
        return new Row(Component.literal(label), Component.empty(), NoticeTheme.LIFE);
    }

    @Test void independentColumnsReplaceByKeyAndDoNotLeakAcrossFramesOrPlayers() {
        var frame = new PersistentNotices();
        frame.put(Side.LEFT, "life:points", row("2"));
        frame.put(Side.LEFT, "spawn:begin", row("begin"));
        frame.put(Side.RIGHT, "life:points", row("unread"));
        frame.put(Side.LEFT, "life:points", row("1"));
        assertEquals(2, frame.left.rows.size());
        assertEquals("1", frame.left.rows.values().iterator().next().label().getString());
        assertEquals("unread", frame.right.rows.get("life:points").label().getString());
        var next = new PersistentNotices();
        assertTrue(next.left.rows.isEmpty());
        assertTrue(next.right.rows.isEmpty());
    }

    @Test void countsBothPreselectedAndClippedRows() {
        var frame = new PersistentNotices();
        frame.heading(Side.RIGHT, row("Threads"), 3, "older");
        for (int i = 0; i < 5; i++) frame.put(Side.RIGHT, "threads:" + i, row("thread"));
        for (int i = 0; i < 7; i++) frame.put(Side.LEFT, "test:" + i, row("test"));
        assertEquals(3, frame.right.overflow(PersistentLayout.visibleRows(240)));
        assertEquals(6, frame.right.overflow(PersistentLayout.visibleRows(64)));
        assertEquals(2, frame.left.overflow(5));
        assertNull(frame.left.heading);
    }

    @Test void overflowOnlyConsumesSpaceWhenThereAreActuallyHiddenRows() {
        int top = PersistentLayout.safeTop(320, 160, 200);
        assertEquals(89, 160 - top);
        assertEquals(new PersistentLayout.Capacity(5, false), PersistentLayout.capacity(160 - top, true, 5, 0));
        assertEquals(new PersistentLayout.Capacity(4, true), PersistentLayout.capacity(160 - top, true, 5, 3));
        assertEquals(new PersistentLayout.Capacity(5, true), PersistentLayout.capacity(160 - top, false, 5, 3));
    }

    @Test void shortScreenDoesNotForceRowsOnTopOfAnnouncement() {
        int top = PersistentLayout.safeTop(320, 64, 200);
        assertEquals(39, top);
        assertEquals(new PersistentLayout.Capacity(0, false), PersistentLayout.capacity(64 - top, true, 5, 3));
        assertEquals(new PersistentLayout.Capacity(1, false), PersistentLayout.capacity(64 - top, false, 1, 0));
    }

    @Test void wideAnnouncementClearsBothColumnsOnSmallScreens() {
        assertEquals(0, PersistentLayout.safeTop(854, 480, 200));
        assertEquals(0, PersistentLayout.safeTop(320, 240, 0));
        for (int height : new int[]{160, 240, 480}) {
            int top = PersistentLayout.safeTop(320, height, 200);
            int lines = PersistentLayout.visibleRows(height - top) + 1;
            for (var side : Side.values()) {
                var layout = PersistentLayout.calculate(side, 320, height, 54, lines, side == Side.RIGHT, top);
                assertTrue(layout.y() >= height / 3 + 18);
                assertTrue(layout.bottom() <= height);
            }
        }
    }

    @Test void mirroredColumnsReserveCentreAndFitOverflow() {
        for (int width : new int[]{160, 320, 427, 854}) for (int height : new int[]{64, 160, 240, 480}) {
            int lines = PersistentLayout.visibleRows(height) + 1;
            var left = PersistentLayout.calculate(Side.LEFT, width, height, 0, lines, false, 0);
            var right = PersistentLayout.calculate(Side.RIGHT, width, height, 54, lines, true, 0);
            assertEquals(left.width(), right.width());
            assertTrue(left.right() <= width / 2 - 18 && right.x() >= width / 2 + 18);
            assertEquals(6, width - right.right());
            assertEquals(6, left.x());
            assertTrue(left.bottom() <= height && right.bottom() <= height);
        }
    }
}
