package com.fluffyaddons.features.waypointer.screen.ui;

/**
 * Spacing and colour tokens shared by every Waypointer screen. {@code GuiTokens} re-exports these
 * under the names the screens already use; new code can import them from here.
 */
public final class Theme {

    public static final int GAP_TIGHT = 4;
    public static final int GAP = 8;
    public static final int GAP_SECTION = 16;
    public static final int PAD_OUTER = 16;
    public static final int BTN_H = 20;
    public static final int ROW_H = 22;

    /** Height of one line of body text, including leading. */
    public static final int LINE_H = 10;

    /** Looser line pitch for detail panes, reports and multi-line notices. */
    public static final int LINE_H_LOOSE = 11;

    public static final int SURFACE        = 0xE6161222;
    public static final int SURFACE_SUBTLE = 0x66100D19;
    public static final int OVERLAY        = 0xFF161222;
    public static final int BORDER         = 0xFF332C45;
    public static final int BORDER_STRONG  = 0xFF6F6390;
    public static final int HOVER          = 0x18E4DCFF;
    public static final int SELECTED       = 0x30E4DCFF;
    /** Follows the accent colour from Menu Settings, see {@link #sync()}. */
    public static int ACCENT               = 0xFF9E80F9;

    /** Dims everything behind a dialog. */
    public static final int SCRIM          = 0x80000000;

    public static final int TEXT       = 0xFFF2EEF9;
    public static final int TEXT_DIM   = 0xFFA9A1BA;
    public static final int TEXT_MUTED = 0xFF857D99;

    /** Pale yellow used for keyboard hints and highlighted numbers. */
    public static final int TEXT_HIGHLIGHT = 0xFFFFF080;

    public static final int SUCCESS = 0xFF7ACB89;
    public static final int WARNING = 0xFFFFB060;
    public static final int DANGER  = 0xFFE47B7B;

    private Theme() {}

    /** Takes the mod menu's surfaces and accent (a little lighter, since it's used for text and thin lines). */
    public static void sync() {
        ACCENT = com.fluffyaddons.core.ui.Theme.mix(com.fluffyaddons.core.ui.Theme.accent(), 0xFFFFFFFF, 0.2F);
    }

    public static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0xFFFFFF);
    }
}
