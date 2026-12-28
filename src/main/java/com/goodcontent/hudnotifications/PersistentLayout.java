package com.goodcontent.hudnotifications;

/** GUI-scaled coordinates. Keep both columns outside the crosshair even at narrow scales. */
public record PersistentLayout(int x, int y, int width, int height, int keyX, int keyWidth) {
    static final int STEP = 12;
    static final int HEADER = 18;
    private static final int MARGIN = 6;

    public static int visibleRows(int screenHeight) {
        return capacity(screenHeight, true, PersistentNotices.LIMIT, 1).rows();
    }

    record Capacity(int rows, boolean overflow) {}
    static Capacity capacity(int freeHeight, boolean heading, int suppliedRows, int additional) {
        int slots = Math.max(0, (freeHeight - (heading ? HEADER : 0) - 6) / STEP);
        int rows = Math.min(suppliedRows, Math.min(PersistentNotices.LIMIT, slots));
        boolean needsOverflow = additional > 0 || rows < suppliedRows;
        if (needsOverflow && slots <= rows) rows = Math.max(0, rows - 1);
        return new Capacity(rows, needsOverflow && rows > 0);
    }

    private static int columnWidth(int screenWidth) {
        return Math.min(180, Math.max(0, screenWidth / 2 - 18 - MARGIN));
    }

    // Central text starts at height/3 + 2. Only move a column if the announcement reaches it.
    static int safeTop(int screenWidth, int screenHeight, int announcementWidth) {
        int gap = screenWidth - 2 * (columnWidth(screenWidth) + MARGIN);
        return announcementWidth + 4 > gap ? screenHeight / 3 + 18 : 0;
    }

    public static PersistentLayout calculate(PersistentNotices.Side side, int screenWidth, int screenHeight,
                                             int keyWidth, int lines, boolean heading, int safeTop) {
        int width = columnWidth(screenWidth);
        int height = (heading ? HEADER : 0) + lines * STEP + 6;
        int x = side == PersistentNotices.Side.LEFT ? MARGIN : screenWidth - width - MARGIN;
        int y = Math.max(0, Math.min(screenHeight - height, Math.max(safeTop, (screenHeight - height) / 2)));
        int key = Math.min(keyWidth, Math.max(0, width - 12));
        return new PersistentLayout(x, y, width, height, x + width - key, key);
    }

    public int right() { return x + width; }
    public int bottom() { return y + height; }
}
