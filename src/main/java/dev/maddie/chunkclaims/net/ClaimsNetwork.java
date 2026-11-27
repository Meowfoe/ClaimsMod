package dev.maddie.chunkclaims.net;

import dev.maddie.chunkclaims.client.ClientPacketHandler;
import dev.maddie.chunkclaims.net.payload.BudgetPayload;
import dev.maddie.chunkclaims.net.payload.ClaimChunkPayload;
import dev.maddie.chunkclaims.net.payload.ClaimEditPayload;
import dev.maddie.chunkclaims.net.payload.ClaimFeedbackPayload;
import dev.maddie.chunkclaims.net.payload.OpenClaimsScreenPayload;
import dev.maddie.chunkclaims.net.payload.RemoveClaimPayload;
import dev.maddie.chunkclaims.net.payload.RequestSyncPayload;
import dev.maddie.chunkclaims.net.payload.SyncClaimsPayload;
import dev.maddie.chunkclaims.net.payload.UpsertClaimPayload;
import dev.maddie.chunkclaims.server.ClaimManager;
import dev.maddie.chunkclaims.server.ClaimResult;
import dev.maddie.chunkclaims.server.ClaimSync;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.UUID;

public final class ClaimsNetwork {

    /** Bump when any payload format changes. */
    private static final String VERSION = "3";

    private ClaimsNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);

        // The client handlers go through methods on this class so ClientPacketHandler is
        // never loaded on a dedicated server.
        registrar.playToClient(SyncClaimsPayload.TYPE, SyncClaimsPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.sync(payload);
            }
        });
        registrar.playToClient(UpsertClaimPayload.TYPE, UpsertClaimPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.upsert(payload);
            }
        });
        registrar.playToClient(RemoveClaimPayload.TYPE, RemoveClaimPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.remove(payload);
            }
        });
        registrar.playToClient(BudgetPayload.TYPE, BudgetPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.budget(payload);
            }
        });
        registrar.playToClient(ClaimFeedbackPayload.TYPE, ClaimFeedbackPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.feedback(payload);
            }
        });
        registrar.playToClient(OpenClaimsScreenPayload.TYPE, OpenClaimsScreenPayload.STREAM_CODEC, (payload, context) -> {
            if (isClient()) {
                ClientPacketHandler.openScreen();
            }
        });

        registrar.playToServer(ClaimChunkPayload.TYPE, ClaimChunkPayload.STREAM_CODEC, ClaimsNetwork::handleChunkAction);
        registrar.playToServer(ClaimEditPayload.TYPE, ClaimEditPayload.STREAM_CODEC, ClaimsNetwork::handleEdit);
        registrar.playToServer(RequestSyncPayload.TYPE, RequestSyncPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                ClaimSync.sendFullSync(player);
            }
        });
    }

    private static boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    private static void handleChunkAction(ClaimChunkPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.getServer() == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        var dimension = player.level().dimension();
        ChunkPos pos = payload.pos();
        ClaimResult result = switch (payload.action()) {
            case CLAIM -> ClaimManager.claim(server, player, dimension, pos, payload.preferredClaim().orElse(null));
            case UNCLAIM -> ClaimManager.unclaim(server, player, dimension, pos);
            case KEEP_LOADED -> ClaimManager.setChunkLoaded(server, player, dimension, pos, true);
            case STOP_LOADING -> ClaimManager.setChunkLoaded(server, player, dimension, pos, false);
        };
        ClaimSync.sendFeedback(player, result);
    }

    private static void handleEdit(ClaimEditPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.getServer() == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        UUID claimId = payload.claimId();

        if (payload.edit() == ClaimEditPayload.Edit.ADD_MEMBER) {
            payload.trustLevel().ifPresent(level -> ClaimManager.addMember(server, player, claimId, payload.text(), level,
                    result -> ClaimSync.sendFeedback(player, result)));
            return;
        }

        ClaimResult result = switch (payload.edit()) {
            case RENAME -> ClaimManager.rename(server, player, claimId, payload.text());
            case SET_COLOR -> ClaimManager.setColor(server, player, claimId, payload.number());
            case ALLOW_FLAG, PROTECT_FLAG -> payload.flag()
                    .map(flag -> ClaimManager.setFlag(server, player, claimId, flag, payload.edit() == ClaimEditPayload.Edit.ALLOW_FLAG))
                    .orElse(null);
            case SET_MEMBER_LEVEL -> payload.member().isPresent() && payload.trustLevel().isPresent()
                    ? ClaimManager.setMemberLevel(server, player, claimId, payload.member().get(), payload.trustLevel().get())
                    : null;
            case REMOVE_MEMBER -> payload.member()
                    .map(member -> ClaimManager.removeMember(server, player, claimId, member))
                    .orElse(null);
            case DELETE -> ClaimManager.delete(server, player, claimId);
            case ADD_MEMBER -> null;
        };
        if (result != null) {
            ClaimSync.sendFeedback(player, result);
        }
    }
}
