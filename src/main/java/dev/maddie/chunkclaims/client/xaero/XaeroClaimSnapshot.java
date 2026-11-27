package dev.maddie.chunkclaims.client.xaero;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.client.ClaimStyle;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Immutable thread-safe view of claimed chunks and precomputed Xaero colours/tooltips so Xaero's
 * background map threads never race with client cache updates.
 */
public final class XaeroClaimSnapshot {

    public static final XaeroClaimSnapshot EMPTY =
            new XaeroClaimSnapshot(0, null, new Long2ObjectOpenHashMap<>(), new LongOpenHashSet());

    public record ChunkEntry(
            UUID claimId,
            int rgb,
            String name,
            String ownerName,
            boolean relevant,
            boolean showLoaded,
            Component mapTooltip,
            List<Component> minimapLines) {
    }

    private final int version;
    @Nullable
    private final ResourceKey<Level> dimension;
    private final Long2ObjectMap<ChunkEntry> byChunk;
    private final LongSet regions;

    private XaeroClaimSnapshot(
            int version,
            @Nullable ResourceKey<Level> dimension,
            Long2ObjectMap<ChunkEntry> byChunk,
            LongSet regions) {
        this.version = version;
        this.dimension = dimension;
        this.byChunk = byChunk;
        this.regions = regions;
    }

    public static XaeroClaimSnapshot fromCache(int version) {
        ResourceKey<Level> dimension = ClientClaimCache.dimension();
        Collection<Claim> claims = ClientClaimCache.all();
        if (dimension == null || claims.isEmpty()) {
            return new XaeroClaimSnapshot(version, dimension, new Long2ObjectOpenHashMap<>(), new LongOpenHashSet());
        }
        return fromClaims(version, dimension, claims, ClientClaimCache.self(), ClientClaimCache.isAdmin());
    }

    /** Builds a snapshot from explicit claim data (also used directly by unit tests). */
    public static XaeroClaimSnapshot fromClaims(
            int version,
            @Nullable ResourceKey<Level> dimension,
            Collection<Claim> claims,
            @Nullable UUID viewerId,
            boolean admin) {
        if (dimension == null || claims.isEmpty()) {
            return new XaeroClaimSnapshot(version, dimension, new Long2ObjectOpenHashMap<>(), new LongOpenHashSet());
        }
        Long2ObjectOpenHashMap<ChunkEntry> byChunk = new Long2ObjectOpenHashMap<>();
        LongOpenHashSet regions = new LongOpenHashSet();
        for (Claim claim : claims) {
            if (!dimension.equals(claim.getDimension())) {
                continue;
            }
            boolean relevant = claim.isOwner(viewerId) || claim.trustOf(viewerId) != null;
            boolean canManage = admin || claim.canManage(viewerId);
            Component accessLine = accessComponent(claim, viewerId);

            ChunkEntry baseEntry = new ChunkEntry(
                    claim.getId(),
                    claim.getColor(),
                    claim.getName(),
                    claim.getOwnerName(),
                    relevant,
                    false,
                    buildMapTooltip(claim, accessLine, false),
                    buildMinimapLines(claim, false));
            ChunkEntry loadedEntry = canManage
                    ? new ChunkEntry(
                            claim.getId(),
                            claim.getColor(),
                            claim.getName(),
                            claim.getOwnerName(),
                            relevant,
                            true,
                            buildMapTooltip(claim, accessLine, true),
                            buildMinimapLines(claim, true))
                    : baseEntry;

            LongIterator it = claim.getChunks().iterator();
            while (it.hasNext()) {
                long packed = it.nextLong();
                byChunk.put(packed, claim.isChunkLoaded(packed) ? loadedEntry : baseEntry);
                int cx = ChunkPos.getX(packed);
                int cz = ChunkPos.getZ(packed);
                regions.add(ChunkPos.asLong(cx >> 5, cz >> 5));
            }
        }
        return new XaeroClaimSnapshot(version, dimension, byChunk, regions);
    }

    @Nullable
    public ChunkEntry at(@Nullable ResourceKey<Level> dim, int chunkX, int chunkZ) {
        if (dim == null || !dim.equals(this.dimension)) {
            return null;
        }
        return this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    public boolean regionHasHighlights(@Nullable ResourceKey<Level> dim, int regionX, int regionZ) {
        return dim != null && dim.equals(this.dimension) && this.regions.contains(ChunkPos.asLong(regionX, regionZ));
    }

    public int calculateRegionHash(@Nullable ResourceKey<Level> dim, int regionX, int regionZ) {
        if (!regionHasHighlights(dim, regionX, regionZ)) {
            return 0;
        }
        int baseX = regionX << 5;
        int baseZ = regionZ << 5;
        int hash = 17;
        hash = 31 * hash + regionX;
        hash = 31 * hash + regionZ;
        for (int dz = 0; dz < 32; dz++) {
            int cz = baseZ + dz;
            for (int dx = 0; dx < 32; dx++) {
                int cx = baseX + dx;
                ChunkEntry entry = this.byChunk.get(ChunkPos.asLong(cx, cz));
                if (entry == null) {
                    continue;
                }
                hash = 31 * hash + (dx | (dz << 5));
                hash = 31 * hash + entry.claimId().hashCode();
                hash = 31 * hash + entry.rgb();
                hash = 31 * hash + (entry.relevant() ? 1 : 0);
                hash = 31 * hash + (entry.showLoaded() ? 2 : 0);
                // Neighbour claim IDs affect shared vs outline borders along region edges.
                hash = 31 * hash + claimIdHash(cx, cz - 1);
                hash = 31 * hash + claimIdHash(cx + 1, cz);
                hash = 31 * hash + claimIdHash(cx, cz + 1);
                hash = 31 * hash + claimIdHash(cx - 1, cz);
            }
        }
        return hash == 0 ? 1 : hash;
    }

    private int claimIdHash(int chunkX, int chunkZ) {
        ChunkEntry neighbour = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
        return neighbour == null ? 0 : neighbour.claimId().hashCode();
    }

    public int version() {
        return this.version;
    }

    /**
     * Converts a 24-bit RGB colour and opacity into Xaero's packed BGRA int ({@code B<<24 | G<<16 | R<<8 | A}).
     */
    public static int toXaeroColor(int rgb, float opacity) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int a = Math.max(0, Math.min(255, Math.round(opacity * 255f)));
        return (b << 24) | (g << 16) | (r << 8) | a;
    }

    /**
     * Computes Xaero {@code ChunkHighlighter.getColors} array ({@code [center, north, east, south, west]}).
     */
    @Nullable
    public static int[] chunkBorderColors(
            XaeroClaimSnapshot snapshot,
            @Nullable ResourceKey<Level> dim,
            int chunkX,
            int chunkZ) {
        ChunkEntry entry = snapshot.at(dim, chunkX, chunkZ);
        if (entry == null) {
            return null;
        }
        int fill = toXaeroColor(entry.rgb(), entry.relevant() ? ClaimStyle.FILL_RELEVANT : ClaimStyle.FILL_OTHER);
        int outline = toXaeroColor(
                ClaimColors.lighten(entry.rgb(), 0.3f),
                entry.relevant() ? ClaimStyle.OUTLINE_RELEVANT : ClaimStyle.OUTLINE_OTHER);
        UUID id = entry.claimId();
        int north = sameClaim(snapshot, dim, chunkX, chunkZ - 1, id) ? fill : outline;
        int east = sameClaim(snapshot, dim, chunkX + 1, chunkZ, id) ? fill : outline;
        int south = sameClaim(snapshot, dim, chunkX, chunkZ + 1, id) ? fill : outline;
        int west = sameClaim(snapshot, dim, chunkX - 1, chunkZ, id) ? fill : outline;
        return new int[] { fill, north, east, south, west };
    }

    /**
     * Draws an inset amber ring inside kept-loaded chunks on Xaero's 16x16 per-chunk result grid.
     */
    public static void applyLoadedInnerBorder(int[] resultStore) {
        int loadedArgb = toXaeroColor(ClaimStyle.LOADED_COLOR, 0.95f);
        for (int i = 2; i <= 13; i++) {
            resultStore[(2 << 4) | i] = loadedArgb;
            resultStore[(13 << 4) | i] = loadedArgb;
            resultStore[(i << 4) | 2] = loadedArgb;
            resultStore[(i << 4) | 13] = loadedArgb;
        }
    }

    private static boolean sameClaim(
            XaeroClaimSnapshot snapshot,
            @Nullable ResourceKey<Level> dim,
            int chunkX,
            int chunkZ,
            UUID claimId) {
        ChunkEntry neighbour = snapshot.at(dim, chunkX, chunkZ);
        return neighbour != null && claimId.equals(neighbour.claimId());
    }

    private static Component accessComponent(Claim claim, @Nullable UUID viewerId) {
        if (claim.isOwner(viewerId)) {
            return Component.translatable("gui.chunkclaims.tooltip.yours");
        }
        var trust = claim.trustOf(viewerId);
        return trust == null
                ? Component.translatable("gui.chunkclaims.tooltip.visitor")
                : Component.translatable("gui.chunkclaims.tooltip.trusted", trust.displayName());
    }

    private static Component buildMapTooltip(Claim claim, Component accessLine, boolean showLoaded) {
        MutableComponent line = Component.literal("■ ")
                .withStyle(style -> style.withColor(claim.getColor()))
                .append(Component.literal(claim.getName()).withStyle(style -> style.withColor(claim.getColor())))
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("gui.chunkclaims.tooltip.owner", claim.getOwnerName())
                        .withStyle(ChatFormatting.GRAY))
                .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                .append(accessLine.copy().withStyle(ChatFormatting.GRAY))
                .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
        if (showLoaded) {
            line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("gui.chunkclaims.tooltip.loaded")
                            .withColor(ClaimStyle.LOADED_COLOR));
        }
        return line;
    }

    private static List<Component> buildMinimapLines(Claim claim, boolean showLoaded) {
        List<Component> lines = new ArrayList<>(3);
        lines.add(Component.literal("■ ")
                .withStyle(style -> style.withColor(claim.getColor()))
                .append(Component.literal(claim.getName()).withStyle(style -> style.withColor(claim.getColor()))));
        lines.add(Component.translatable("gui.chunkclaims.tooltip.owner", claim.getOwnerName())
                .withStyle(ChatFormatting.GRAY));
        if (showLoaded) {
            lines.add(Component.translatable("gui.chunkclaims.tooltip.loaded").withColor(ClaimStyle.LOADED_COLOR));
        }
        return List.copyOf(lines);
    }
}
