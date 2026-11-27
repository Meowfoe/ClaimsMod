package dev.maddie.chunkclaims.client;

import dev.maddie.chunkclaims.client.gui.ClaimsScreen;
import dev.maddie.chunkclaims.client.gui.FeedbackTarget;
import dev.maddie.chunkclaims.net.payload.BudgetPayload;
import dev.maddie.chunkclaims.net.payload.ClaimFeedbackPayload;
import dev.maddie.chunkclaims.net.payload.RemoveClaimPayload;
import dev.maddie.chunkclaims.net.payload.SyncClaimsPayload;
import dev.maddie.chunkclaims.net.payload.UpsertClaimPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

/** Client side of the server's packets. Only ever loaded on the client. */
public final class ClientPacketHandler {

    private ClientPacketHandler() {
    }

    public static void sync(SyncClaimsPayload payload) {
        ClientClaimCache.replaceAll(payload.dimension(), payload.claims(), payload.budget(), payload.admin());
    }

    public static void upsert(UpsertClaimPayload payload) {
        ClientClaimCache.upsert(payload.claim());
    }

    public static void remove(RemoveClaimPayload payload) {
        ClientClaimCache.remove(payload.claimId());
    }

    public static void budget(BudgetPayload payload) {
        ClientClaimCache.setBudget(payload);
    }

    public static void openScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.screen == null) {
            minecraft.setScreen(new ClaimsScreen(null));
        }
    }

    /** Shown inside the claims screens if one is open, otherwise above the hotbar. */
    public static void feedback(ClaimFeedbackPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof FeedbackTarget target) {
            target.showFeedback(payload.message(), payload.success());
        } else if (minecraft.player != null) {
            minecraft.player.displayClientMessage(payload.message().copy()
                    .withStyle(payload.success() ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        }
    }
}
