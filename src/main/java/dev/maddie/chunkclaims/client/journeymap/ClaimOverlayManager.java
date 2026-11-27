package dev.maddie.chunkclaims.client.journeymap;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.DisplayType;
import journeymap.api.v2.client.display.PolygonOverlay;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Redraws the claim overlays at most once a tick after the claim cache changes. */
public class ClaimOverlayManager {

    private final IClientAPI api;
    private final ClaimMapMenu menu;
    private boolean dirty;
    private boolean mapping;

    public ClaimOverlayManager(IClientAPI api, ClaimMapMenu menu) {
        this.api = api;
        this.menu = menu;
    }

    public void markDirty() {
        dirty = true;
    }

    public void onMappingStarted() {
        mapping = true;
        dirty = true;
    }

    public void onMappingStopped() {
        mapping = false;
        clear();
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        if (dirty && mapping) {
            dirty = false;
            rebuild();
        }
    }

    private void rebuild() {
        clear();
        if (ClientClaimCache.dimension() == null || !api.playerAccepts(ChunkClaims.MOD_ID, DisplayType.Polygon)) {
            return;
        }
        for (Claim claim : ClientClaimCache.all()) {
            try {
                for (PolygonOverlay overlay : ClaimOverlayFactory.build(claim, menu.listenerFor(claim.getId()))) {
                    api.show(overlay);
                }
            } catch (Exception error) {
                ChunkClaims.LOGGER.warn("Couldn't draw claim {} on JourneyMap", claim.getName(), error);
            }
        }
    }

    private void clear() {
        try {
            api.removeAll(ChunkClaims.MOD_ID, DisplayType.Polygon);
        } catch (Exception error) {
            ChunkClaims.LOGGER.warn("Couldn't clear claim overlays", error);
        }
    }
}
