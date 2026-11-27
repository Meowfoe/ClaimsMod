package dev.maddie.chunkclaims.client.xaero;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.common.minimap.highlight.ChunkHighlighter;
import xaero.hud.minimap.info.render.compile.InfoDisplayCompiler;

/** Renders Chunk Claims overlays and info tooltips on Xaero's Minimap. */
public final class ClaimsMinimapHighlighter extends ChunkHighlighter {

    public ClaimsMinimapHighlighter() {
        super(true);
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
    public void addChunkHighlightTooltips(
            InfoDisplayCompiler compiler, ResourceKey<Level> dimension, int chunkX, int chunkZ, int width) {
        XaeroClaimSnapshot.ChunkEntry entry = XaeroClaimBridge.snapshot().at(dimension, chunkX, chunkZ);
        if (entry == null) {
            return;
        }
        for (Component line : entry.minimapLines()) {
            compiler.addLine(line);
        }
    }
}
