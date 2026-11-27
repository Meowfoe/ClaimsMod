package dev.maddie.chunkclaims.server;

import dev.maddie.chunkclaims.ClaimsConfig;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimStore;
import dev.maddie.chunkclaims.net.payload.BudgetPayload;
import dev.maddie.chunkclaims.net.payload.ClaimFeedbackPayload;
import dev.maddie.chunkclaims.net.payload.RemoveClaimPayload;
import dev.maddie.chunkclaims.net.payload.SyncClaimsPayload;
import dev.maddie.chunkclaims.net.payload.UpsertClaimPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Sends claim state to clients. Claims are public (everyone sees them on the map), so changes
 * go to everyone in the claim's dimension; budgets only go to the owner.
 */
public final class ClaimSync {

    private ClaimSync() {
    }

    public static void sendFullSync(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ResourceKey<Level> dimension = player.level().dimension();
        PacketDistributor.sendToPlayer(player, new SyncClaimsPayload(
                dimension,
                ClaimStore.get(server).getClaimsIn(dimension),
                budgetOf(server, player.getUUID()),
                ClaimManager.canAdminister(player)));
    }

    public static void claimChanged(MinecraftServer server, Claim claim) {
        ServerLevel level = server.getLevel(claim.getDimension());
        if (level != null) {
            PacketDistributor.sendToPlayersInDimension(level, new UpsertClaimPayload(claim));
        }
        sendBudget(server, claim.getOwner());
    }

    public static void claimRemoved(MinecraftServer server, Claim claim) {
        ServerLevel level = server.getLevel(claim.getDimension());
        if (level != null) {
            PacketDistributor.sendToPlayersInDimension(level, new RemoveClaimPayload(claim.getId()));
        }
        sendBudget(server, claim.getOwner());
    }

    public static void sendFeedback(ServerPlayer player, ClaimResult result) {
        PacketDistributor.sendToPlayer(player, new ClaimFeedbackPayload(result.success(), result.message()));
    }

    private static void sendBudget(MinecraftServer server, UUID owner) {
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player != null) {
            PacketDistributor.sendToPlayer(player, budgetOf(server, owner));
        }
    }

    private static BudgetPayload budgetOf(MinecraftServer server, UUID player) {
        ClaimStore store = ClaimStore.get(server);
        return new BudgetPayload(
                store.countChunks(player),
                ClaimsConfig.MAX_CHUNKS_PER_PLAYER.get(),
                store.countLoadedChunks(player),
                ClaimsConfig.MAX_LOADED_CHUNKS_PER_PLAYER.get());
    }
}
