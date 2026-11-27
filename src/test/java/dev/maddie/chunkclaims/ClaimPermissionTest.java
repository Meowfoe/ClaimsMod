package dev.maddie.chunkclaims;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.claim.ClaimFlag;
import dev.maddie.chunkclaims.claim.ClaimMember;
import dev.maddie.chunkclaims.claim.TrustLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimPermissionTest {

    private static final ResourceKey<Level> OVERWORLD =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("minecraft:overworld"));

    private static final UUID OWNER = UUID.nameUUIDFromBytes("owner".getBytes());
    private static final UUID FRIEND = UUID.nameUUIDFromBytes("friend".getBytes());
    private static final UUID STRANGER = UUID.nameUUIDFromBytes("stranger".getBytes());

    private static Claim claim() {
        return new Claim(UUID.randomUUID(), OWNER, "Owner", OVERWORLD, "Home", ClaimColors.PALETTE[0]);
    }

    @Test
    void newClaimProtectsEverything() {
        Claim claim = claim();
        for (ClaimFlag flag : ClaimFlag.values()) {
            assertFalse(claim.isAllowed(flag), flag.name());
            assertFalse(claim.allows(STRANGER, flag), flag.name());
        }
    }

    @Test
    void ownerSkipsPlayerFlagsButNotRules() {
        Claim claim = claim();
        for (ClaimFlag flag : ClaimFlag.values()) {
            assertEquals(flag.isPlayerFlag(), claim.allows(OWNER, flag), flag.name());
        }
    }

    @Test
    void ownerCantPvpWhenPvpIsOff() {
        Claim claim = claim();
        claim.putMember(new ClaimMember(FRIEND, "Friend", TrustLevel.MANAGE));
        assertFalse(claim.allows(OWNER, ClaimFlag.PVP));
        assertFalse(claim.allows(FRIEND, ClaimFlag.PVP));

        claim.setAllowed(ClaimFlag.PVP, true);
        assertTrue(claim.allows(STRANGER, ClaimFlag.PVP));
    }

    @Test
    void accessDoesntIncludeBuilding() {
        Claim claim = claim();
        claim.putMember(new ClaimMember(FRIEND, "Friend", TrustLevel.ACCESS));
        assertTrue(claim.allows(FRIEND, ClaimFlag.CONTAINERS));
        assertTrue(claim.allows(FRIEND, ClaimFlag.INTERACT));
        assertFalse(claim.allows(FRIEND, ClaimFlag.BUILD));
        assertFalse(claim.allows(FRIEND, ClaimFlag.ENTITY_DAMAGE));
        assertFalse(claim.canManage(FRIEND));
    }

    @Test
    void levelsIncludeTheOnesBelow() {
        Claim claim = claim();
        claim.putMember(new ClaimMember(FRIEND, "Friend", TrustLevel.MANAGE));
        for (ClaimFlag flag : ClaimFlag.values()) {
            if (flag.isPlayerFlag()) {
                assertTrue(claim.allows(FRIEND, flag), flag.name());
            }
        }
        assertTrue(claim.canManage(FRIEND));
        assertFalse(claim.canManage(STRANGER));
    }

    @Test
    void allowedFlagIsOpenToEveryone() {
        Claim claim = claim();
        claim.setAllowed(ClaimFlag.CONTAINERS, true);
        assertTrue(claim.allows(STRANGER, ClaimFlag.CONTAINERS));
        assertFalse(claim.allows(STRANGER, ClaimFlag.BUILD));
    }

    @Test
    void loadedChunksMustBeClaimed() {
        Claim claim = claim();
        claim.setChunkLoaded(42L, true);
        assertFalse(claim.isChunkLoaded(42L));
    }

    @Test
    void membersSortByLevelThenName() {
        Claim claim = claim();
        claim.putMember(new ClaimMember(UUID.randomUUID(), "bob", TrustLevel.ACCESS));
        claim.putMember(new ClaimMember(UUID.randomUUID(), "Alice", TrustLevel.ACCESS));
        claim.putMember(new ClaimMember(UUID.randomUUID(), "zed", TrustLevel.MANAGE));
        List<String> names = claim.getSortedMembers().stream().map(ClaimMember::name).toList();
        assertEquals(List.of("zed", "Alice", "bob"), names);
    }

    @Test
    void newClaimsGetUnusedColours() {
        Claim first = claim();
        int second = ClaimColors.nextColorFor(List.of(first));
        assertNotEquals(first.getColor(), second);
        assertTrue(ClaimColors.isInPalette(second));
    }
}
