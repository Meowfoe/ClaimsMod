package dev.maddie.chunkclaims.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.client.xaero.XaeroClaimBridge;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ChunkClaims.MOD_ID, value = Dist.CLIENT)
public final class ClaimsClient {

    public static final KeyMapping OPEN_CLAIMS = new KeyMapping(
            "key.chunkclaims.open",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N,
            "key.categories.chunkclaims");

    private ClaimsClient() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_CLAIMS);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ModList mods = ModList.get();
        if (mods.isLoaded("xaeroworldmap") || mods.isLoaded("xaerominimap") || mods.isLoaded("xaerobetterpvp")) {
            XaeroClaimBridge.register();
        }
    }
}
