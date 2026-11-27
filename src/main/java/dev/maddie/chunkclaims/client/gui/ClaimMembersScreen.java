package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimMember;
import dev.maddie.chunkclaims.claim.TrustLevel;
import dev.maddie.chunkclaims.client.ClaimStyle;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import dev.maddie.chunkclaims.net.payload.ClaimEditPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/** Who is trusted on a claim, and at what level. */
public class ClaimMembersScreen extends Screen implements FeedbackTarget {

    private static final int WINDOW_WIDTH = 260;
    private static final int WINDOW_HEIGHT = 220;
    private static final int ROW = 20;
    private static final long FEEDBACK_MS = 4000L;

    private final Screen parent;
    private final UUID claimId;

    private int left;
    private int top;
    private int scroll;
    @Nullable
    private EditBox nameBox;
    private TrustLevel newMemberLevel = TrustLevel.BUILD;

    @Nullable
    private Component feedback;
    private boolean feedbackSuccess;
    private long feedbackAt;

    private final Runnable cacheListener = this::rebuild;

    public ClaimMembersScreen(Screen parent, UUID claimId) {
        super(Component.translatable("gui.chunkclaims.members"));
        this.parent = parent;
        this.claimId = claimId;
    }

    @Override
    protected void init() {
        left = (width - WINDOW_WIDTH) / 2;
        top = (height - WINDOW_HEIGHT) / 2;
        ClientClaimCache.addListener(cacheListener);
        rebuild();
    }

    @Override
    public void removed() {
        ClientClaimCache.removeListener(cacheListener);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean ownerOrAdmin(Claim claim) {
        return ClientClaimCache.isOwnerOrAdmin(claim);
    }

    /** Managers can edit Access and Build members; only the owner can touch managers. */
    private boolean canEdit(Claim claim, @Nullable TrustLevel level) {
        return ClientClaimCache.canManage(claim) && (ownerOrAdmin(claim) || level != TrustLevel.MANAGE);
    }

    private TrustLevel nextLevel(Claim claim, TrustLevel level) {
        TrustLevel next = level.next();
        return next == TrustLevel.MANAGE && !ownerOrAdmin(claim) ? next.next() : next;
    }

    private void rebuild() {
        String typed = nameBox == null ? "" : nameBox.getValue();
        boolean typing = nameBox != null && nameBox.isFocused();
        clearWidgets();
        setFocused(null);
        nameBox = null;

        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(left + WINDOW_WIDTH / 2 - 40, top + WINDOW_HEIGHT - 24, 80, 18).build());

        Claim claim = claim();
        if (claim == null) {
            return;
        }

        int rowsTop = top + 34;
        if (ClientClaimCache.canManage(claim)) {
            nameBox = new EditBox(font, left + 8, top + 30, WINDOW_WIDTH - 16 - 64 - 40, 18, Component.translatable("gui.chunkclaims.player_name"));
            nameBox.setMaxLength(16);
            nameBox.setValue(typed);
            nameBox.setHint(Component.translatable("gui.chunkclaims.player_name").withStyle(ChatFormatting.DARK_GRAY));
            addRenderableWidget(nameBox);
            if (typing) {
                setFocused(nameBox);
            }
            if (!ownerOrAdmin(claim) && newMemberLevel == TrustLevel.MANAGE) {
                newMemberLevel = TrustLevel.BUILD;
            }
            addRenderableWidget(Button.builder(newMemberLevel.displayName(), button -> {
                        newMemberLevel = nextLevel(claim, newMemberLevel);
                        rebuild();
                    })
                    .bounds(left + WINDOW_WIDTH - 8 - 40 - 64, top + 30, 62, 18)
                    .tooltip(Tooltip.create(newMemberLevel.description()))
                    .build());
            addRenderableWidget(Button.builder(Component.translatable("gui.chunkclaims.add"), button -> addMember())
                    .bounds(left + WINDOW_WIDTH - 8 - 40, top + 30, 40, 18).build());
            rowsTop = top + 56;
        }

        List<ClaimMember> members = claim.getSortedMembers();
        int visible = (top + WINDOW_HEIGHT - 40 - rowsTop) / ROW;
        scroll = Math.max(0, Math.min(scroll, members.size() - visible));
        for (int index = 0; index < visible && scroll + index < members.size(); index++) {
            ClaimMember member = members.get(scroll + index);
            int y = rowsTop + index * ROW;
            boolean editable = canEdit(claim, member.level());

            Button level = Button.builder(member.level().displayName(), button ->
                            PacketDistributor.sendToServer(ClaimEditPayload.setMemberLevel(claimId, member.id(), nextLevel(claim, member.level()))))
                    .bounds(left + WINDOW_WIDTH - 8 - 20 - 4 - 62, y, 62, 18)
                    .tooltip(Tooltip.create(member.level().description()))
                    .build();
            level.active = editable;
            addRenderableWidget(level);

            Button remove = Button.builder(Component.literal("✕").withStyle(ChatFormatting.RED), button ->
                            PacketDistributor.sendToServer(ClaimEditPayload.removeMember(claimId, member.id())))
                    .bounds(left + WINDOW_WIDTH - 8 - 20, y, 20, 18)
                    .tooltip(Tooltip.create(Component.translatable("gui.chunkclaims.remove_member", member.name())))
                    .build();
            remove.active = editable;
            addRenderableWidget(remove);
        }
    }

    private void addMember() {
        Claim claim = claim();
        if (nameBox == null || claim == null) {
            return;
        }
        String name = nameBox.getValue().trim();
        if (!name.isEmpty()) {
            PacketDistributor.sendToServer(ClaimEditPayload.addMember(claimId, name, newMemberLevel));
            nameBox.setValue("");
        }
    }

    @Override
    public void showFeedback(Component message, boolean success) {
        feedback = message;
        feedbackSuccess = success;
        feedbackAt = Util.getMillis();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        GuiTheme.panel(graphics, left, top, WINDOW_WIDTH, WINDOW_HEIGHT, GuiTheme.WINDOW_BG);

        Claim claim = claim();
        if (claim == null) {
            graphics.drawString(font, Component.translatable("message.chunkclaims.claim_gone"), left + 8, top + 8, GuiTheme.BAD, false);
            return;
        }
        graphics.drawString(font, Component.translatable("gui.chunkclaims.members_of", ClaimStyle.name(claim)), left + 8, top + 8, GuiTheme.TEXT, false);
        graphics.drawString(font, Component.translatable("gui.chunkclaims.tooltip.owner", claim.getOwnerName()), left + 8, top + 19, GuiTheme.TEXT_DIM, false);

        int rowsTop = ClientClaimCache.canManage(claim) ? top + 56 : top + 34;
        List<ClaimMember> members = claim.getSortedMembers();
        if (members.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("gui.chunkclaims.no_members"), left + 8, rowsTop + 4, WINDOW_WIDTH - 16, GuiTheme.TEXT_FAINT);
        }
        int visible = (top + WINDOW_HEIGHT - 40 - rowsTop) / ROW;
        for (int index = 0; index < visible && scroll + index < members.size(); index++) {
            ClaimMember member = members.get(scroll + index);
            graphics.drawString(font, member.name(), left + 10, rowsTop + index * ROW + 5, GuiTheme.TEXT, false);
        }
        int statusY = top + WINDOW_HEIGHT - 36;
        if (feedback != null && Util.getMillis() - feedbackAt < FEEDBACK_MS) {
            String line = font.substrByWidth(feedback, WINDOW_WIDTH - 16).getString();
            graphics.drawString(font, line, left + 8, statusY, feedbackSuccess ? GuiTheme.GOOD : GuiTheme.BAD, false);
        } else if (members.size() > visible) {
            graphics.drawString(font, Component.translatable("gui.chunkclaims.scroll_more"), left + 8, statusY, GuiTheme.TEXT_FAINT, false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        rebuild();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameBox != null && nameBox.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            addMember();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Nullable
    private Claim claim() {
        return ClientClaimCache.byId(claimId);
    }
}
