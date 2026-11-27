package dev.maddie.chunkclaims.client;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.net.payload.BudgetPayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArraySet;

/** The claims in the dimension the player is in, as last sent by the server. */
public final class ClientClaimCache {

    private static final Map<UUID, Claim> CLAIMS = new LinkedHashMap<>();
    private static final Long2ObjectMap<Claim> BY_CHUNK = new Long2ObjectOpenHashMap<>();
    private static final Collection<Runnable> LISTENERS = new CopyOnWriteArraySet<>();

    @Nullable
    private static ResourceKey<Level> dimension;
    private static BudgetPayload budget = BudgetPayload.EMPTY;
    private static boolean admin;

    private ClientClaimCache() {
    }

    /** Called after any change. Adding the same listener twice has no effect. */
    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }

    // Reading

    @Nullable
    public static ResourceKey<Level> dimension() {
        return dimension;
    }

    public static BudgetPayload budget() {
        return budget;
    }

    /** Whether the server lets this player manage other people's claims. */
    public static boolean isAdmin() {
        return admin;
    }

    public static Collection<Claim> all() {
        return CLAIMS.values();
    }

    @Nullable
    public static Claim byId(@Nullable UUID id) {
        return id == null ? null : CLAIMS.get(id);
    }

    @Nullable
    public static Claim at(ChunkPos pos) {
        return BY_CHUNK.get(pos.toLong());
    }

    @Nullable
    public static Claim at(long packedChunk) {
        return BY_CHUNK.get(packedChunk);
    }

    /** Claims the player owns or is trusted on, owned ones first, then by name. */
    public static List<Claim> relevantTo(@Nullable UUID player) {
        List<Claim> result = new ArrayList<>();
        for (Claim claim : CLAIMS.values()) {
            if (claim.isOwner(player) || claim.trustOf(player) != null) {
                result.add(claim);
            }
        }
        result.sort(Comparator.comparing((Claim claim) -> !claim.isOwner(player))
                .thenComparing(Claim::getName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    // Permission guesses for the UI. The server checks everything again.

    @Nullable
    public static UUID self() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : player.getUUID();
    }

    public static boolean canManage(Claim claim) {
        return admin || claim.canManage(self());
    }

    public static boolean isOwnerOrAdmin(Claim claim) {
        return admin || claim.isOwner(self());
    }

    // Updates from the server

    public static void replaceAll(ResourceKey<Level> newDimension, Collection<Claim> claims, BudgetPayload newBudget, boolean isAdmin) {
        dimension = newDimension;
        budget = newBudget;
        admin = isAdmin;
        CLAIMS.clear();
        BY_CHUNK.clear();
        for (Claim claim : claims) {
            index(claim);
        }
        changed();
    }

    public static void upsert(Claim claim) {
        if (!claim.getDimension().equals(dimension)) {
            return;
        }
        Claim previous = CLAIMS.get(claim.getId());
        if (previous != null) {
            unindex(previous);
        }
        index(claim);
        changed();
    }

    public static void remove(UUID claimId) {
        Claim removed = CLAIMS.remove(claimId);
        if (removed != null) {
            unindex(removed);
            changed();
        }
    }

    public static void setBudget(BudgetPayload newBudget) {
        budget = newBudget;
        changed();
    }

    public static void clear() {
        CLAIMS.clear();
        BY_CHUNK.clear();
        dimension = null;
        budget = BudgetPayload.EMPTY;
        admin = false;
        changed();
    }

    private static void index(Claim claim) {
        CLAIMS.put(claim.getId(), claim);
        LongIterator iterator = claim.getChunks().iterator();
        while (iterator.hasNext()) {
            BY_CHUNK.put(iterator.nextLong(), claim);
        }
    }

    private static void unindex(Claim claim) {
        LongIterator iterator = claim.getChunks().iterator();
        while (iterator.hasNext()) {
            BY_CHUNK.remove(iterator.nextLong(), claim);
        }
    }

    private static void changed() {
        for (Runnable listener : LISTENERS) {
            listener.run();
        }
    }
}
