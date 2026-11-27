package dev.maddie.chunkclaims.server;

import net.minecraft.network.chat.Component;

/** The outcome of a claim action, shown to the player who asked for it. */
public record ClaimResult(boolean success, Component message) {

    public static ClaimResult ok(String translationKey, Object... args) {
        return new ClaimResult(true, Component.translatable(translationKey, args));
    }

    public static ClaimResult fail(String translationKey, Object... args) {
        return new ClaimResult(false, Component.translatable(translationKey, args));
    }
}
