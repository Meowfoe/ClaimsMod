package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Asks the server for a full resync. Sent when the claims screen opens. */
public record RequestSyncPayload() implements CustomPacketPayload {

    public static final RequestSyncPayload INSTANCE = new RequestSyncPayload();

    public static final Type<RequestSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "request_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestSyncPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<RequestSyncPayload> type() {
        return TYPE;
    }
}
