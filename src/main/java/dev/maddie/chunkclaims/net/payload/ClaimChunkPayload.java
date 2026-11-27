package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.Optional;
import java.util.UUID;

/**
 * A chunk action from the claims map or JourneyMap, applied in the sender's current
 * dimension. {@code preferredClaim} is the claim selected in the GUI, used when a new chunk
 * touches more than one of the player's claims.
 */
public record ClaimChunkPayload(int chunkX, int chunkZ, Action action, Optional<UUID> preferredClaim)
        implements CustomPacketPayload {

    public enum Action {
        CLAIM,
        UNCLAIM,
        KEEP_LOADED,
        STOP_LOADING
    }

    public static final Type<ClaimChunkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "chunk_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimChunkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClaimChunkPayload::chunkX,
            ByteBufCodecs.VAR_INT, ClaimChunkPayload::chunkZ,
            ByteBufCodecs.idMapper(index -> Action.values()[index], Action::ordinal), ClaimChunkPayload::action,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), ClaimChunkPayload::preferredClaim,
            ClaimChunkPayload::new);

    public ClaimChunkPayload(ChunkPos pos, Action action, Optional<UUID> preferredClaim) {
        this(pos.x, pos.z, action, preferredClaim);
    }

    public ChunkPos pos() {
        return new ChunkPos(chunkX, chunkZ);
    }

    @Override
    public Type<ClaimChunkPayload> type() {
        return TYPE;
    }
}
