package com.bettercontent.gameplaynotices;

/** Client-only, shared journal palette. The journal UI is dark mode only. */
public final class BetterUiTheme {
    // Opaque ARGB. Shared by the Journal and Discovery Guides; not item or status colors.
    public static final int BACKGROUND = 0xff0d1513, SURFACE = 0xff1d2a24, TEXT = 0xffe9f4eb;
    public static final int EMERALD = 0xff38d996, LIME = 0xffa9df6b, TANGERINE = 0xffff9748,
        AMBER = 0xffefc36a, ULTRAVIOLET = 0xffab8aff, SAPPHIRE = 0xff739dff, ORCHID = 0xffea7ccb;
    public static final int BORDER = SAPPHIRE, SELECTION = ULTRAVIOLET, HEADING = ORCHID, PROGRESS = EMERALD;
    public static final int MUTED_TEXT = blend(SURFACE, TEXT, .70);
    public static final int SELECTED_SURFACE = blend(SURFACE, SELECTION, .25);
    public static final int HOVER_SURFACE = blend(SURFACE, ORCHID, .18);

    public static int withAlpha(int color, int alpha) {
        return ((alpha & 255) << 24) | (color & 0x00ffffff);
    }

    private static int blend(int from, int to, double amount) {
        int result = 0xff000000;
        for (int shift : new int[]{16, 8, 0}) {
            result |= (int)Math.round(((from >>> shift) & 255) * (1 - amount)
                + ((to >>> shift) & 255) * amount) << shift;
        }
        return result;
    }

    private BetterUiTheme() {}

    /** The journal palette has a single mode, and it is dark. */
    public static boolean dark() { return true; }

    /** Always the dark variant; the light variant only remains in source history. */
    public static int color(int light, int night) { return night; }
}
