package dev.maddie.chunkclaims.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** One colour in the palette. */
public class ColorSwatchButton extends AbstractWidget {

    private final int color;
    private final IntSupplier currentColor;
    private final IntConsumer onPick;

    public ColorSwatchButton(int x, int y, int size, int color, IntSupplier currentColor, IntConsumer onPick) {
        super(x, y, size, size, Component.empty());
        this.color = color;
        this.currentColor = currentColor;
        this.onPick = onPick;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xFF000000 | color);
        if (currentColor.getAsInt() == color) {
            graphics.renderOutline(getX() - 1, getY() - 1, width + 2, height + 2, 0xFFFFFFFF);
        } else if (isHovered()) {
            graphics.renderOutline(getX(), getY(), width, height, 0xC0FFFFFF);
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onPick.accept(color);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
