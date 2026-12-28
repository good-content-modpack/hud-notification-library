package com.goodcontent.hudnotifications;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.MinecraftForge;

import static com.goodcontent.hudnotifications.PersistentNotices.*;

final class PersistentHud {
    private PersistentHud() {}

    static void render(GuiGraphics graphics, int width, int height, GameplayNotice announcement) {
        var notices = new PersistentNotices();
        MinecraftForge.EVENT_BUS.post(notices);
        if (notices.left.rows.isEmpty() && notices.right.rows.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        int textWidth = announcement == null ? 0 : (int) Math.ceil(Math.max(
                font.width(announcement.title()) * NoticeClient.TITLE_SCALE,
                font.width(announcement.hint()) * NoticeClient.HINT_SCALE));
        int top = PersistentLayout.safeTop(width, height, textWidth);
        // Own this GUI buffer scope; do not defer labels past the central announcement.
        graphics.flush();
        try {
            draw(graphics, font, width, height, top, Side.LEFT, notices.left);
            draw(graphics, font, width, height, top, Side.RIGHT, notices.right);
        } finally { graphics.flush(); }
    }

    private static void draw(GuiGraphics graphics, Font font, int width, int height, int top, Side side, Column column) {
        if (column.rows.isEmpty()) return;
        var heading = column.heading;
        var capacity = PersistentLayout.capacity(height - top, heading != null, column.rows.size(), column.additional);
        int visible = capacity.rows();
        if (visible == 0) return;
        int overflow = capacity.overflow() ? column.overflow(visible) : 0;
        int keyWidth = heading == null ? 0 : Math.min(54, font.width(heading.binding()) + 8);
        var layout = PersistentLayout.calculate(side, width, height, keyWidth,
                visible + (capacity.overflow() ? 1 : 0), heading != null, top);
        if (layout.width() < 12) return;
        int y = layout.y() + 3;
        boolean right = side == Side.RIGHT;
        if (heading != null) {
            line(graphics, font, layout, right, y, heading, true);
            y += PersistentLayout.HEADER;
        }
        for (var row : column.rows.values()) {
            if (visible-- == 0) break;
            line(graphics, font, layout, right, y, row, false);
            y += PersistentLayout.STEP;
        }
        if (overflow > 0) {
            String text = fit(font, Component.translatable(column.overflowKey, overflow).getString(), layout.width());
            outlined(graphics, font, text, right ? layout.right() - font.width(text) : layout.x(), y, BetterUiTheme.HEADING);
        }
    }

    private static void line(GuiGraphics graphics, Font font, PersistentLayout layout, boolean right,
                             int y, Row row, boolean heading) {
        var style = NoticeStyle.forTheme(row.theme());
        int labelColor = heading ? BetterUiTheme.TEXT : row.theme() == NoticeTheme.THREADS
                ? BetterUiTheme.MUTED_TEXT : 0xff000000 | style.hint();
        int keyColor = heading ? BetterUiTheme.HEADING : 0xff000000 | style.accent();
        String key = fit(font, row.binding().getString(), heading ? layout.keyWidth() : layout.width() - 12);
        int suffix = key.isEmpty() ? 0 : font.width(key) + 5;
        String label = fit(font, row.label().getString(), layout.width() - suffix);
        int x = right ? layout.right() - suffix - font.width(label) : layout.x();
        outlined(graphics, font, label, x, y, labelColor);
        if (!key.isEmpty()) outlined(graphics, font, key, x + font.width(label) + 5, y, keyColor);
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        int remaining = width - font.width("…");
        return remaining < 0 ? "" : font.plainSubstrByWidth(text, remaining) + "…";
    }

    private static void outlined(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        if (text.isEmpty()) return;
        font.drawInBatch8xOutline(Component.literal(text).getVisualOrderText(), x, y, color, 0xff000000,
                graphics.pose().last().pose(), graphics.bufferSource(), LightTexture.FULL_BRIGHT);
    }
}
