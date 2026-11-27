package dev.maddie.chunkclaims.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/** Colours and small drawing helpers shared by the claims screens. */
public final class GuiTheme {

    public static final int WINDOW_BG = 0xF0121218;
    public static final int MAP_BG = 0xFF0B0D10;
    public static final int BORDER = 0xFF3A3A46;
    public static final int DIVIDER = 0x553A3A46;

    public static final int TEXT = 0xFFE8E8F0;
    public static final int TEXT_DIM = 0xFF9A9AA8;
    public static final int TEXT_FAINT = 0xFF6A6A78;

    public static final int GOOD = 0xFF7BD88F;
    public static final int WARN = 0xFFF0B45A;
    public static final int BAD = 0xFFE5787D;

    private GuiTheme() {
    }

    public static void panel(GuiGraphics graphics, int x, int y, int width, int height, int background) {
        graphics.fill(x, y, x + width, y + height, background);
        graphics.renderOutline(x, y, width, height, BORDER);
    }

    public static void divider(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, DIVIDER);
    }
}
