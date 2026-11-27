package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Every claim in the receiver's dimension. Sent on login, on dimension change and when the
 * claims screen opens. {@code admin} only decides what the GUI offers; the server checks
 * every request again.
 */
public record SyncClaimsPayload(ResourceKey<Level> dimension, List<Claim> claims, BudgetPayload budget, boolean admin)
        implements CustomPacketPayload {

    public static final Type<SyncClaimsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "sync_claims"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncClaimsPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), SyncClaimsPayload::dimension,
            Claim.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncClaimsPayload::claims,
            BudgetPayload.STREAM_CODEC, SyncClaimsPayload::budget,
            ByteBufCodecs.BOOL, SyncClaimsPayload::admin,
            SyncClaimsPayload::new);

    @Override
    public Type<SyncClaimsPayload> type() {
        return TYPE;
    }
}
