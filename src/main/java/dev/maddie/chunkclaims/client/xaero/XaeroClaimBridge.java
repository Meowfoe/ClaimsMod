package dev.maddie.chunkclaims.client.xaero;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import net.neoforged.fml.ModList;
import xaero.common.XaeroMinimapSession;
import xaero.map.WorldMapSession;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Syncs {@link ClientClaimCache} updates into {@link XaeroClaimSnapshot} and triggers highlight refreshes
 * in Xaero's World Map and Minimap when installed. Separate helper classes guard optional Xaero types.
 */
public final class XaeroClaimBridge {

    private static final AtomicInteger VERSION = new AtomicInteger(1);
    private static volatile XaeroClaimSnapshot snapshot = XaeroClaimSnapshot.EMPTY;
    private static boolean registered;

    private XaeroClaimBridge() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientClaimCache.addListener(XaeroClaimBridge::onClaimsChanged);
        onClaimsChanged();
    }

    public static XaeroClaimSnapshot snapshot() {
        return snapshot;
    }

    public static void onClaimsChanged() {
        snapshot = XaeroClaimSnapshot.fromCache(VERSION.incrementAndGet());
        ModList mods = ModList.get();
        if (mods.isLoaded("xaeroworldmap")) {
            try {
                WorldMapRefresh.clearCaches();
            } catch (Throwable error) {
                ChunkClaims.LOGGER.warn("Couldn't refresh Xaero World Map claim highlights", error);
            }
        }
        if (mods.isLoaded("xaerominimap") || mods.isLoaded("xaerobetterpvp")) {
            try {
                MinimapRefresh.requestRefresh();
            } catch (Throwable error) {
                ChunkClaims.LOGGER.warn("Couldn't refresh Xaero Minimap claim highlights", error);
            }
        }
    }

    private static final class WorldMapRefresh {
        static void clearCaches() {
            WorldMapSession session = WorldMapSession.getCurrentSession();
            if (session != null && session.getMapProcessor() != null && session.getMapProcessor().getMapWorld() != null) {
                session.getMapProcessor().getMapWorld().clearAllCachedHighlightHashes();
            }
        }
    }

    private static final class MinimapRefresh {
        static void requestRefresh() {
            XaeroMinimapSession session = XaeroMinimapSession.getCurrentSession();
            if (session != null && session.getMinimapProcessor() != null && session.getMinimapProcessor().getMinimapWriter() != null) {
                var handler = session.getMinimapProcessor().getMinimapWriter().getDimensionHighlightHandler();
                if (handler != null) {
                    handler.requestRefresh();
                }
            }
        }
    }
}
