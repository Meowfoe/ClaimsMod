package dev.maddie.chunkclaims.client;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.claim.TrustLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

/**
 * How claims look, shared by the claims map and the JourneyMap overlays so a claim looks and
 * reads the same in both.
 */
public final class ClaimStyle {

    /** Fill opacity for claims you own or are trusted on. */
    public static final float FILL_RELEVANT = 0.35f;
    /** Fill opacity for everyone else's claims. */
    public static final float FILL_OTHER = 0.2f;
    public static final float FILL_SELECTED = 0.5f;

    public static final float OUTLINE_RELEVANT = 0.95f;
    public static final float OUTLINE_OTHER = 0.6f;

    /** Kept-loaded chunks get an amber inner border. Not in the claim palette, so it can't be mistaken for one. */
    public static final int LOADED_COLOR = 0xFFC107;

    private ClaimStyle() {
    }

    public static boolean isRelevant(Claim claim) {
        return claim.isOwner(ClientClaimCache.self()) || claim.trustOf(ClientClaimCache.self()) != null;
    }

    public static float fillOpacity(Claim claim, boolean selected) {
        return selected ? FILL_SELECTED : isRelevant(claim) ? FILL_RELEVANT : FILL_OTHER;
    }

    public static float outlineOpacity(Claim claim) {
        return isRelevant(claim) ? OUTLINE_RELEVANT : OUTLINE_OTHER;
    }

    public static int outlineColor(Claim claim) {
        return ClaimColors.lighten(claim.getColor(), 0.3f);
    }

    /** Kept-loaded markers are only shown to people who can change them. */
    public static boolean showLoaded(Claim claim, long packedChunk) {
        return claim.isChunkLoaded(packedChunk) && ClientClaimCache.canManage(claim);
    }

    public static Component name(Claim claim) {
        return Component.literal(claim.getName()).withStyle(style -> style.withColor(claim.getColor()));
    }

    /** The hover text for a claimed chunk. */
    public static List<Component> tooltip(Claim claim, ChunkPos pos) {
        List<Component> lines = new ArrayList<>();
        lines.add(name(claim));
        lines.add(Component.translatable("gui.chunkclaims.tooltip.owner", claim.getOwnerName()).withStyle(ChatFormatting.GRAY));
        lines.add(access(claim).copy().withStyle(ChatFormatting.GRAY));
        if (showLoaded(claim, pos.toLong())) {
            lines.add(Component.translatable("gui.chunkclaims.tooltip.loaded").withColor(LOADED_COLOR));
        }
        return lines;
    }

    /** "You own this", "Trusted: Build" or "Visitor". */
    public static Component access(Claim claim) {
        if (claim.isOwner(ClientClaimCache.self())) {
            return Component.translatable("gui.chunkclaims.tooltip.yours");
        }
        TrustLevel trust = claim.trustOf(ClientClaimCache.self());
        return trust == null
                ? Component.translatable("gui.chunkclaims.tooltip.visitor")
                : Component.translatable("gui.chunkclaims.tooltip.trusted", trust.displayName());
    }

    /** ARGB with the given opacity. */
    public static int argb(int rgb, float opacity) {
        return (Math.round(opacity * 255f) << 24) | (rgb & 0xFFFFFF);
    }
}
