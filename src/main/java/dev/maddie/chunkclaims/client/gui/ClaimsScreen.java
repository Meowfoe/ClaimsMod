package dev.maddie.chunkclaims.client.gui;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.claim.ClaimFlag;
import dev.maddie.chunkclaims.client.ChunkActions;
import dev.maddie.chunkclaims.client.ClaimStyle;
import dev.maddie.chunkclaims.client.ClaimsClient;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import dev.maddie.chunkclaims.net.payload.BudgetPayload;
import dev.maddie.chunkclaims.net.payload.ClaimEditPayload;
import dev.maddie.chunkclaims.net.payload.RequestSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The claims screen. Map on the left; on the right either your claims, or the settings of
 * the selected claim.
 */
public class ClaimsScreen extends Screen implements FeedbackTarget, ChunkMapWidget.Listener {

    private static final int PANEL_WIDTH = 168;
    private static final int HEADER = 20;
    private static final int FOOTER = 22;
    private static final int ROW = 20;
    private static final long FEEDBACK_MS = 4000L;

    private int left;
    private int top;
    private int windowWidth;
    private int windowHeight;
    private int panelX;
    private int panelY;
    private int panelHeight;

    @Nullable
    private ChunkMapWidget map;
    @Nullable
    private EditBox nameBox;
    @Nullable
    private ContextMenu contextMenu;

    @Nullable
    private UUID selectedId;
    /** A chunk we just asked to claim; whichever claim it ends up in gets selected. */
    @Nullable
    private ChunkPos pendingSelect;
    /** Used to tell whether the details panel needs rebuilding after a claim update. */
    @Nullable
    private String panelState;
    private int listScroll;
    private boolean opened;

    // Where the details panel's section labels go; set by the last rebuild.
    private int ownerLineY;
    private int playerFlagsY;
    private int ruleFlagsY;
    private int listHeadingY;

    @Nullable
    private Component feedback;
    private boolean feedbackSuccess;
    private long feedbackAt;

    private final Runnable cacheListener = this::onClaimsChanged;

    public ClaimsScreen(@Nullable UUID initialSelection) {
        super(Component.translatable("gui.chunkclaims.title"));
        this.selectedId = initialSelection;
    }

    @Override
    protected void init() {
        windowWidth = Math.min(Math.max(width - 8, 340), 520);
        windowHeight = Math.min(Math.max(height - 8, 200), 300);
        left = (width - windowWidth) / 2;
        top = (height - windowHeight) / 2;
        panelX = left + windowWidth - PANEL_WIDTH - 8;
        panelY = top + HEADER;
        panelHeight = windowHeight - HEADER - FOOTER;

        boolean firstOpen = !opened;
        if (firstOpen) {
            opened = true;
            PacketDistributor.sendToServer(RequestSyncPayload.INSTANCE);
            TerrainCache.refresh();
        }
        ClientClaimCache.addListener(cacheListener);
        rebuild();

        Claim initial = selected();
        if (firstOpen && initial != null && map != null) {
            map.centreOn(initial);
        }
    }

    @Override
    public void removed() {
        ClientClaimCache.removeListener(cacheListener);
        commitName();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Building the widgets

    private void rebuild() {
        ChunkMapWidget previousMap = map;
        String typedName = nameBox != null && nameBox.isFocused() ? nameBox.getValue() : null;
        clearWidgets();
        setFocused(null);
        nameBox = null;

        map = new ChunkMapWidget(left + 8, panelY, panelX - left - 16, panelHeight, this);
        if (previousMap != null) {
            map.copyViewFrom(previousMap);
        }
        map.setSelectedClaim(selectedId);
        addRenderableWidget(map);

        int buttonY = top + windowHeight - FOOTER + 2;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(left + windowWidth - 8 - 50, buttonY, 50, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.chunkclaims.find_me"), button -> {
            if (map != null) {
                map.centreOnPlayer();
            }
        }).bounds(left + windowWidth - 8 - 50 - 4 - 56, buttonY, 56, 16).build());

        Claim claim = selected();
        if (claim == null) {
            buildList();
        } else {
            buildDetails(claim, typedName);
        }
        panelState = panelStateOf(claim);
    }

    private void buildList() {
        List<Claim> claims = ClientClaimCache.relevantTo(ClientClaimCache.self());
        listHeadingY = panelY + 2;
        int rowsTop = panelY + 14;
        int visible = Math.max(1, (panelHeight - 14) / ROW);
        listScroll = Math.max(0, Math.min(listScroll, claims.size() - visible));

        for (int index = 0; index < visible && listScroll + index < claims.size(); index++) {
            Claim claim = claims.get(listScroll + index);
            Component label = Component.literal("■ ").withStyle(style -> style.withColor(claim.getColor()))
                    .append(Component.literal(claim.getName()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(claim.isOwner(ClientClaimCache.self())
                                    ? "  " + claim.getChunkCount()
                                    : "  " + claim.getOwnerName())
                            .withStyle(ChatFormatting.GRAY));
            addRenderableWidget(Button.builder(label, button -> {
                select(claim);
                if (map != null) {
                    map.centreOn(claim);
                }
            }).bounds(panelX, rowsTop + index * ROW, PANEL_WIDTH, 18).build());
        }
    }

    private void buildDetails(Claim claim, @Nullable String typedName) {
        boolean editable = ClientClaimCache.canManage(claim);
        int y = panelY;

        addRenderableWidget(Button.builder(Component.literal("<"), button -> select(null))
                .bounds(panelX, y, 16, 16)
                .tooltip(Tooltip.create(Component.translatable("gui.chunkclaims.back")))
                .build());

        nameBox = new EditBox(font, panelX + 20, y, PANEL_WIDTH - 20, 16, Component.translatable("gui.chunkclaims.name"));
        nameBox.setMaxLength(Claim.MAX_NAME_LENGTH);
        nameBox.setValue(typedName != null ? typedName : claim.getName());
        nameBox.setEditable(editable);
        nameBox.setTextColor(0xFF000000 | ClaimColors.lighten(claim.getColor(), 0.4f));
        addRenderableWidget(nameBox);
        if (typedName != null) {
            setFocused(nameBox);
        }

        ownerLineY = y + 22;
        y += 34;

        if (editable) {
            int step = PANEL_WIDTH / ClaimColors.PALETTE.length;
            for (int index = 0; index < ClaimColors.PALETTE.length; index++) {
                addRenderableWidget(new ColorSwatchButton(
                        panelX + 1 + index * step, y, step - 2, ClaimColors.PALETTE[index],
                        () -> selected() == null ? -1 : selected().getColor(),
                        picked -> PacketDistributor.sendToServer(ClaimEditPayload.setColor(claim.getId(), picked))));
            }
            y += step + 2;
        }

        playerFlagsY = y;
        y += 12;
        for (ClaimFlag flag : ClaimFlag.values()) {
            if (flag == ClaimFlag.PVP) {
                ruleFlagsY = y + 2;
                y += 14;
            }
            FlagToggleButton toggle = new FlagToggleButton(panelX, y, PANEL_WIDTH, 12, flag,
                    () -> selected() != null && selected().isAllowed(flag),
                    allowed -> PacketDistributor.sendToServer(ClaimEditPayload.setFlag(claim.getId(), flag, allowed)));
            toggle.active = editable;
            addRenderableWidget(toggle);
            y += 12;
        }

        int buttonY = panelY + panelHeight - 18;
        int half = (PANEL_WIDTH - 4) / 2;
        addRenderableWidget(Button.builder(
                        Component.translatable("gui.chunkclaims.members_count", claim.getMembers().size()),
                        button -> minecraft.setScreen(new ClaimMembersScreen(this, claim.getId())))
                .bounds(panelX, buttonY, half, 18).build());

        if (ClientClaimCache.isOwnerOrAdmin(claim)) {
            addRenderableWidget(Button.builder(Component.translatable("gui.chunkclaims.delete").withStyle(ChatFormatting.RED),
                            button -> confirm(
                                    Component.translatable("gui.chunkclaims.delete.title", claim.getName()),
                                    Component.translatable("gui.chunkclaims.delete.body", claim.getChunkCount()),
                                    ClaimEditPayload.delete(claim.getId())))
                    .bounds(panelX + half + 4, buttonY, half, 18).build());
        } else if (claim.trustOf(ClientClaimCache.self()) != null) {
            addRenderableWidget(Button.builder(Component.translatable("gui.chunkclaims.leave"),
                            button -> confirm(
                                    Component.translatable("gui.chunkclaims.leave.title", claim.getName()),
                                    Component.translatable("gui.chunkclaims.leave.body", claim.getOwnerName()),
                                    ClaimEditPayload.removeMember(claim.getId(), Objects.requireNonNull(ClientClaimCache.self()))))
                    .bounds(panelX + half + 4, buttonY, half, 18).build());
        }
    }

    private void confirm(Component title, Component body, ClaimEditPayload onYes) {
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                PacketDistributor.sendToServer(onYes);
            }
            minecraft.setScreen(this);
        }, title, body));
    }

    /** Enough of the claim's state to know whether the panel's widgets are still right. */
    @Nullable
    private String panelStateOf(@Nullable Claim claim) {
        if (claim == null) {
            List<Claim> claims = ClientClaimCache.relevantTo(ClientClaimCache.self());
            StringBuilder builder = new StringBuilder("list");
            for (Claim each : claims) {
                builder.append('|').append(each.getId()).append(each.getName()).append(each.getColor()).append(each.getChunkCount());
            }
            return builder.toString();
        }
        return claim.getId() + "|" + claim.getName() + "|" + claim.getMembers().size() + "|"
                + ClientClaimCache.canManage(claim) + "|" + ClientClaimCache.isOwnerOrAdmin(claim) + "|" + claim.trustOf(ClientClaimCache.self());
    }

    // Reacting to changes

    private void onClaimsChanged() {
        if (pendingSelect != null) {
            Claim claimed = ClientClaimCache.at(pendingSelect);
            if (claimed != null && claimed.isOwner(ClientClaimCache.self())) {
                pendingSelect = null;
                select(claimed);
                return;
            }
        }
        if (selectedId != null && ClientClaimCache.byId(selectedId) == null) {
            select(null);
            return;
        }
        if (!Objects.equals(panelState, panelStateOf(selected()))) {
            rebuild();
        }
    }

    private void select(@Nullable Claim claim) {
        commitName();
        selectedId = claim == null ? null : claim.getId();
        rebuild();
    }

    @Override
    public void showFeedback(Component message, boolean success) {
        feedback = message;
        feedbackSuccess = success;
        feedbackAt = Util.getMillis();
        if (!success) {
            pendingSelect = null;
        }
    }

    // Map callbacks

    @Override
    public void onChunkClicked(ChunkPos pos) {
        Claim claim = ClientClaimCache.at(pos);
        if (claim != null) {
            select(claim);
        } else {
            ChunkActions.claim(pos, selectedId);
            pendingSelect = pos;
        }
    }

    @Override
    public void onChunkMenu(ChunkPos pos, int mouseX, int mouseY) {
        boolean unclaimed = ClientClaimCache.at(pos) == null;
        List<ChunkActions.Entry> entries = ChunkActions.forChunk(pos, selectedId, this::select);
        if (unclaimed) {
            // Same entries as JourneyMap, plus selecting whatever the new chunk joins.
            entries = entries.stream()
                    .map(entry -> new ChunkActions.Entry(entry.label(), () -> {
                        entry.action().run();
                        pendingSelect = pos;
                    }))
                    .toList();
        }
        contextMenu = new ContextMenu(font, entries, mouseX, mouseY, width, height);
    }

    // Drawing

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        GuiTheme.panel(graphics, left, top, windowWidth, windowHeight, GuiTheme.WINDOW_BG);
        graphics.drawString(font, title, left + 8, top + 7, GuiTheme.TEXT, false);
        drawBudget(graphics);

        Claim claim = selected();
        if (claim == null) {
            graphics.drawString(font, Component.translatable("gui.chunkclaims.your_claims"), panelX, listHeadingY, GuiTheme.TEXT_DIM, false);
            if (ClientClaimCache.relevantTo(ClientClaimCache.self()).isEmpty()) {
                graphics.drawWordWrap(font, Component.translatable("gui.chunkclaims.no_claims"), panelX, panelY + 16, PANEL_WIDTH, GuiTheme.TEXT_FAINT);
            }
        } else {
            Component owner = Component.translatable("gui.chunkclaims.owner_line", claim.getOwnerName(), claim.getChunkCount());
            graphics.drawString(font, owner, panelX + 1, ownerLineY, GuiTheme.TEXT_DIM, false);
            sectionLabel(graphics, Component.translatable("gui.chunkclaims.section.visitors"), playerFlagsY);
            sectionLabel(graphics, Component.translatable("gui.chunkclaims.section.rules"), ruleFlagsY);
        }
    }

    private void drawBudget(GuiGraphics graphics) {
        BudgetPayload budget = ClientClaimCache.budget();
        int x = left + windowWidth - 8;
        Component chunks = Component.translatable("gui.chunkclaims.budget", budget.used(), budget.limit());
        x -= font.width(chunks);
        graphics.drawString(font, chunks, x, top + 7, budget.used() >= budget.limit() ? GuiTheme.BAD : GuiTheme.TEXT_DIM, false);
        if (budget.loadedLimit() > 0) {
            Component loaded = Component.translatable("gui.chunkclaims.loaded_budget", budget.loadedUsed(), budget.loadedLimit());
            x -= font.width(loaded) + 10;
            graphics.drawString(font, loaded, x, top + 7, 0xFF000000 | ClaimStyle.LOADED_COLOR, false);
        }
    }

    private void sectionLabel(GuiGraphics graphics, Component label, int y) {
        graphics.drawString(font, label, panelX + 1, y + 1, GuiTheme.TEXT_FAINT, false);
        GuiTheme.divider(graphics, panelX + font.width(label) + 5, y + 5, PANEL_WIDTH - font.width(label) - 5);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        drawStatus(graphics, mouseX, mouseY);

        if (contextMenu != null) {
            contextMenu.render(graphics, font, mouseX, mouseY);
        } else if (map != null && map.isMouseOver(mouseX, mouseY)) {
            ChunkPos pos = map.chunkAt(mouseX, mouseY);
            Claim claim = ClientClaimCache.at(pos);
            if (claim != null) {
                graphics.renderComponentTooltip(font, ClaimStyle.tooltip(claim, pos), mouseX, mouseY);
            }
        }
    }

    /** One line under the map: the last server reply, else what's under the mouse, else controls. */
    private void drawStatus(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left + 8;
        int y = top + windowHeight - FOOTER + 6;
        int maxWidth = windowWidth - 8 - 8 - 50 - 4 - 56 - 8;

        Component line;
        int color;
        if (feedback != null && Util.getMillis() - feedbackAt < FEEDBACK_MS) {
            line = feedback;
            color = feedbackSuccess ? GuiTheme.GOOD : GuiTheme.BAD;
        } else if (map != null && map.isMouseOver(mouseX, mouseY)) {
            ChunkPos pos = map.chunkAt(mouseX, mouseY);
            Claim claim = ClientClaimCache.at(pos);
            line = claim == null
                    ? Component.translatable("gui.chunkclaims.status.free", pos.x, pos.z)
                    : Component.translatable("gui.chunkclaims.status.claimed", pos.x, pos.z, claim.getName(), claim.getOwnerName());
            color = GuiTheme.TEXT_DIM;
        } else {
            line = Component.translatable("gui.chunkclaims.status.help");
            color = GuiTheme.TEXT_FAINT;
        }
        graphics.drawString(font, font.substrByWidth(line, maxWidth).getString(), x, y, color, false);
    }

    // Input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (contextMenu != null) {
            ContextMenu menu = contextMenu;
            contextMenu = null;
            if (button == 0) {
                menu.click(mouseX, mouseY);
            }
            return true;
        }
        if (nameBox != null && nameBox.isFocused() && !nameBox.isMouseOver(mouseX, mouseY)) {
            commitName();
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (selected() == null && mouseX >= panelX && mouseX < panelX + PANEL_WIDTH && mouseY >= panelY && mouseY < panelY + panelHeight) {
            listScroll = Math.max(0, listScroll - (int) Math.signum(scrollY));
            rebuild();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (contextMenu != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            contextMenu = null;
            return true;
        }
        boolean typing = nameBox != null && nameBox.isFocused();
        if (typing && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            commitName();
            setFocused(null);
            return true;
        }
        if (!typing && ClaimsClient.OPEN_CLAIMS.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void commitName() {
        Claim claim = selected();
        if (nameBox == null || claim == null || !ClientClaimCache.canManage(claim)) {
            return;
        }
        String value = nameBox.getValue().trim();
        if (!value.isEmpty() && !value.equals(claim.getName())) {
            PacketDistributor.sendToServer(ClaimEditPayload.rename(claim.getId(), value));
        }
    }

    @Nullable
    private Claim selected() {
        return ClientClaimCache.byId(selectedId);
    }
}
