package dev.maddie.chunkclaims.net.payload;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.ClaimFlag;
import dev.maddie.chunkclaims.claim.TrustLevel;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.UUID;

/**
 * An edit to one claim from the GUI. Which fields matter depends on the edit, so build these
 * with the factory methods.
 */
public record ClaimEditPayload(UUID claimId, Edit edit, String text, int number, Optional<UUID> member)
        implements CustomPacketPayload {

    public enum Edit {
        RENAME,
        SET_COLOR,
        ALLOW_FLAG,
        PROTECT_FLAG,
        ADD_MEMBER,
        SET_MEMBER_LEVEL,
        REMOVE_MEMBER,
        DELETE
    }

    public static final Type<ClaimEditPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "claim_edit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimEditPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ClaimEditPayload::claimId,
            ByteBufCodecs.idMapper(index -> Edit.values()[index], Edit::ordinal), ClaimEditPayload::edit,
            ByteBufCodecs.stringUtf8(64), ClaimEditPayload::text,
            ByteBufCodecs.INT, ClaimEditPayload::number,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), ClaimEditPayload::member,
            ClaimEditPayload::new);

    public static ClaimEditPayload rename(UUID claimId, String name) {
        return new ClaimEditPayload(claimId, Edit.RENAME, name, 0, Optional.empty());
    }

    public static ClaimEditPayload setColor(UUID claimId, int rgb) {
        return new ClaimEditPayload(claimId, Edit.SET_COLOR, "", rgb, Optional.empty());
    }

    public static ClaimEditPayload setFlag(UUID claimId, ClaimFlag flag, boolean allowed) {
        return new ClaimEditPayload(claimId, allowed ? Edit.ALLOW_FLAG : Edit.PROTECT_FLAG, "", flag.ordinal(), Optional.empty());
    }

    public static ClaimEditPayload addMember(UUID claimId, String playerName, TrustLevel level) {
        return new ClaimEditPayload(claimId, Edit.ADD_MEMBER, playerName, level.ordinal(), Optional.empty());
    }

    public static ClaimEditPayload setMemberLevel(UUID claimId, UUID memberId, TrustLevel level) {
        return new ClaimEditPayload(claimId, Edit.SET_MEMBER_LEVEL, "", level.ordinal(), Optional.of(memberId));
    }

    public static ClaimEditPayload removeMember(UUID claimId, UUID memberId) {
        return new ClaimEditPayload(claimId, Edit.REMOVE_MEMBER, "", 0, Optional.of(memberId));
    }

    public static ClaimEditPayload delete(UUID claimId) {
        return new ClaimEditPayload(claimId, Edit.DELETE, "", 0, Optional.empty());
    }

    public Optional<ClaimFlag> flag() {
        ClaimFlag[] values = ClaimFlag.values();
        return number >= 0 && number < values.length ? Optional.of(values[number]) : Optional.empty();
    }

    public Optional<TrustLevel> trustLevel() {
        TrustLevel[] values = TrustLevel.values();
        return number >= 0 && number < values.length ? Optional.of(values[number]) : Optional.empty();
    }

    @Override
    public Type<ClaimEditPayload> type() {
        return TYPE;
    }
}
