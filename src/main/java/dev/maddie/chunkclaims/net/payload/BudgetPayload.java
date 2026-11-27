package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The receiving player's chunk and loaded-chunk allowance. */
public record BudgetPayload(int used, int limit, int loadedUsed, int loadedLimit) implements CustomPacketPayload {

    public static final BudgetPayload EMPTY = new BudgetPayload(0, 0, 0, 0);

    public static final Type<BudgetPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "budget"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BudgetPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BudgetPayload::used,
            ByteBufCodecs.VAR_INT, BudgetPayload::limit,
            ByteBufCodecs.VAR_INT, BudgetPayload::loadedUsed,
            ByteBufCodecs.VAR_INT, BudgetPayload::loadedLimit,
            BudgetPayload::new);

    @Override
    public Type<BudgetPayload> type() {
        return TYPE;
    }
}
