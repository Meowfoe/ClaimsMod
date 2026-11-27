package dev.maddie.chunkclaims.claim;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** A trusted player. The name is only cached for display, the UUID is what counts. */
public record ClaimMember(UUID id, String name, TrustLevel level) {

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimMember> STREAM_CODEC = StreamCodec.of(
            (buf, member) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, member.id());
                ByteBufCodecs.stringUtf8(48).encode(buf, member.name());
                buf.writeEnum(member.level());
            },
            buf -> new ClaimMember(
                    UUIDUtil.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.stringUtf8(48).decode(buf),
                    buf.readEnum(TrustLevel.class)));

    public ClaimMember withLevel(TrustLevel newLevel) {
        return new ClaimMember(id, name, newLevel);
    }

    public ClaimMember withName(String newName) {
        return new ClaimMember(id, newName, level);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Level", level.getSerializedName());
        return tag;
    }

    public static ClaimMember load(CompoundTag tag) {
        return new ClaimMember(
                tag.getUUID("Id"),
                tag.getString("Name"),
                TrustLevel.byName(tag.getString("Level"), TrustLevel.ACCESS));
    }
}
