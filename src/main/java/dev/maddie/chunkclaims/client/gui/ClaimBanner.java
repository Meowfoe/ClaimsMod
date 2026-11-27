package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Shows the claim's name at the top of the screen when you walk into it. Someone else's
 * claim also shows the owner underneath. Moving around inside a claim or walking out into
 * unclaimed land shows nothing, and the same claim won't show again for a few seconds.
 */
public final class ClaimBanner {

    private static final long FADE_IN_MS = 200L;
    private static final long HOLD_MS = 1500L;
    private static final long FADE_OUT_MS = 500L;
    private static final long REPEAT_QUIET_MS = 8000L;

    @Nullable
    private static UUID currentClaim;
    @Nullable
    private static UUID lastShown;
    private static long lastShownAt;

    @Nullable
    private static Component title;
    @Nullable
    private static Component subtitle;
    private static int color;
    private static long shownAt;

    private ClaimBanner() {
    }

    public static void tick() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        Claim claim = ClientClaimCache.at(player.chunkPosition());
        UUID id = claim == null ? null : claim.getId();
        if (Objects.equals(id, currentClaim)) {
            return;
        }
        currentClaim = id;
        long now = Util.getMillis();
        if (claim == null || (id.equals(lastShown) && now - lastShownAt < REPEAT_QUIET_MS)) {
            return;
        }

        title = Component.literal(claim.getName());
        subtitle = claim.isOwner(player.getUUID()) ? null : Component.translatable("gui.chunkclaims.banner.owner", claim.getOwnerName());
        color = claim.getColor();
        shownAt = now;
        lastShown = id;
        lastShownAt = now;
    }

    public static void clear() {
        currentClaim = null;
        lastShown = null;
        title = null;
    }

    public static void render(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (title == null || minecraft.options.hideGui) {
            return;
        }
        float opacity = opacityAt(Util.getMillis() - shownAt);
        if (opacity <= 0f) {
            title = null;
            return;
        }
        // The font skips text with very low alpha, so stop just above it.
        int alpha = Math.max(8, Math.round(opacity * 255f));
        Font font = minecraft.font;
        int centre = graphics.guiWidth() / 2;

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centre, 12, 0);
        pose.scale(1.5f, 1.5f, 1f);
        graphics.drawString(font, title, -font.width(title) / 2, 0, (alpha << 24) | color, true);
        pose.popPose();

        if (subtitle != null) {
            graphics.drawString(font, subtitle, centre - font.width(subtitle) / 2, 28, (alpha << 24) | 0xBBBBBB, true);
        }
    }

    private static float opacityAt(long elapsed) {
        if (elapsed < 0 || elapsed >= FADE_IN_MS + HOLD_MS + FADE_OUT_MS) {
            return 0f;
        }
        if (elapsed < FADE_IN_MS) {
            return elapsed / (float) FADE_IN_MS;
        }
        if (elapsed < FADE_IN_MS + HOLD_MS) {
            return 1f;
        }
        return 1f - (elapsed - FADE_IN_MS - HOLD_MS) / (float) FADE_OUT_MS;
    }
}
