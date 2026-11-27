package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sent by /claims to open the claims screen. */
public record OpenClaimsScreenPayload() implements CustomPacketPayload {

    public static final OpenClaimsScreenPayload INSTANCE = new OpenClaimsScreenPayload();

    public static final Type<OpenClaimsScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "open_screen"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenClaimsScreenPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<OpenClaimsScreenPayload> type() {
        return TYPE;
    }
}
