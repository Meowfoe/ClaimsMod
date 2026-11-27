package dev.maddie.chunkclaims.claim;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A named group of chunks in one dimension with one owner and one set of permissions.
 *
 * <p>Chunks are added through {@link ClaimStore} so the chunk index stays in sync; don't
 * touch {@link #chunks} directly on the server.
 */
public class Claim {

    public static final int MAX_NAME_LENGTH = 32;

    private final UUID id;
    private final UUID owner;
    private String ownerName;
    private final ResourceKey<Level> dimension;
    private String name;
    private int color;

    private final LongSet chunks = new LongOpenHashSet();
    /** Chunks kept loaded. Always a subset of {@link #chunks}. */
    private final LongSet loadedChunks = new LongOpenHashSet();
    /** Flags that have been switched to allowed. Anything missing is protected. */
    private final EnumSet<ClaimFlag> allowed = EnumSet.noneOf(ClaimFlag.class);
    private final Map<UUID, ClaimMember> members = new LinkedHashMap<>();

    public Claim(UUID id, UUID owner, String ownerName, ResourceKey<Level> dimension, String name, int color) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.dimension = dimension;
        this.name = name;
        this.color = color & 0xFFFFFF;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwner() {
        return owner;
    }

    public boolean isOwner(@Nullable UUID player) {
        return owner.equals(player);
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getColor() {
        return color;
    }

    public void setColor(int color) {
        this.color = color & 0xFFFFFF;
    }

    // Chunks

    public LongSet getChunks() {
        return chunks;
    }

    public int getChunkCount() {
        return chunks.size();
    }

    public boolean containsChunk(long packed) {
        return chunks.contains(packed);
    }

    public boolean isEmpty() {
        return chunks.isEmpty();
    }

    void addChunk(long packed) {
        chunks.add(packed);
    }

    void removeChunk(long packed) {
        chunks.remove(packed);
        loadedChunks.remove(packed);
    }

    /** The north-west-most chunk. Used to centre the map on a claim and for /claims list. */
    public ChunkPos anchorChunk() {
        ChunkPos best = null;
        LongIterator iterator = chunks.iterator();
        while (iterator.hasNext()) {
            ChunkPos pos = new ChunkPos(iterator.nextLong());
            if (best == null || pos.z < best.z || (pos.z == best.z && pos.x < best.x)) {
                best = pos;
            }
        }
        return best == null ? ChunkPos.ZERO : best;
    }

    // Loaded chunks

    public LongSet getLoadedChunks() {
        return loadedChunks;
    }

    public int getLoadedChunkCount() {
        return loadedChunks.size();
    }

    public boolean isChunkLoaded(long packed) {
        return loadedChunks.contains(packed);
    }

    public void setChunkLoaded(long packed, boolean loaded) {
        if (!loaded) {
            loadedChunks.remove(packed);
        } else if (chunks.contains(packed)) {
            loadedChunks.add(packed);
        }
    }

    // Flags

    public boolean isAllowed(ClaimFlag flag) {
        return allowed.contains(flag);
    }

    public void setAllowed(ClaimFlag flag, boolean value) {
        if (value) {
            allowed.add(flag);
        } else {
            allowed.remove(flag);
        }
    }

    /**
     * Whether {@code player} may do what {@code flag} covers here. Rule flags such as PvP
     * ignore who is asking.
     */
    public boolean allows(@Nullable UUID player, ClaimFlag flag) {
        if (allowed.contains(flag)) {
            return true;
        }
        TrustLevel required = flag.requiredTrust();
        if (required == null) {
            return false;
        }
        if (isOwner(player)) {
            return true;
        }
        TrustLevel trust = trustOf(player);
        return trust != null && trust.atLeast(required);
    }

    public boolean canManage(@Nullable UUID player) {
        if (isOwner(player)) {
            return true;
        }
        TrustLevel trust = trustOf(player);
        return trust != null && trust.atLeast(TrustLevel.MANAGE);
    }

    // Members

    @Nullable
    public TrustLevel trustOf(@Nullable UUID player) {
        ClaimMember member = player == null ? null : members.get(player);
        return member == null ? null : member.level();
    }

    public Map<UUID, ClaimMember> getMembers() {
        return members;
    }

    @Nullable
    public ClaimMember getMember(UUID player) {
        return members.get(player);
    }

    public void putMember(ClaimMember member) {
        members.put(member.id(), member);
    }

    public void removeMember(UUID player) {
        members.remove(player);
    }

    /** Highest level first, then by name. */
    public List<ClaimMember> getSortedMembers() {
        List<ClaimMember> list = new ArrayList<>(members.values());
        list.sort(Comparator.comparing(ClaimMember::level).reversed()
                .thenComparing(ClaimMember::name, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    // Saving and syncing

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putString("Dimension", dimension.location().toString());
        tag.putString("Name", name);
        tag.putInt("Color", color);
        tag.putLongArray("Chunks", chunks.toLongArray());
        tag.putLongArray("LoadedChunks", loadedChunks.toLongArray());

        CompoundTag flagTag = new CompoundTag();
        for (ClaimFlag flag : allowed) {
            flagTag.putBoolean(flag.getName(), true);
        }
        tag.put("Flags", flagTag);

        ListTag memberTag = new ListTag();
        for (ClaimMember member : members.values()) {
            memberTag.add(member.save());
        }
        tag.put("Members", memberTag);
        return tag;
    }

    @Nullable
    public static Claim load(CompoundTag tag) {
        ResourceLocation dimensionId = ResourceLocation.tryParse(tag.getString("Dimension"));
        if (dimensionId == null) {
            return null;
        }
        Claim claim = new Claim(
                tag.getUUID("Id"),
                tag.getUUID("Owner"),
                tag.getString("OwnerName"),
                ResourceKey.create(Registries.DIMENSION, dimensionId),
                tag.getString("Name"),
                tag.getInt("Color"));

        for (long packed : tag.getLongArray("Chunks")) {
            claim.chunks.add(packed);
        }
        for (long packed : tag.getLongArray("LoadedChunks")) {
            claim.setChunkLoaded(packed, true);
        }

        CompoundTag flagTag = tag.getCompound("Flags");
        for (String key : flagTag.getAllKeys()) {
            ClaimFlag flag = ClaimFlag.byName(key);
            if (flag != null) {
                claim.setAllowed(flag, flagTag.getBoolean(key));
            }
        }

        ListTag memberTag = tag.getList("Members", Tag.TAG_COMPOUND);
        for (int i = 0; i < memberTag.size(); i++) {
            claim.putMember(ClaimMember.load(memberTag.getCompound(i)));
        }
        return claim;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, Claim> STREAM_CODEC = StreamCodec.of(
            (buf, claim) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, claim.id);
                UUIDUtil.STREAM_CODEC.encode(buf, claim.owner);
                ByteBufCodecs.stringUtf8(48).encode(buf, claim.ownerName);
                buf.writeResourceKey(claim.dimension);
                ByteBufCodecs.stringUtf8(64).encode(buf, claim.name);
                buf.writeInt(claim.color);
                buf.writeLongArray(claim.chunks.toLongArray());
                buf.writeLongArray(claim.loadedChunks.toLongArray());
                buf.writeEnumSet(claim.allowed, ClaimFlag.class);
                buf.writeVarInt(claim.members.size());
                for (ClaimMember member : claim.members.values()) {
                    ClaimMember.STREAM_CODEC.encode(buf, member);
                }
            },
            buf -> {
                Claim claim = new Claim(
                        UUIDUtil.STREAM_CODEC.decode(buf),
                        UUIDUtil.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.stringUtf8(48).decode(buf),
                        buf.readResourceKey(Registries.DIMENSION),
                        ByteBufCodecs.stringUtf8(64).decode(buf),
                        buf.readInt());
                for (long packed : buf.readLongArray()) {
                    claim.chunks.add(packed);
                }
                for (long packed : buf.readLongArray()) {
                    claim.setChunkLoaded(packed, true);
                }
                claim.allowed.addAll(buf.readEnumSet(ClaimFlag.class));
                int memberCount = buf.readVarInt();
                for (int i = 0; i < memberCount; i++) {
                    claim.putMember(ClaimMember.STREAM_CODEC.decode(buf));
                }
                return claim;
            });
}
