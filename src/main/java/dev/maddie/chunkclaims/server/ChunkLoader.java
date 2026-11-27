package dev.maddie.chunkclaims.server;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimStore;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Keeps marked chunks loaded with NeoForge chunk tickets owned by the claim owner. These are
 * separate from vanilla /forceload, so the two never undo each other, and they're "ticking"
 * tickets so crops and random ticks keep going with nobody nearby.
 *
 * <p>The claims are the source of truth: saved tickets are dropped when a level loads and
 * rebuilt from the claims once the server has started.
 */
public final class ChunkLoader {

    private static final TicketController TICKETS = new TicketController(
            ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "kept_loaded"),
            (level, helper) -> {
                for (UUID owner : new ArrayList<>(helper.getEntityTickets().keySet())) {
                    helper.removeAllTickets(owner);
                }
            });

    private ChunkLoader() {
    }

    public static void registerTickets(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    public static void set(MinecraftServer server, Claim claim, long packedChunk, boolean loaded) {
        ServerLevel level = server.getLevel(claim.getDimension());
        if (level != null) {
            ChunkPos pos = new ChunkPos(packedChunk);
            TICKETS.forceChunk(level, claim.getOwner(), pos.x, pos.z, loaded, true);
        }
    }

    /** Drops every ticket a claim holds, before the claim is deleted. */
    public static void releaseAll(MinecraftServer server, Claim claim) {
        LongIterator iterator = claim.getLoadedChunks().iterator();
        while (iterator.hasNext()) {
            set(server, claim, iterator.nextLong(), false);
        }
    }

    /** Re-creates every ticket from the saved claims. Runs once the server has started. */
    public static void restore(MinecraftServer server) {
        ClaimStore store = ClaimStore.get(server);
        boolean clearLegacy = !store.isLegacyForceloadCleared();
        int total = 0;

        for (Claim claim : store.allClaims()) {
            ServerLevel level = server.getLevel(claim.getDimension());
            if (level == null) {
                continue;
            }
            LongIterator iterator = claim.getLoadedChunks().iterator();
            while (iterator.hasNext()) {
                ChunkPos pos = new ChunkPos(iterator.nextLong());
                if (clearLegacy) {
                    // Version 1.0.0 used vanilla forced chunks for this.
                    level.setChunkForced(pos.x, pos.z, false);
                }
                TICKETS.forceChunk(level, claim.getOwner(), pos.x, pos.z, true, true);
                total++;
            }
        }

        if (clearLegacy) {
            store.markLegacyForceloadCleared();
        }
        if (total > 0) {
            ChunkClaims.LOGGER.info("Keeping {} claimed chunks loaded", total);
        }
    }
}
