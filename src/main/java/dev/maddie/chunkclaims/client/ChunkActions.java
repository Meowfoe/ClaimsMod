package dev.maddie.chunkclaims.client;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.gui.ClaimsScreen;
import dev.maddie.chunkclaims.net.payload.ClaimChunkPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * What a player can do with a chunk. The right-click menu on the claims map and the one on
 * JourneyMap's fullscreen map are both built from {@link #forChunk}, so they always match.
 */
public final class ChunkActions {

    public record Entry(Component label, Runnable action) {
    }

    private ChunkActions() {
    }

    /**
     * @param selectedClaim the claim selected in the claims screen, if any. A newly claimed
     *                      chunk joins it when it touches more than one of your claims.
     * @param openClaim     what "Claim settings" does: select it in the screen, or open the screen.
     */
    public static List<Entry> forChunk(ChunkPos pos, @Nullable UUID selectedClaim, Consumer<Claim> openClaim) {
        List<Entry> entries = new ArrayList<>();
        Claim claim = ClientClaimCache.at(pos);

        if (claim == null) {
            entries.add(new Entry(Component.translatable("gui.chunkclaims.action.claim"), () -> claim(pos, selectedClaim)));
            return entries;
        }

        entries.add(new Entry(Component.translatable("gui.chunkclaims.action.open", claim.getName()), () -> openClaim.accept(claim)));
        if (ClientClaimCache.canManage(claim) && ClientClaimCache.budget().loadedLimit() > 0) {
            boolean loaded = claim.isChunkLoaded(pos.toLong());
            entries.add(new Entry(
                    Component.translatable(loaded ? "gui.chunkclaims.action.stop_loading" : "gui.chunkclaims.action.keep_loaded"),
                    () -> send(pos, loaded ? ClaimChunkPayload.Action.STOP_LOADING : ClaimChunkPayload.Action.KEEP_LOADED, null)));
        }
        if (ClientClaimCache.isOwnerOrAdmin(claim)) {
            entries.add(new Entry(Component.translatable("gui.chunkclaims.action.unclaim"),
                    () -> send(pos, ClaimChunkPayload.Action.UNCLAIM, null)));
        }
        return entries;
    }

    public static void claim(ChunkPos pos, @Nullable UUID selectedClaim) {
        send(pos, ClaimChunkPayload.Action.CLAIM, selectedClaim);
    }

    /**
     * Chunk requests always apply to the dimension the player is standing in, so the
     * JourneyMap menu only offers them when the map shows that dimension.
     */
    public static boolean canActIn(@Nullable ResourceKey<Level> mapDimension) {
        var player = Minecraft.getInstance().player;
        return player != null && mapDimension != null
                && mapDimension.equals(player.level().dimension())
                && mapDimension.equals(ClientClaimCache.dimension());
    }

    public static void openScreen(@Nullable Claim claim) {
        Minecraft.getInstance().setScreen(new ClaimsScreen(claim == null ? null : claim.getId()));
    }

    private static void send(ChunkPos pos, ClaimChunkPayload.Action action, @Nullable UUID preferred) {
        PacketDistributor.sendToServer(new ClaimChunkPayload(pos, action, Optional.ofNullable(preferred)));
    }
}
