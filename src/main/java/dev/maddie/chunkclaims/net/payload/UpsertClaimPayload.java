package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** A claim in the receiver's dimension was created or changed. */
public record UpsertClaimPayload(Claim claim) implements CustomPacketPayload {

    public static final Type<UpsertClaimPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "upsert_claim"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpsertClaimPayload> STREAM_CODEC = StreamCodec.composite(
            Claim.STREAM_CODEC, UpsertClaimPayload::claim,
            UpsertClaimPayload::new);

    @Override
    public Type<UpsertClaimPayload> type() {
        return TYPE;
    }
}
