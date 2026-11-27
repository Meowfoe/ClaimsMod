package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** A claim in the receiver's dimension was deleted. */
public record RemoveClaimPayload(UUID claimId) implements CustomPacketPayload {

    public static final Type<RemoveClaimPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "remove_claim"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RemoveClaimPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, RemoveClaimPayload::claimId,
            RemoveClaimPayload::new);

    @Override
    public Type<RemoveClaimPayload> type() {
        return TYPE;
    }
}
