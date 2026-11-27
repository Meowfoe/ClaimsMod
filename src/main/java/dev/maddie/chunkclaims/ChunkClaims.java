package dev.maddie.chunkclaims;

import dev.maddie.chunkclaims.net.ClaimsNetwork;
import dev.maddie.chunkclaims.server.ChunkLoader;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ChunkClaims.MOD_ID)
public class ChunkClaims {

    public static final String MOD_ID = "chunkclaims";
    public static final Logger LOGGER = LoggerFactory.getLogger("ChunkClaims");

    public ChunkClaims(IEventBus modBus, ModContainer container) {
        modBus.addListener(ClaimsNetwork::register);
        modBus.addListener(ChunkLoader::registerTickets);
        container.registerConfig(ModConfig.Type.SERVER, ClaimsConfig.SPEC);
    }
}
