package dev.maddie.chunkclaims.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.maddie.chunkclaims.ChunkClaims;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * A top-down picture of the chunks the client has loaded, drawn under the claims map.
 * Colours come from block map colours with the same height shading vanilla maps use.
 *
 * <p>Chunks are drawn into 8x8-chunk tile textures and remembered for the session, so places
 * you've been stay on the map after you leave. Each time the screen opens, loaded chunks are
 * redrawn in case they changed.
 */
public final class TerrainCache {

    private static final int TILE_CHUNKS = 8;
    private static final int TILE_PIXELS = TILE_CHUNKS * 16;
    private static final int MAX_TILES = 256;
    private static final int CHUNKS_PER_FRAME = 32;

    private static final Long2ObjectMap<Tile> TILES = new Long2ObjectOpenHashMap<>();
    @Nullable
    private static ClientLevel level;
    private static int generation;

    private TerrainCache() {
    }

    /** Called when the claims screen opens, so loaded chunks get redrawn once. */
    public static void refresh() {
        generation++;
    }

    public static void clear() {
        for (Tile tile : TILES.values()) {
            tile.release();
        }
        TILES.clear();
        level = null;
    }

    /**
     * Draws the terrain for the given chunk range. {@code originX/Z} is where chunk 0,0
     * would be drawn and {@code cellSize} is pixels per chunk.
     */
    public static void draw(GuiGraphics graphics, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ,
                            double originX, double originZ, int cellSize) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.level.dimensionType().hasCeiling()) {
            return;
        }
        if (minecraft.level != level) {
            clear();
            level = minecraft.level;
        }

        int minTileX = Math.floorDiv(minChunkX, TILE_CHUNKS);
        int minTileZ = Math.floorDiv(minChunkZ, TILE_CHUNKS);
        int maxTileX = Math.floorDiv(maxChunkX, TILE_CHUNKS);
        int maxTileZ = Math.floorDiv(maxChunkZ, TILE_CHUNKS);
        if (TILES.size() > MAX_TILES) {
            dropTilesOutside(minTileX, minTileZ, maxTileX, maxTileZ);
        }

        int budget = CHUNKS_PER_FRAME;
        for (int tileX = minTileX; tileX <= maxTileX; tileX++) {
            for (int tileZ = minTileZ; tileZ <= maxTileZ; tileZ++) {
                Tile tile = TILES.computeIfAbsent(ChunkPos.asLong(tileX, tileZ), key -> new Tile(ChunkPos.getX(key), ChunkPos.getZ(key)));
                budget = tile.update(level, budget);

                int x = (int) Math.round(originX + tileX * TILE_CHUNKS * cellSize);
                int y = (int) Math.round(originZ + tileZ * TILE_CHUNKS * cellSize);
                int size = TILE_CHUNKS * cellSize;
                graphics.blit(tile.id, x, y, size, size, 0, 0, TILE_PIXELS, TILE_PIXELS, TILE_PIXELS, TILE_PIXELS);
            }
        }
    }

    private static void dropTilesOutside(int minTileX, int minTileZ, int maxTileX, int maxTileZ) {
        var iterator = TILES.long2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            Tile tile = iterator.next().getValue();
            if (tile.tileX < minTileX || tile.tileX > maxTileX || tile.tileZ < minTileZ || tile.tileZ > maxTileZ) {
                tile.release();
                iterator.remove();
            }
        }
    }

    private static final class Tile {

        final int tileX;
        final int tileZ;
        final ResourceLocation id;
        final DynamicTexture texture;
        /** The generation each chunk was last drawn in, or -1 if never. */
        final int[] drawnIn = new int[TILE_CHUNKS * TILE_CHUNKS];

        Tile(int tileX, int tileZ) {
            this.tileX = tileX;
            this.tileZ = tileZ;
            this.id = ResourceLocation.fromNamespaceAndPath(ChunkClaims.MOD_ID, "terrain/" + tileX + "_" + tileZ);
            this.texture = new DynamicTexture(TILE_PIXELS, TILE_PIXELS, true);
            Arrays.fill(drawnIn, -1);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }

        /** Draws up to {@code budget} loaded chunks that are out of date. Returns what's left of the budget. */
        int update(ClientLevel level, int budget) {
            boolean changed = false;
            for (int index = 0; index < drawnIn.length && budget > 0; index++) {
                if (drawnIn[index] == generation) {
                    continue;
                }
                int chunkX = tileX * TILE_CHUNKS + index % TILE_CHUNKS;
                int chunkZ = tileZ * TILE_CHUNKS + index / TILE_CHUNKS;
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                paint(level, chunk, (index % TILE_CHUNKS) * 16, (index / TILE_CHUNKS) * 16);
                drawnIn[index] = generation;
                changed = true;
                budget--;
            }
            if (changed) {
                texture.upload();
            }
            return budget;
        }

        private void paint(ClientLevel level, LevelChunk chunk, int pixelX, int pixelZ) {
            NativeImage pixels = texture.getPixels();
            if (pixels == null) {
                return;
            }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int baseX = chunk.getPos().getMinBlockX();
            int baseZ = chunk.getPos().getMinBlockZ();
            for (int x = 0; x < 16; x++) {
                int northHeight = surfaceHeight(level, baseX + x, baseZ - 1);
                for (int z = 0; z < 16; z++) {
                    int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                    pos.set(baseX + x, height, baseZ + z);
                    BlockState state = chunk.getBlockState(pos);
                    MapColor color = state.getMapColor(level, pos);

                    MapColor.Brightness shade = MapColor.Brightness.NORMAL;
                    if (northHeight != Integer.MIN_VALUE && color != MapColor.WATER) {
                        shade = height > northHeight ? MapColor.Brightness.HIGH
                                : height < northHeight ? MapColor.Brightness.LOW
                                : MapColor.Brightness.NORMAL;
                    }
                    // calculateRGBColor already returns the ABGR layout NativeImage wants.
                    pixels.setPixelRGBA(pixelX + x, pixelZ + z, color == MapColor.NONE ? 0 : color.calculateRGBColor(shade));
                    northHeight = height;
                }
            }
        }

        /** Height of the top block at a world column, or MIN_VALUE if that chunk isn't loaded. */
        private static int surfaceHeight(ClientLevel level, int blockX, int blockZ) {
            LevelChunk chunk = level.getChunkSource().getChunk(blockX >> 4, blockZ >> 4, ChunkStatus.FULL, false);
            return chunk == null ? Integer.MIN_VALUE : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, blockX & 15, blockZ & 15);
        }

        void release() {
            Minecraft.getInstance().getTextureManager().release(id);
        }
    }
}
