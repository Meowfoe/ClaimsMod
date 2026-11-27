package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The result of something the player asked for from the GUI or the map. */
public record ClaimFeedbackPayload(boolean success, Component message) implements CustomPacketPayload {

    public static final Type<ClaimFeedbackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimFeedbackPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ClaimFeedbackPayload::success,
            ComponentSerialization.STREAM_CODEC, ClaimFeedbackPayload::message,
            ClaimFeedbackPayload::new);

    @Override
    public Type<ClaimFeedbackPayload> type() {
        return TYPE;
    }
}
