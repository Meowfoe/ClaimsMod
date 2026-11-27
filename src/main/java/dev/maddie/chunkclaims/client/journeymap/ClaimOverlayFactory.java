package dev.maddie.chunkclaims.client.journeymap;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimColors;
import dev.maddie.chunkclaims.claim.ClaimGeometry;
import dev.maddie.chunkclaims.client.ClaimStyle;
import it.unimi.dsi.fastutil.longs.LongIterator;
import journeymap.api.v2.client.display.IOverlayListener;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.model.MapPolygon;
import journeymap.api.v2.client.model.MapPolygonWithHoles;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.model.TextProperties;
import journeymap.api.v2.client.util.PolygonHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.awt.geom.Area;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the JourneyMap polygons for one claim, using the same colours and opacities as the
 * claims screen: a fill, an outline around the whole claim, and an amber border on chunks
 * that are kept loaded.
 *
 * <p>The fill is split into rectangles because JourneyMap hit-tests overlays by bounding box;
 * one polygon for an L-shaped claim would show its tooltip over land it doesn't cover.
 */
public final class ClaimOverlayFactory {

    private static final int Y = 64;
    private static final int ORDER_FILL = 100;
    private static final int ORDER_OUTLINE = 110;
    private static final int ORDER_LOADED = 120;

    private ClaimOverlayFactory() {
    }

    public static List<PolygonOverlay> build(Claim claim, IOverlayListener listener) {
        List<PolygonOverlay> overlays = new ArrayList<>();
        if (claim.isEmpty()) {
            return overlays;
        }
        String group = ChunkClaims.MOD_ID + ":" + claim.getId();
        String title = claim.getName() + " - " + claim.getOwnerName();

        List<ClaimGeometry.Rect> rects = ClaimGeometry.rectangles(claim.getChunks());
        ClaimGeometry.Rect largest = rects.get(0);
        for (ClaimGeometry.Rect rect : rects) {
            if (rect.chunkCount() > largest.chunkCount()) {
                largest = rect;
            }
        }

        for (ClaimGeometry.Rect rect : rects) {
            ShapeProperties fill = new ShapeProperties()
                    .setFillColor(claim.getColor())
                    .setFillOpacity(ClaimStyle.fillOpacity(claim, false))
                    .setStrokeOpacity(0f)
                    .setStrokeWidth(0f);
            PolygonOverlay overlay = new PolygonOverlay(ChunkClaims.MOD_ID, claim.getDimension(), fill, rectangle(rect));
            overlay.setOverlayGroupName(group);
            overlay.setDisplayOrder(ORDER_FILL);
            overlay.setTitle(title);
            overlay.setOverlayListener(listener);
            if (rect == largest) {
                overlay.setLabel(claim.getName());
                overlay.setTextProperties(new TextProperties()
                        .setColor(ClaimColors.lighten(claim.getColor(), 0.5f))
                        .setBackgroundColor(0x000000)
                        .setBackgroundOpacity(0.5f)
                        .setFontShadow(true)
                        .setMinZoom(2));
            }
            overlays.add(overlay);
        }

        List<ChunkPos> chunks = new ArrayList<>(claim.getChunkCount());
        LongIterator iterator = claim.getChunks().iterator();
        while (iterator.hasNext()) {
            chunks.add(new ChunkPos(iterator.nextLong()));
        }
        Area area = PolygonHelper.createChunksArea(chunks);
        for (MapPolygonWithHoles shape : PolygonHelper.createPolygonFromArea(area, Y)) {
            ShapeProperties outline = new ShapeProperties()
                    .setFillOpacity(0f)
                    .setStrokeColor(ClaimStyle.outlineColor(claim))
                    .setStrokeOpacity(ClaimStyle.outlineOpacity(claim))
                    .setStrokeWidth(2f)
                    .setStrokePosition(ShapeProperties.StrokePosition.INSIDE);
            PolygonOverlay overlay = new PolygonOverlay(ChunkClaims.MOD_ID, claim.getDimension(), outline, shape);
            overlay.setOverlayGroupName(group);
            overlay.setDisplayOrder(ORDER_OUTLINE);
            overlay.setOverlayListener(listener);
            overlays.add(overlay);
        }

        LongIterator loaded = claim.getLoadedChunks().iterator();
        while (loaded.hasNext()) {
            long packed = loaded.nextLong();
            if (!ClaimStyle.showLoaded(claim, packed)) {
                continue;
            }
            ChunkPos pos = new ChunkPos(packed);
            ShapeProperties marker = new ShapeProperties()
                    .setFillOpacity(0f)
                    .setStrokeColor(ClaimStyle.LOADED_COLOR)
                    .setStrokeOpacity(1f)
                    .setStrokeWidth(2f)
                    .setStrokePosition(ShapeProperties.StrokePosition.INSIDE);
            PolygonOverlay overlay = new PolygonOverlay(ChunkClaims.MOD_ID, claim.getDimension(), marker,
                    rectangle(new ClaimGeometry.Rect(pos.x, pos.z, pos.x, pos.z)));
            overlay.setOverlayGroupName(group);
            overlay.setDisplayOrder(ORDER_LOADED);
            overlay.setOverlayListener(listener);
            overlays.add(overlay);
        }
        return overlays;
    }

    private static MapPolygon rectangle(ClaimGeometry.Rect rect) {
        int west = rect.minX() << 4;
        int east = (rect.maxX() + 1) << 4;
        int north = rect.minZ() << 4;
        int south = (rect.maxZ() + 1) << 4;
        return new MapPolygon(
                new BlockPos(west, Y, south),
                new BlockPos(east, Y, south),
                new BlockPos(east, Y, north),
                new BlockPos(west, Y, north));
    }
}
