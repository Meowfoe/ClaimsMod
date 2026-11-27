package dev.maddie.chunkclaims.server;

import com.mojang.authlib.GameProfile;
import dev.maddie.chunkclaims.ClaimsConfig;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.claim.ClaimFlag;
import dev.maddie.chunkclaims.claim.ClaimGeometry;
import dev.maddie.chunkclaims.claim.ClaimMember;
import dev.maddie.chunkclaims.claim.ClaimStore;
import dev.maddie.chunkclaims.claim.TrustLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Every change to claims goes through here, with its permission checks.
 *
 * <p>Who can do what:
 * <ul>
 *   <li>Owner: everything.</li>
 *   <li>Manage members: rename, recolour, flags, keep-loaded, and members below Manage.</li>
 *   <li>Ops (if opsManageClaims is on): same as the owner, on any claim.</li>
 * </ul>
 * Adding and releasing chunks, deleting, and handing out Manage stay with the owner, since
 * those spend or give away the owner's land.
 */
public final class ClaimManager {

    private static final Set<UUID> BYPASSING = new HashSet<>();

    private ClaimManager() {
    }

    // Chunks

    /**
     * Claims a chunk. If it touches one of the player's claims it's added to that claim,
     * preferring {@code preferredClaim} when the player has one selected in the GUI.
     * Otherwise it starts a new claim.
     */
    public static ClaimResult claim(MinecraftServer server, ServerPlayer player, ResourceKey<Level> dimension,
                                    ChunkPos pos, @Nullable UUID preferredClaim) {
        if (ClaimsConfig.isDimensionBlocked(dimension)) {
            return ClaimResult.fail("message.chunkclaims.dimension_blocked");
        }
        ClaimStore store = ClaimStore.get(server);
        long packed = pos.toLong();
        UUID owner = player.getUUID();

        Claim existing = store.getClaimAt(dimension, packed);
        if (existing != null) {
            return existing.isOwner(owner)
                    ? ClaimResult.fail("message.chunkclaims.already_yours", existing.getName())
                    : ClaimResult.fail("message.chunkclaims.already_claimed", existing.getOwnerName());
        }

        int used = store.countChunks(owner);
        int limit = ClaimsConfig.MAX_CHUNKS_PER_PLAYER.get();
        if (used >= limit) {
            return ClaimResult.fail("message.chunkclaims.limit_reached", limit);
        }

        List<Claim> owned = store.getClaimsOf(owner);
        Claim target = pickNeighbour(owned, dimension, packed, preferredClaim);

        if (target == null) {
            if (ClaimsConfig.REQUIRE_ADJACENCY.get() && owned.stream().anyMatch(c -> c.getDimension().equals(dimension))) {
                return ClaimResult.fail("message.chunkclaims.must_touch");
            }
            int claimLimit = ClaimsConfig.MAX_CLAIMS_PER_PLAYER.get();
            if (claimLimit > 0 && owned.size() >= claimLimit) {
                return ClaimResult.fail("message.chunkclaims.claim_limit_reached", claimLimit);
            }
            target = new Claim(UUID.randomUUID(), owner, player.getGameProfile().getName(), dimension,
                    unusedName(owned), ClaimColors.nextColorFor(owned));
            store.addChunk(target, packed);
            store.addClaim(target);
            ClaimSync.claimChanged(server, target);
            return ClaimResult.ok("message.chunkclaims.claimed_new", target.getName());
        }

        store.addChunk(target, packed);
        ClaimSync.claimChanged(server, target);
        return ClaimResult.ok("message.chunkclaims.claimed", target.getName());
    }

    public static ClaimResult unclaim(MinecraftServer server, ServerPlayer player, ResourceKey<Level> dimension, ChunkPos pos) {
        ClaimStore store = ClaimStore.get(server);
        long packed = pos.toLong();
        Claim claim = store.getClaimAt(dimension, packed);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.not_claimed");
        }
        if (!isOwnerOrAdmin(player, claim)) {
            return ClaimResult.fail("message.chunkclaims.owner_only");
        }

        if (claim.isChunkLoaded(packed)) {
            ChunkLoader.set(server, claim, packed, false);
        }
        store.removeChunk(claim, packed);

        if (claim.isEmpty()) {
            store.removeClaim(claim);
            ClaimSync.claimRemoved(server, claim);
            return ClaimResult.ok("message.chunkclaims.unclaimed_last", claim.getName());
        }
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.unclaimed", claim.getName());
    }

    public static ClaimResult delete(MinecraftServer server, ServerPlayer player, UUID claimId) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = store.getClaim(claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.claim_gone");
        }
        if (!isOwnerOrAdmin(player, claim)) {
            return ClaimResult.fail("message.chunkclaims.owner_only");
        }
        ChunkLoader.releaseAll(server, claim);
        store.removeClaim(claim);
        ClaimSync.claimRemoved(server, claim);
        return ClaimResult.ok("message.chunkclaims.deleted", claim.getName());
    }

    /** Loaded chunks count against the claim owner's allowance, whoever flips the switch. */
    public static ClaimResult setChunkLoaded(MinecraftServer server, ServerPlayer player, ResourceKey<Level> dimension,
                                             ChunkPos pos, boolean loaded) {
        ClaimStore store = ClaimStore.get(server);
        long packed = pos.toLong();
        Claim claim = store.getClaimAt(dimension, packed);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.not_claimed");
        }
        if (!canManage(player, claim)) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        if (claim.isChunkLoaded(packed) == loaded) {
            return ClaimResult.fail(loaded ? "message.chunkclaims.already_loaded" : "message.chunkclaims.not_loaded");
        }

        int limit = ClaimsConfig.MAX_LOADED_CHUNKS_PER_PLAYER.get();
        if (loaded) {
            if (limit == 0) {
                return ClaimResult.fail("message.chunkclaims.loading_disabled");
            }
            if (store.countLoadedChunks(claim.getOwner()) >= limit) {
                return claim.isOwner(player.getUUID())
                        ? ClaimResult.fail("message.chunkclaims.load_limit_reached", limit)
                        : ClaimResult.fail("message.chunkclaims.load_limit_reached_other", claim.getOwnerName(), limit);
            }
        }

        claim.setChunkLoaded(packed, loaded);
        ChunkLoader.set(server, claim, packed, loaded);
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok(loaded ? "message.chunkclaims.loaded" : "message.chunkclaims.unloaded",
                store.countLoadedChunks(claim.getOwner()), limit);
    }

    // Settings

    public static ClaimResult rename(MinecraftServer server, ServerPlayer player, UUID claimId, String name) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = manageable(store, player, claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        String cleaned = StringUtil.filterText(name).trim();
        if (cleaned.isEmpty() || cleaned.length() > Claim.MAX_NAME_LENGTH) {
            return ClaimResult.fail("message.chunkclaims.bad_name", Claim.MAX_NAME_LENGTH);
        }
        claim.setName(cleaned);
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.renamed", cleaned);
    }

    public static ClaimResult setColor(MinecraftServer server, ServerPlayer player, UUID claimId, int color) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = manageable(store, player, claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        if (!ClaimColors.isInPalette(color)) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        claim.setColor(color);
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.recoloured");
    }

    public static ClaimResult setFlag(MinecraftServer server, ServerPlayer player, UUID claimId, ClaimFlag flag, boolean allowed) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = manageable(store, player, claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        claim.setAllowed(flag, allowed);
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.flag_set", flag.title(), flag.stateLabel(allowed));
    }

    // Members

    /**
     * Looks the name up off the main thread (it may have to ask Mojang), then trusts them.
     * {@code reply} is called on the server thread.
     */
    public static void addMember(MinecraftServer server, ServerPlayer player, UUID claimId, String targetName,
                                 TrustLevel level, Consumer<ClaimResult> reply) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(targetName);
        CompletableFuture<Optional<GameProfile>> lookup = online != null
                ? CompletableFuture.completedFuture(Optional.of(online.getGameProfile()))
                : server.getProfileCache() == null
                        ? CompletableFuture.completedFuture(Optional.empty())
                        : server.getProfileCache().getAsync(targetName);

        lookup.thenAcceptAsync(profile -> reply.accept(
                        profile.isPresent()
                                ? trust(server, player, claimId, profile.get(), level)
                                : ClaimResult.fail("message.chunkclaims.unknown_player", targetName)),
                server);
    }

    private static ClaimResult trust(MinecraftServer server, ServerPlayer player, UUID claimId, GameProfile profile, TrustLevel level) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = manageable(store, player, claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        if (claim.isOwner(profile.getId())) {
            return ClaimResult.fail("message.chunkclaims.is_owner");
        }
        TrustLevel current = claim.trustOf(profile.getId());
        if (!canSetLevel(player, claim, current, level)) {
            return ClaimResult.fail("message.chunkclaims.manage_owner_only");
        }
        claim.putMember(new ClaimMember(profile.getId(), profile.getName(), level));
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.member_added", profile.getName(), level.displayName());
    }

    public static ClaimResult setMemberLevel(MinecraftServer server, ServerPlayer player, UUID claimId, UUID memberId, TrustLevel level) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = manageable(store, player, claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.cannot_edit");
        }
        ClaimMember member = claim.getMember(memberId);
        if (member == null) {
            return ClaimResult.fail("message.chunkclaims.not_a_member");
        }
        if (!canSetLevel(player, claim, member.level(), level)) {
            return ClaimResult.fail("message.chunkclaims.manage_owner_only");
        }
        claim.putMember(member.withLevel(level));
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return ClaimResult.ok("message.chunkclaims.member_level", member.name(), level.displayName());
    }

    public static ClaimResult removeMember(MinecraftServer server, ServerPlayer player, UUID claimId, UUID memberId) {
        ClaimStore store = ClaimStore.get(server);
        Claim claim = store.getClaim(claimId);
        if (claim == null) {
            return ClaimResult.fail("message.chunkclaims.claim_gone");
        }
        ClaimMember member = claim.getMember(memberId);
        if (member == null) {
            return ClaimResult.fail("message.chunkclaims.not_a_member");
        }
        // Anyone can take themselves off a claim.
        boolean leaving = memberId.equals(player.getUUID());
        if (!leaving) {
            if (!canManage(player, claim)) {
                return ClaimResult.fail("message.chunkclaims.cannot_edit");
            }
            if (member.level() == TrustLevel.MANAGE && !isOwnerOrAdmin(player, claim)) {
                return ClaimResult.fail("message.chunkclaims.manage_owner_only");
            }
        }
        claim.removeMember(memberId);
        store.setDirty();
        ClaimSync.claimChanged(server, claim);
        return leaving
                ? ClaimResult.ok("message.chunkclaims.left", claim.getName())
                : ClaimResult.ok("message.chunkclaims.member_removed", member.name());
    }

    // Permissions

    public static boolean canManage(ServerPlayer player, Claim claim) {
        return claim.canManage(player.getUUID()) || canAdminister(player);
    }

    public static boolean isOwnerOrAdmin(ServerPlayer player, Claim claim) {
        return claim.isOwner(player.getUUID()) || canAdminister(player);
    }

    /** Ops managing other people's claims. */
    public static boolean canAdminister(ServerPlayer player) {
        return ClaimsConfig.OPS_MANAGE_CLAIMS.get() && player.hasPermissions(2);
    }

    /** Ops ignoring protection. Only while they have /claims bypass switched on. */
    public static boolean isBypassing(ServerPlayer player) {
        return BYPASSING.contains(player.getUUID())
                && ClaimsConfig.OPS_BYPASS_PROTECTION.get()
                && player.hasPermissions(2);
    }

    /** Returns the new state. */
    public static boolean toggleBypass(ServerPlayer player) {
        if (!BYPASSING.remove(player.getUUID())) {
            BYPASSING.add(player.getUUID());
            return true;
        }
        return false;
    }

    public static void forgetPlayer(UUID player) {
        BYPASSING.remove(player);
    }

    /** Managers can't create, change or remove other managers. */
    private static boolean canSetLevel(ServerPlayer player, Claim claim, @Nullable TrustLevel current, TrustLevel next) {
        if (isOwnerOrAdmin(player, claim)) {
            return true;
        }
        return next != TrustLevel.MANAGE && current != TrustLevel.MANAGE;
    }

    @Nullable
    private static Claim manageable(ClaimStore store, ServerPlayer player, UUID claimId) {
        Claim claim = store.getClaim(claimId);
        return claim != null && canManage(player, claim) ? claim : null;
    }

    // Helpers

    @Nullable
    private static Claim pickNeighbour(List<Claim> owned, ResourceKey<Level> dimension, long packed, @Nullable UUID preferred) {
        Claim best = null;
        for (Claim claim : owned) {
            if (!claim.getDimension().equals(dimension) || !ClaimGeometry.touches(claim.getChunks(), packed)) {
                continue;
            }
            if (claim.getId().equals(preferred)) {
                return claim;
            }
            if (best == null || BIGGEST_FIRST.compare(claim, best) < 0) {
                best = claim;
            }
        }
        return best;
    }

    private static final Comparator<Claim> BIGGEST_FIRST =
            Comparator.comparingInt(Claim::getChunkCount).reversed().thenComparing(Claim::getId);

    private static String unusedName(List<Claim> owned) {
        for (int index = 1; ; index++) {
            String candidate = "Claim " + index;
            if (owned.stream().noneMatch(claim -> claim.getName().equalsIgnoreCase(candidate))) {
                return candidate;
            }
        }
    }
}
