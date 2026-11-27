package dev.maddie.chunkclaims.claim;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

/** Chunk-set helpers with no game state, so they can be unit tested. */
public final class ClaimGeometry {

    private ClaimGeometry() {
    }

    /** A block of chunks. All bounds are inclusive chunk coordinates. */
    public record Rect(int minX, int minZ, int maxX, int maxZ) {

        public int chunkCount() {
            return (maxX - minX + 1) * (maxZ - minZ + 1);
        }
    }

    /** The four chunks sharing an edge with {@code packed}. Corners don't count. */
    public static long[] neighbours(long packed) {
        int x = ChunkPos.getX(packed);
        int z = ChunkPos.getZ(packed);
        return new long[] {
                ChunkPos.asLong(x + 1, z),
                ChunkPos.asLong(x - 1, z),
                ChunkPos.asLong(x, z + 1),
                ChunkPos.asLong(x, z - 1),
        };
    }

    public static boolean touches(LongSet chunks, long packed) {
        for (long neighbour : neighbours(packed)) {
            if (chunks.contains(neighbour)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Splits a chunk set into non-overlapping rectangles. JourneyMap hit-tests overlays by
     * bounding box, so drawing a claim as rectangles keeps an L or ring shaped claim from
     * reacting to the mouse over land it doesn't own.
     *
     * <p>Greedy: take the north-west-most chunk, extend east, then extend south while the
     * whole row fits. Not minimal, but stable and cheap.
     */
    public static List<Rect> rectangles(LongSet chunks) {
        LongSet remaining = new LongOpenHashSet(chunks);
        List<Rect> rects = new ArrayList<>();

        while (!remaining.isEmpty()) {
            long seed = northWestMost(remaining);
            int minX = ChunkPos.getX(seed);
            int minZ = ChunkPos.getZ(seed);

            int maxX = minX;
            while (remaining.contains(ChunkPos.asLong(maxX + 1, minZ))) {
                maxX++;
            }

            int maxZ = minZ;
            while (rowFilled(remaining, minX, maxX, maxZ + 1)) {
                maxZ++;
            }

            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    remaining.remove(ChunkPos.asLong(x, z));
                }
            }
            rects.add(new Rect(minX, minZ, maxX, maxZ));
        }
        return rects;
    }

    private static boolean rowFilled(LongSet chunks, int minX, int maxX, int z) {
        for (int x = minX; x <= maxX; x++) {
            if (!chunks.contains(ChunkPos.asLong(x, z))) {
                return false;
            }
        }
        return true;
    }

    private static long northWestMost(LongSet chunks) {
        LongIterator iterator = chunks.iterator();
        long best = iterator.nextLong();
        while (iterator.hasNext()) {
            long candidate = iterator.nextLong();
            int candidateZ = ChunkPos.getZ(candidate);
            int bestZ = ChunkPos.getZ(best);
            if (candidateZ < bestZ || (candidateZ == bestZ && ChunkPos.getX(candidate) < ChunkPos.getX(best))) {
                best = candidate;
            }
        }
        return best;
    }
}
