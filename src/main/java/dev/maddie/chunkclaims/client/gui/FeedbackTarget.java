package dev.maddie.chunkclaims.client.gui;

import net.minecraft.network.chat.Component;

/** A screen that shows server replies itself instead of above the hotbar (which a screen covers). */
public interface FeedbackTarget {

    void showFeedback(Component message, boolean success);
}
