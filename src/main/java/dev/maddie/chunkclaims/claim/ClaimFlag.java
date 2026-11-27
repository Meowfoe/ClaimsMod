package dev.maddie.chunkclaims.claim;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * A per-claim permission. {@code false} (the default) means protected.
 *
 * <p>Player flags are about what visitors can do, and trusted members at or above
 * {@link #requiredTrust()} skip them. Rule flags (no required trust) apply to everyone,
 * the owner included: they describe how the land itself behaves.
 */
public enum ClaimFlag {
    BUILD("build", TrustLevel.BUILD),
    CONTAINERS("containers", TrustLevel.ACCESS),
    INTERACT("interact", TrustLevel.ACCESS),
    ENTITY_DAMAGE("entity_damage", TrustLevel.BUILD),
    PVP("pvp", null),
    EXPLOSIONS("explosions", null),
    MOB_GRIEFING("mob_griefing", null),
    // Saved under the old key so existing worlds keep their setting.
    PISTONS("pistons_fluids", null);

    private final String name;
    @Nullable
    private final TrustLevel requiredTrust;

    ClaimFlag(String name, @Nullable TrustLevel requiredTrust) {
        this.name = name;
        this.requiredTrust = requiredTrust;
    }

    public String getName() {
        return name;
    }

    @Nullable
    public TrustLevel requiredTrust() {
        return requiredTrust;
    }

    public boolean isPlayerFlag() {
        return requiredTrust != null;
    }

    public Component title() {
        return Component.translatable("gui.chunkclaims.flag." + name);
    }

    public Component description() {
        return Component.translatable("gui.chunkclaims.flag." + name + ".desc");
    }

    /** What the toggle reads as: "Trusted only / Everyone", "Blocked / Allowed" or "Off / On". */
    public Component stateLabel(boolean allowed) {
        String kind = this == PVP ? "pvp" : isPlayerFlag() ? "player" : "rule";
        return Component.translatable("gui.chunkclaims.state." + kind + (allowed ? ".allowed" : ".protected"));
    }

    @Nullable
    public static ClaimFlag byName(String name) {
        for (ClaimFlag flag : values()) {
            if (flag.name.equals(name)) {
                return flag;
            }
        }
        return null;
    }
}
