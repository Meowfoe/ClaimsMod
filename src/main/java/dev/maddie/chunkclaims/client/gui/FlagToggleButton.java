package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.claim.ClaimFlag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One flag: its name on the left, its current setting on the right. Click to flip. */
public class FlagToggleButton extends AbstractWidget {

    private final ClaimFlag flag;
    private final BooleanSupplier allowed;
    private final Consumer<Boolean> onChange;

    public FlagToggleButton(int x, int y, int width, int height, ClaimFlag flag, BooleanSupplier allowed, Consumer<Boolean> onChange) {
        super(x, y, width, height, flag.title());
        this.flag = flag;
        this.allowed = allowed;
        this.onChange = onChange;
        setTooltip(Tooltip.create(flag.description()));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        boolean on = allowed.getAsBoolean();
        if (active && isHovered()) {
            graphics.fill(getX(), getY(), getX() + width, getY() + height, 0x18FFFFFF);
        }
        int textY = getY() + (height - 8) / 2;
        graphics.drawString(font, flag.title(), getX() + 2, textY, active ? GuiTheme.TEXT : GuiTheme.TEXT_DIM, false);

        // Green means protected; amber means anyone can.
        Component state = flag.stateLabel(on);
        graphics.drawString(font, state, getX() + width - font.width(state) - 2, textY, on ? GuiTheme.WARN : GuiTheme.GOOD, false);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onChange.accept(!allowed.getAsBoolean());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.empty().append(flag.title()).append(": ").append(flag.stateLabel(allowed.getAsBoolean())));
    }
}
