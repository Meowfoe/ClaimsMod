package dev.maddie.chunkclaims.client.xaero;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import xaero.map.highlight.ChunkHighlighter;

import java.util.List;

/** Renders Chunk Claims overlays and hover tooltips on Xaero's World Map. */
public final class ClaimsWorldMapHighlighter extends ChunkHighlighter {

    public ClaimsWorldMapHighlighter() {
        super(true);
    }

    @Override
    public int calculateRegionHash(ResourceKey<Level> dimension, int regionX, int regionZ) {
        return XaeroClaimBridge.snapshot().calculateRegionHash(dimension, regionX, regionZ);
    }

    @Override
    public boolean regionHasHighlights(ResourceKey<Level> dimension, int regionX, int regionZ) {
        return XaeroClaimBridge.snapshot().regionHasHighlights(dimension, regionX, regionZ);
    }

    @Override
    public boolean chunkIsHighlit(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        return XaeroClaimBridge.snapshot().at(dimension, chunkX, chunkZ) != null;
    }

    @Override
    protected int[] getColors(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        return XaeroClaimSnapshot.chunkBorderColors(XaeroClaimBridge.snapshot(), dimension, chunkX, chunkZ);
    }

    @Override
    public int[] getChunkHighlitColor(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        int[] result = super.getChunkHighlitColor(dimension, chunkX, chunkZ);
        if (result == null) {
            return null;
        }
        XaeroClaimSnapshot.ChunkEntry entry = XaeroClaimBridge.snapshot().at(dimension, chunkX, chunkZ);
        if (entry != null && entry.showLoaded()) {
            XaeroClaimSnapshot.applyLoadedInnerBorder(result);
        }
        return result;
    }

    @Override
    @Nullable
    public Component getChunkHighlightSubtleTooltip(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        XaeroClaimSnapshot.ChunkEntry entry = XaeroClaimBridge.snapshot().at(dimension, chunkX, chunkZ);
        return entry == null ? null : entry.mapTooltip();
    }

    @Override
    @Nullable
    public Component getChunkHighlightBluntTooltip(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        return null;
    }

    @Override
    public void addMinimapBlockHighlightTooltips(
            List<Component> list, ResourceKey<Level> dimension, int blockX, int blockZ, int width) {
    }
}
