package dev.maddie.chunkclaims.claim;

import dev.maddie.chunkclaims.ChunkClaims;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * All claims on the server, saved in the overworld's data folder. Only the claims are
 * saved; the lookup maps are rebuilt on load.
 */
public class ClaimStore extends SavedData {

    private static final String DATA_NAME = ChunkClaims.MOD_ID + "_claims";

    private final Map<UUID, Claim> claims = new HashMap<>();
    private final Map<ResourceKey<Level>, Long2ObjectMap<Claim>> byChunk = new HashMap<>();
    private final Map<UUID, Set<UUID>> byOwner = new HashMap<>();

    /**
     * 1.0.0 kept chunks loaded with vanilla /forceload. Later versions use their own tickets,
     * and this records that the old forced chunks have been handed back.
     */
    private boolean legacyForceloadCleared = true;

    public static ClaimStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ClaimStore::new, ClaimStore::load), DATA_NAME);
    }

    // Lookups

    public Collection<Claim> allClaims() {
        return Collections.unmodifiableCollection(claims.values());
    }

    @Nullable
    public Claim getClaim(UUID id) {
        return claims.get(id);
    }

    @Nullable
    public Claim getClaimAt(ResourceKey<Level> dimension, long packedChunk) {
        Long2ObjectMap<Claim> index = byChunk.get(dimension);
        return index == null ? null : index.get(packedChunk);
    }

    @Nullable
    public Claim getClaimAt(ResourceKey<Level> dimension, BlockPos pos) {
        return getClaimAt(dimension, ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
    }

    public List<Claim> getClaimsOf(UUID owner) {
        Set<UUID> ids = byOwner.get(owner);
        if (ids == null) {
            return List.of();
        }
        List<Claim> result = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            result.add(claims.get(id));
        }
        return result;
    }

    public List<Claim> getClaimsIn(ResourceKey<Level> dimension) {
        List<Claim> result = new ArrayList<>();
        for (Claim claim : claims.values()) {
            if (claim.getDimension().equals(dimension)) {
                result.add(claim);
            }
        }
        return result;
    }

    /** Chunks claimed by {@code owner} in every dimension. */
    public int countChunks(UUID owner) {
        int total = 0;
        for (Claim claim : getClaimsOf(owner)) {
            total += claim.getChunkCount();
        }
        return total;
    }

    public int countLoadedChunks(UUID owner) {
        int total = 0;
        for (Claim claim : getClaimsOf(owner)) {
            total += claim.getLoadedChunkCount();
        }
        return total;
    }

    // Changes

    public void addClaim(Claim claim) {
        claims.put(claim.getId(), claim);
        byOwner.computeIfAbsent(claim.getOwner(), key -> new LinkedHashSet<>()).add(claim.getId());
        Long2ObjectMap<Claim> index = indexFor(claim.getDimension());
        LongIterator iterator = claim.getChunks().iterator();
        while (iterator.hasNext()) {
            index.put(iterator.nextLong(), claim);
        }
        setDirty();
    }

    public void removeClaim(Claim claim) {
        claims.remove(claim.getId());
        Set<UUID> owned = byOwner.get(claim.getOwner());
        if (owned != null) {
            owned.remove(claim.getId());
            if (owned.isEmpty()) {
                byOwner.remove(claim.getOwner());
            }
        }
        Long2ObjectMap<Claim> index = indexFor(claim.getDimension());
        LongIterator iterator = claim.getChunks().iterator();
        while (iterator.hasNext()) {
            index.remove(iterator.nextLong(), claim);
        }
        setDirty();
    }

    public void addChunk(Claim claim, long packedChunk) {
        claim.addChunk(packedChunk);
        indexFor(claim.getDimension()).put(packedChunk, claim);
        setDirty();
    }

    public void removeChunk(Claim claim, long packedChunk) {
        claim.removeChunk(packedChunk);
        indexFor(claim.getDimension()).remove(packedChunk, claim);
        setDirty();
    }

    /** Refreshes cached names after someone renames their account. Returns the claims touched. */
    public List<Claim> updatePlayerName(UUID player, String name) {
        List<Claim> changed = new ArrayList<>();
        for (Claim claim : claims.values()) {
            boolean touched = false;
            if (claim.isOwner(player) && !claim.getOwnerName().equals(name)) {
                claim.setOwnerName(name);
                touched = true;
            }
            ClaimMember member = claim.getMember(player);
            if (member != null && !member.name().equals(name)) {
                claim.putMember(member.withName(name));
                touched = true;
            }
            if (touched) {
                changed.add(claim);
            }
        }
        if (!changed.isEmpty()) {
            setDirty();
        }
        return changed;
    }

    public boolean isLegacyForceloadCleared() {
        return legacyForceloadCleared;
    }

    public void markLegacyForceloadCleared() {
        legacyForceloadCleared = true;
        setDirty();
    }

    private Long2ObjectMap<Claim> indexFor(ResourceKey<Level> dimension) {
        return byChunk.computeIfAbsent(dimension, key -> new Long2ObjectOpenHashMap<>());
    }

    // Saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Claim claim : claims.values()) {
            list.add(claim.save());
        }
        tag.put("Claims", list);
        tag.putBoolean("TicketsMigrated", legacyForceloadCleared);
        return tag;
    }

    private static ClaimStore load(CompoundTag tag, HolderLookup.Provider registries) {
        ClaimStore store = new ClaimStore();
        ListTag list = tag.getList("Claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Claim claim = Claim.load(list.getCompound(i));
            if (claim == null) {
                ChunkClaims.LOGGER.warn("Skipping a saved claim with an invalid dimension");
            } else if (!claim.isEmpty()) {
                store.addClaim(claim);
            }
        }
        // Worlds without any claims yet have nothing to migrate.
        store.legacyForceloadCleared = tag.getBoolean("TicketsMigrated") || store.claims.isEmpty();
        store.setDirty(false);
        return store;
    }
}
