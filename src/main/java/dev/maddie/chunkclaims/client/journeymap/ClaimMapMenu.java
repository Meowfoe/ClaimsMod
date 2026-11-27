package dev.maddie.chunkclaims.client.journeymap;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.ChunkActions;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.IOverlayListener;
import journeymap.api.v2.client.event.FullscreenMapEvent;
import journeymap.api.v2.client.event.PopupMenuEvent;
import journeymap.api.v2.client.fullscreen.ModPopupMenu;
import journeymap.api.v2.client.util.UIState;
import journeymap.api.v2.common.waypoint.Waypoint;
import journeymap.api.v2.common.waypoint.WaypointFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.awt.geom.Point2D;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The fullscreen map's right-click menu and mouse handling for claims. The claim entries are
 * the same ones the claims screen shows (see {@link ChunkActions}). Double-clicking a claim
 * opens it in the claims screen.
 */
public class ClaimMapMenu {

    private final IClientAPI api;
    private final Map<UUID, IOverlayListener> listeners = new HashMap<>();

    /** The menu we last filled, since both the overlay and the map can hand us the same one. */
    private WeakReference<ModPopupMenu> filled = new WeakReference<>(null);

    /** JourneyMap's popup event doesn't say where it was opened, so track the mouse. */
    @Nullable
    private ResourceKey<Level> lastDimension;
    @Nullable
    private BlockPos lastBlock;

    public ClaimMapMenu(IClientAPI api) {
        this.api = api;
    }

    public void rememberMouse(FullscreenMapEvent event) {
        if (event.getLocation() != null) {
            lastDimension = event.getLevel();
            lastBlock = event.getLocation();
        }
    }

    public IOverlayListener listenerFor(UUID claimId) {
        return listeners.computeIfAbsent(claimId, id -> new IOverlayListener() {
            @Override
            public boolean onMouseClick(UIState state, Point2D.Double mouse, BlockPos block, int button, boolean doubleClick) {
                // The overlay's bounding box can be bigger than the claim, so check the chunk.
                Claim claim = ClientClaimCache.byId(id);
                if (!doubleClick || button != 0 || claim == null || block == null || !claim.containsChunk(ChunkPos.asLong(block))) {
                    return false;
                }
                ChunkActions.openScreen(claim);
                return true;
            }

            @Override
            public void onOverlayMenuPopup(UIState state, Point2D.Double mouse, BlockPos block, ModPopupMenu menu) {
                // JourneyMap gives a click on a mod overlay an empty menu, so put the waypoint
                // entries back alongside ours.
                if (menu != null && block != null && takeMenu(menu)) {
                    ResourceKey<Level> dimension = state != null ? state.dimension : lastDimension;
                    addWaypointEntries(menu, dimension, block);
                    addClaimEntries(menu, dimension, block);
                }
            }
        });
    }

    /** A right-click on the map where there's no overlay. */
    public void onPopupMenu(PopupMenuEvent event) {
        ModPopupMenu menu = event.getPopupMenu();
        if (event.getLayer() != PopupMenuEvent.Layer.FULLSCREEN || menu == null || lastBlock == null || !takeMenu(menu)) {
            return;
        }
        addClaimEntries(menu, event.dimension != null ? event.dimension : lastDimension, lastBlock);
    }

    private boolean takeMenu(ModPopupMenu menu) {
        if (filled.get() == menu) {
            return false;
        }
        filled = new WeakReference<>(menu);
        return true;
    }

    private void addClaimEntries(ModPopupMenu menu, @Nullable ResourceKey<Level> dimension, BlockPos block) {
        if (!ChunkActions.canActIn(dimension)) {
            return;
        }
        for (ChunkActions.Entry entry : ChunkActions.forChunk(new ChunkPos(block), null, ChunkActions::openScreen)) {
            menu.addMenuItem(entry.label().getString(), pos -> entry.action().run());
        }
    }

    private void addWaypointEntries(ModPopupMenu menu, @Nullable ResourceKey<Level> dimension, BlockPos block) {
        if (dimension == null) {
            return;
        }
        menu.addMenuItem(Component.translatable("gui.chunkclaims.action.waypoint").getString(),
                pos -> addWaypoint(dimension, pos != null ? pos : block, true));
        menu.addMenuItem(Component.translatable("gui.chunkclaims.action.temp_waypoint").getString(),
                pos -> addWaypoint(dimension, pos != null ? pos : block, false));
    }

    private void addWaypoint(ResourceKey<Level> dimension, BlockPos pos, boolean persistent) {
        Claim claim = ClientClaimCache.at(new ChunkPos(pos));
        String name = claim != null ? claim.getName() : pos.getX() + ", " + pos.getZ();
        try {
            Waypoint waypoint = WaypointFactory.createWaypoint(ChunkClaims.MOD_ID, pos, name, dimension, persistent);
            if (claim != null) {
                waypoint.setColor(claim.getColor());
            }
            api.addWaypoint(ChunkClaims.MOD_ID, waypoint);
        } catch (Exception error) {
            ChunkClaims.LOGGER.warn("Couldn't create a JourneyMap waypoint", error);
        }
    }
}
