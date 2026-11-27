package dev.maddie.chunkclaims;

import dev.maddie.chunkclaims.claim.ClaimGeometry;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimGeometryTest {

    private static LongSet chunks(int... coordinates) {
        LongSet set = new LongOpenHashSet();
        for (int i = 0; i < coordinates.length; i += 2) {
            set.add(ChunkPos.asLong(coordinates[i], coordinates[i + 1]));
        }
        return set;
    }

    /** Every chunk the rectangles cover. Fails if two rectangles overlap. */
    private static LongSet covered(List<ClaimGeometry.Rect> rects) {
        LongSet painted = new LongOpenHashSet();
        for (ClaimGeometry.Rect rect : rects) {
            for (int x = rect.minX(); x <= rect.maxX(); x++) {
                for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                    assertTrue(painted.add(ChunkPos.asLong(x, z)), "overlap at " + x + ", " + z);
                }
            }
        }
        return painted;
    }

    @Test
    void neighboursShareAnEdge() {
        LongSet actual = new LongOpenHashSet(ClaimGeometry.neighbours(ChunkPos.asLong(-5, 3)));
        assertEquals(chunks(-4, 3, -6, 3, -5, 4, -5, 2), actual);
    }

    @Test
    void cornersDontTouch() {
        LongSet origin = chunks(0, 0);
        assertTrue(ClaimGeometry.touches(origin, ChunkPos.asLong(1, 0)));
        assertTrue(ClaimGeometry.touches(origin, ChunkPos.asLong(0, -1)));
        assertFalse(ClaimGeometry.touches(origin, ChunkPos.asLong(1, 1)));
        assertFalse(ClaimGeometry.touches(origin, ChunkPos.asLong(2, 0)));
    }

    @Test
    void solidBlockIsOneRectangle() {
        List<ClaimGeometry.Rect> rects = ClaimGeometry.rectangles(chunks(0, 0, 1, 0, 0, 1, 1, 1));
        assertEquals(List.of(new ClaimGeometry.Rect(0, 0, 1, 1)), rects);
    }

    @Test
    void plusLeavesItsCornersEmpty() {
        LongSet plus = chunks(0, -1, -1, 0, 0, 0, 1, 0, 0, 1);
        LongSet painted = covered(ClaimGeometry.rectangles(plus));
        assertEquals(plus, painted);
        assertFalse(painted.contains(ChunkPos.asLong(-1, -1)));
        assertFalse(painted.contains(ChunkPos.asLong(1, 1)));
    }

    @Test
    void ringKeepsItsHole() {
        LongSet ring = chunks(
                0, 0, 1, 0, 2, 0,
                0, 1, 2, 1,
                0, 2, 1, 2, 2, 2);
        LongSet painted = covered(ClaimGeometry.rectangles(ring));
        assertEquals(ring, painted);
        assertFalse(painted.contains(ChunkPos.asLong(1, 1)));
    }

    @Test
    void separatePiecesAndNegativeCoordinates() {
        LongSet scattered = chunks(-4, -3, -3, -3, -4, -2, 7, 9);
        List<ClaimGeometry.Rect> rects = ClaimGeometry.rectangles(scattered);
        assertEquals(scattered, covered(rects));
        assertEquals(3, rects.size());
    }

    @Test
    void emptySetHasNoRectangles() {
        assertTrue(ClaimGeometry.rectangles(new LongOpenHashSet()).isEmpty());
    }
}
