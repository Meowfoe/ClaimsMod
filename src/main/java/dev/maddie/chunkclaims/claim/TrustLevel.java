package dev.maddie.chunkclaims.claim;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * How much a member may do. Each level includes everything below it. The owner sits above
 * all of them and isn't stored as a member.
 */
public enum TrustLevel implements StringRepresentable {
    ACCESS("access"),
    BUILD("build"),
    MANAGE("manage");

    private final String name;

    TrustLevel(String name) {
        this.name = name;
    }

    public boolean atLeast(TrustLevel required) {
        return ordinal() >= required.ordinal();
    }

    public TrustLevel next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public Component displayName() {
        return Component.translatable("gui.chunkclaims.trust." + name);
    }

    public Component description() {
        return Component.translatable("gui.chunkclaims.trust." + name + ".desc");
    }

    public static TrustLevel byName(String name, TrustLevel fallback) {
        for (TrustLevel level : values()) {
            if (level.name.equals(name)) {
                return level;
            }
        }
        return fallback;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
