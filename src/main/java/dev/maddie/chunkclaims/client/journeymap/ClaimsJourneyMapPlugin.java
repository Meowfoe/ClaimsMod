package dev.maddie.chunkclaims.client.journeymap;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.event.MappingEvent;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;
import journeymap.api.v2.common.event.FullscreenEventRegistry;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Found and created by JourneyMap. Nothing else in the mod refers to this package, so none
 * of it loads when JourneyMap isn't installed.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class ClaimsJourneyMapPlugin implements IClientPlugin {

    @Override
    public String getModId() {
        return ChunkClaims.MOD_ID;
    }

    @Override
    public void initialize(IClientAPI api) {
        ClaimMapMenu menu = new ClaimMapMenu(api);
        ClaimOverlayManager overlays = new ClaimOverlayManager(api, menu);

        ClientEventRegistry.MAPPING_EVENT.subscribe(ChunkClaims.MOD_ID, event -> {
            if (event.getStage() == MappingEvent.Stage.MAPPING_STARTED) {
                overlays.onMappingStarted();
            } else {
                overlays.onMappingStopped();
            }
        });
        FullscreenEventRegistry.FULLSCREEN_MAP_CLICK_EVENT.subscribe(ChunkClaims.MOD_ID, menu::rememberMouse);
        FullscreenEventRegistry.FULLSCREEN_MAP_MOVE_EVENT.subscribe(ChunkClaims.MOD_ID, menu::rememberMouse);
        FullscreenEventRegistry.FULLSCREEN_POPUP_MENU_EVENT.subscribe(ChunkClaims.MOD_ID, menu::onPopupMenu);

        ClientClaimCache.addListener(overlays::markDirty);
        NeoForge.EVENT_BUS.register(overlays);
    }
}
