package dev.maddie.chunkclaims.client;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.client.gui.ClaimBanner;
import dev.maddie.chunkclaims.client.gui.ClaimsScreen;
import dev.maddie.chunkclaims.client.gui.TerrainCache;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = ChunkClaims.MOD_ID, value = Dist.CLIENT)
public final class ClaimsClientEvents {

    private ClaimsClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        ClaimBanner.tick();
        if (minecraft.screen == null) {
            boolean pressed = false;
            while (ClaimsClient.OPEN_CLAIMS.consumeClick()) {
                pressed = true;
            }
            if (pressed) {
                minecraft.setScreen(new ClaimsScreen(null));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        ClaimBanner.render(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientClaimCache.clear();
        ClaimBanner.clear();
        TerrainCache.clear();
    }
}
