package dev.maddie.chunkclaims.server;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimStore;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = ChunkClaims.MOD_ID)
public final class ClaimEvents {

    private ClaimEvents() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ClaimCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ChunkLoader.restore(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Pick up account renames before syncing, so the map shows the current name.
        String name = player.getGameProfile().getName();
        for (Claim claim : ClaimStore.get(player.server).updatePlayerName(player.getUUID(), name)) {
            ClaimSync.claimChanged(player.server, claim);
        }
        ClaimSync.sendFullSync(player);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ClaimSync.sendFullSync(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ClaimSync.sendFullSync(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ClaimProtection.forgetPlayer(event.getEntity().getUUID());
        ClaimManager.forgetPlayer(event.getEntity().getUUID());
    }
}
