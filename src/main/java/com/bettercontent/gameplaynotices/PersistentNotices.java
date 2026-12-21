package com.bettercontent.gameplaynotices;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraftforge.eventbus.api.Event;

/** Client Forge event. Contribute current state only; omission removes a row on the next frame.
 * No sounds, timers or queue admission. Producers may announce transitions separately. */
public final class PersistentNotices extends Event {
    public enum Side { LEFT, RIGHT }
    public record Row(Component label, Component binding, NoticeTheme theme) {}
    public static final int LIMIT = 5;

    final Column left = new Column();
    final Column right = new Column();

    static final class Column {
        final Map<String, Row> rows = new LinkedHashMap<>();
        Row heading;
        int additional;
        String overflowKey = "hud.better_gameplay_notices.more";

        int overflow(int visible) { return additional + Math.max(0, rows.size() - visible); }
    }

    private Column column(Side side) { return side == Side.LEFT ? left : right; }

    /** Use a stable, namespaced key. Updating a row does not change presentation order. */
    public void put(Side side, String key, Row row) {
        column(side).rows.put(key, row);
    }

    /** A side's owner can supply a heading, live binding, and count beyond its preselected rows. */
    public void heading(Side side, Row heading, int additional, String overflowKey) {
        var column = column(side);
        column.heading = heading;
        column.additional = additional;
        column.overflowKey = overflowKey;
    }
}
