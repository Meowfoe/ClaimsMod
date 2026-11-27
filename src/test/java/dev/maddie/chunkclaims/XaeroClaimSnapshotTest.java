package dev.maddie.chunkclaims;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.client.ClaimStyle;
import dev.maddie.chunkclaims.client.xaero.XaeroClaimSnapshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XaeroClaimSnapshotTest {

    private static final ResourceKey<Level> OVERWORLD =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("minecraft:overworld"));
    private static final ResourceKey<Level> NETHER =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("minecraft:the_nether"));

    private static final UUID OWNER = UUID.nameUUIDFromBytes("owner".getBytes());
    private static final UUID OTHER = UUID.nameUUIDFromBytes("other".getBytes());

    @Test
    void xaeroColorUsesBgraBitOrder() {
        assertEquals(0x332211FF, XaeroClaimSnapshot.toXaeroColor(0x112233, 1.0f));
        assertEquals(0xFF000080, XaeroClaimSnapshot.toXaeroColor(0x0000FF, 128 / 255f));
        assertEquals(0x0080FF00, XaeroClaimSnapshot.toXaeroColor(0xFF8000, 0.0f));
    }

    @Test
    void adjacentChunksInSameClaimShareInteriorBorderWhileDifferentClaimsOutline() {
        Claim c1 = new Claim(UUID.randomUUID(), OWNER, "Owner", OVERWORLD, "First", 0x336699);
        c1.getChunks().add(ChunkPos.asLong(0, 0));
        c1.getChunks().add(ChunkPos.asLong(1, 0));

        Claim c2 = new Claim(UUID.randomUUID(), OTHER, "Other", OVERWORLD, "Second", 0xAA4422);
        c2.getChunks().add(ChunkPos.asLong(0, 1));

        XaeroClaimSnapshot snapshot = XaeroClaimSnapshot.fromClaims(1, OVERWORLD, List.of(c1, c2), OWNER, false);

        int[] colors = XaeroClaimSnapshot.chunkBorderColors(snapshot, OVERWORLD, 0, 0);
        assertNotNull(colors);
        int fill = XaeroClaimSnapshot.toXaeroColor(0x336699, ClaimStyle.FILL_RELEVANT);
        int outline = XaeroClaimSnapshot.toXaeroColor(
                ClaimColors.lighten(0x336699, 0.3f), ClaimStyle.OUTLINE_RELEVANT);

        assertEquals(fill, colors[0]);     // center
        assertEquals(outline, colors[1]);  // north (unclaimed)
        assertEquals(fill, colors[2]);     // east (same claim c1 at 1,0)
        assertEquals(outline, colors[3]);  // south (different claim c2 at 0,1)
        assertEquals(outline, colors[4]);  // west (unclaimed)

        assertNull(XaeroClaimSnapshot.chunkBorderColors(snapshot, NETHER, 0, 0));
        assertNull(XaeroClaimSnapshot.chunkBorderColors(snapshot, OVERWORLD, 5, 5));
    }

    @Test
    void regionHashHandlesNegativeCoordinatesAndBorderChanges() {
        Claim c1 = new Claim(UUID.randomUUID(), OWNER, "Owner", OVERWORLD, "Neg", 0x336699);
        c1.getChunks().add(ChunkPos.asLong(-1, -1)); // region (-1, -1)
        XaeroClaimSnapshot s1 = XaeroClaimSnapshot.fromClaims(1, OVERWORLD, List.of(c1), OWNER, false);

        assertTrue(s1.regionHasHighlights(OVERWORLD, -1, -1));
        assertFalse(s1.regionHasHighlights(OVERWORLD, 0, 0));
        assertFalse(s1.regionHasHighlights(NETHER, -1, -1));
        int hashBefore = s1.calculateRegionHash(OVERWORLD, -1, -1);
        assertNotEquals(0, hashBefore);
        assertEquals(0, s1.calculateRegionHash(OVERWORLD, 0, 0));

        // Claiming across the region boundary at (0, -1) changes the east edge of (-1, -1).
        Claim c2 = new Claim(UUID.randomUUID(), OTHER, "Other", OVERWORLD, "Pos", 0xAA4422);
        c2.getChunks().add(ChunkPos.asLong(0, -1)); // region (0, -1)
        XaeroClaimSnapshot s2 = XaeroClaimSnapshot.fromClaims(2, OVERWORLD, List.of(c1, c2), OWNER, false);

        assertNotEquals(hashBefore, s2.calculateRegionHash(OVERWORLD, -1, -1));
        assertTrue(s2.regionHasHighlights(OVERWORLD, 0, -1));
    }
}
