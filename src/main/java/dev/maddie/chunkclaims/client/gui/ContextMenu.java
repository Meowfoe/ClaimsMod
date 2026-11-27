package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.client.ChunkActions;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** A small right-click menu drawn on top of a screen. */
public final class ContextMenu {

    private static final int ROW_HEIGHT = 12;
    private static final int PADDING = 4;

    private final List<ChunkActions.Entry> entries;
    private final int x;
    private final int y;
    private final int width;
    private final int height;

    public ContextMenu(Font font, List<ChunkActions.Entry> entries, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        this.entries = entries;
        int widest = 0;
        for (ChunkActions.Entry entry : entries) {
            widest = Math.max(widest, font.width(entry.label()));
        }
        this.width = widest + PADDING * 2;
        this.height = entries.size() * ROW_HEIGHT + 2;
        this.x = Math.min(mouseX, screenWidth - width - 2);
        this.y = Math.min(mouseY, screenHeight - height - 2);
    }

    public void render(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        GuiTheme.panel(graphics, x, y, width, height, 0xF8101014);
        int hovered = rowAt(mouseX, mouseY);
        for (int index = 0; index < entries.size(); index++) {
            int rowY = y + 1 + index * ROW_HEIGHT;
            if (index == hovered) {
                graphics.fill(x + 1, rowY, x + width - 1, rowY + ROW_HEIGHT, 0x30FFFFFF);
            }
            graphics.drawString(font, entries.get(index).label(), x + PADDING, rowY + 2, GuiTheme.TEXT, false);
        }
        graphics.pose().popPose();
    }

    /** Runs the clicked entry, if any. The caller closes the menu either way. */
    public void click(double mouseX, double mouseY) {
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            entries.get(row).action().run();
        }
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + width || mouseY < y + 1 || mouseY >= y + height - 1) {
            return -1;
        }
        return Math.min(entries.size() - 1, (int) (mouseY - y - 1) / ROW_HEIGHT);
    }
}
