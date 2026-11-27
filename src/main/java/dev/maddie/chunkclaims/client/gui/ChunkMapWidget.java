package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.ClaimStyle;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/** Top-down chunk map: terrain, claims, and the player. */
public class ChunkMapWidget extends AbstractWidget {

    private static final int[] ZOOM_LEVELS = {4, 6, 8, 11, 14, 18, 24, 32};

    public interface Listener {
        /** Left click on a chunk. */
        void onChunkClicked(ChunkPos pos);

        /** Right click on a chunk, at a screen position. */
        void onChunkMenu(ChunkPos pos, int mouseX, int mouseY);
    }

    private final Listener listener;

    private int zoom = 4;
    /** Centre of the view, in chunks. */
    private double centreX;
    private double centreZ;

    private boolean dragging;
    private boolean dragMoved;
    private double pressX;
    private double pressY;

    @Nullable
    private UUID selectedClaim;

    public ChunkMapWidget(int x, int y, int width, int height, Listener listener) {
        super(x, y, width, height, Component.translatable("gui.chunkclaims.map"));
        this.listener = listener;
        centreOnPlayer();
    }

    public void centreOnPlayer() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            centreX = player.getX() / 16.0;
            centreZ = player.getZ() / 16.0;
        }
    }

    public void centreOn(Claim claim) {
        ChunkPos anchor = claim.anchorChunk();
        centreX = anchor.x + 0.5;
        centreZ = anchor.z + 0.5;
    }

    public void copyViewFrom(ChunkMapWidget other) {
        centreX = other.centreX;
        centreZ = other.centreZ;
        zoom = other.zoom;
    }

    public void setSelectedClaim(@Nullable UUID claimId) {
        selectedClaim = claimId;
    }

    private int cellSize() {
        return ZOOM_LEVELS[zoom];
    }

    // Coordinates

    private double originX() {
        return getX() + width / 2.0 - centreX * cellSize();
    }

    private double originZ() {
        return getY() + height / 2.0 - centreZ * cellSize();
    }

    private int screenX(int chunkX) {
        return (int) Math.round(originX() + chunkX * cellSize());
    }

    private int screenY(int chunkZ) {
        return (int) Math.round(originZ() + chunkZ * cellSize());
    }

    public ChunkPos chunkAt(double mouseX, double mouseY) {
        return new ChunkPos(
                (int) Math.floor((mouseX - originX()) / cellSize()),
                (int) Math.floor((mouseY - originZ()) / cellSize()));
    }

    // Drawing

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        GuiTheme.panel(graphics, getX(), getY(), width, height, GuiTheme.MAP_BG);
        graphics.enableScissor(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1);

        ChunkPos topLeft = chunkAt(getX(), getY());
        ChunkPos bottomRight = chunkAt(getX() + width, getY() + height);
        TerrainCache.draw(graphics, topLeft.x, topLeft.z, bottomRight.x, bottomRight.z, originX(), originZ(), cellSize());

        for (int chunkX = topLeft.x; chunkX <= bottomRight.x; chunkX++) {
            for (int chunkZ = topLeft.z; chunkZ <= bottomRight.z; chunkZ++) {
                Claim claim = ClientClaimCache.at(ChunkPos.asLong(chunkX, chunkZ));
                if (claim != null) {
                    drawClaimedChunk(graphics, claim, chunkX, chunkZ);
                }
            }
        }

        drawPlayer(graphics);
        if (isMouseOver(mouseX, mouseY)) {
            ChunkPos hovered = chunkAt(mouseX, mouseY);
            int x = screenX(hovered.x);
            int y = screenY(hovered.z);
            graphics.renderOutline(x, y, screenX(hovered.x + 1) - x, screenY(hovered.z + 1) - y, 0xC0FFFFFF);
        }
        graphics.disableScissor();
    }

    private void drawClaimedChunk(GuiGraphics graphics, Claim claim, int chunkX, int chunkZ) {
        int x0 = screenX(chunkX);
        int y0 = screenY(chunkZ);
        int x1 = screenX(chunkX + 1);
        int y1 = screenY(chunkZ + 1);
        boolean selected = claim.getId().equals(selectedClaim);

        graphics.fill(x0, y0, x1, y1, ClaimStyle.argb(claim.getColor(), ClaimStyle.fillOpacity(claim, selected)));

        // Outline only on edges facing another claim or open land, so a claim reads as one shape.
        int edge = ClaimStyle.argb(ClaimStyle.outlineColor(claim), selected ? 1f : ClaimStyle.outlineOpacity(claim));
        int thickness = selected && cellSize() >= 8 ? 2 : 1;
        if (!sameClaim(claim, chunkX, chunkZ - 1)) {
            graphics.fill(x0, y0, x1, y0 + thickness, edge);
        }
        if (!sameClaim(claim, chunkX, chunkZ + 1)) {
            graphics.fill(x0, y1 - thickness, x1, y1, edge);
        }
        if (!sameClaim(claim, chunkX - 1, chunkZ)) {
            graphics.fill(x0, y0, x0 + thickness, y1, edge);
        }
        if (!sameClaim(claim, chunkX + 1, chunkZ)) {
            graphics.fill(x1 - thickness, y0, x1, y1, edge);
        }

        if (ClaimStyle.showLoaded(claim, ChunkPos.asLong(chunkX, chunkZ)) && cellSize() >= 6) {
            int inset = Math.max(1, cellSize() / 6);
            graphics.renderOutline(x0 + inset, y0 + inset, x1 - x0 - inset * 2, y1 - y0 - inset * 2,
                    ClaimStyle.argb(ClaimStyle.LOADED_COLOR, 1f));
        }
    }

    private static boolean sameClaim(Claim claim, int chunkX, int chunkZ) {
        return ClientClaimCache.at(ChunkPos.asLong(chunkX, chunkZ)) == claim;
    }

    private void drawPlayer(GuiGraphics graphics) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        int x = (int) Math.round(originX() + player.getX() / 16.0 * cellSize());
        int y = (int) Math.round(originZ() + player.getZ() / 16.0 * cellSize());
        graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFF000000);
        graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFFFFF);
    }

    // Input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }
        if (button == 1) {
            listener.onChunkMenu(chunkAt(mouseX, mouseY), (int) mouseX, (int) mouseY);
            return true;
        }
        if (button == 0) {
            dragging = true;
            dragMoved = false;
            pressX = mouseX;
            pressY = mouseY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!dragging) {
            return false;
        }
        if (!dragMoved && (Math.abs(mouseX - pressX) > 3 || Math.abs(mouseY - pressY) > 3)) {
            dragMoved = true;
        }
        if (dragMoved) {
            centreX -= dragX / cellSize();
            centreZ -= dragY / cellSize();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!dragging || button != 0) {
            return false;
        }
        dragging = false;
        if (!dragMoved && isMouseOver(mouseX, mouseY)) {
            listener.onChunkClicked(chunkAt(mouseX, mouseY));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY) || scrollY == 0) {
            return false;
        }
        // Keep the point under the cursor in place while zooming.
        double worldX = (mouseX - originX()) / cellSize();
        double worldZ = (mouseY - originZ()) / cellSize();
        zoom = Math.max(0, Math.min(ZOOM_LEVELS.length - 1, zoom + (scrollY > 0 ? 1 : -1)));
        centreX = worldX - (mouseX - getX() - width / 2.0) / cellSize();
        centreZ = worldZ - (mouseY - getY() - height / 2.0) / cellSize();
        return true;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
