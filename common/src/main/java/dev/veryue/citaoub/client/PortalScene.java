package dev.veryue.citaoub.client;

import dev.veryue.citaoub.dungeon.DungeonDebug;
import dev.veryue.citaoub.dungeon.DungeonDebugMode;
import dev.veryue.citaoub.dungeon.DungeonPortalBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public class PortalScene {
    private final Long2ObjectOpenHashMap<LongOpenHashSet> chunks = new Long2ObjectOpenHashMap<>();
    private @Nullable ClientLevel level;
    private List<PortalTile> tiles = List.of();
    private boolean dirty;
    private boolean textureRegistered;
    private @Nullable DungeonOverlay overlay;

    public void debug(DungeonDebug packet) {
        if (level == null || !level.dimension().equals(packet.dimension())) return;
        overlay = packet.mode() == DungeonDebugMode.OFF ? null : new DungeonOverlay(level, packet);
    }

    public @Nullable DungeonOverlay overlay() {
        return overlay;
    }

    public void setLevel(@Nullable ClientLevel level) {
        if (this.level == level) return;
        if (level != null && !textureRegistered) {
            Minecraft.getInstance().getTextureManager().registerAndLoad(PortalTexture.ATLAS, new PortalTexture());
            textureRegistered = true;
        }
        this.level = level;
        overlay = null;
        chunks.clear();
        tiles = List.of();
        dirty = false;
    }

    public void unloadLevel(ClientLevel level) {
        if (this.level == level) setLevel(null);
    }

    public void load(LevelChunk chunk) {
        if (chunk.getLevel() != level) return;
        long key = chunk.getPos().pack();
        if (chunks.remove(key) != null) dirty = true;
        chunk.findBlocks(state -> state.getBlock() instanceof DungeonPortalBlock, (pos, state) -> {
            chunks.computeIfAbsent(key, ignored -> new LongOpenHashSet()).add(pos.asLong());
            dirty = true;
        });
    }

    public void unload(LevelChunk chunk) {
        if (chunk.getLevel() == level && chunks.remove(chunk.getPos().pack()) != null) dirty = true;
    }

    private boolean connected(BlockPos pos) {
        var cells = chunks.get(ChunkPos.pack(pos));
        return cells != null && cells.contains(pos.asLong());
    }

    private void rebuild(ClientLevel level) {
        var updated = new ArrayList<PortalTile>();
        for (var cells : chunks.values()) {
            var iterator = cells.iterator();
            while (iterator.hasNext()) {
                var pos = BlockPos.of(iterator.nextLong());
                boolean alongZ = DungeonPortalBlock.alongZ(level, pos);
                var right = alongZ ? Direction.NORTH : Direction.EAST;
                int edges = (connected(pos.above()) ? 0 : 1)
                        | (connected(pos.relative(right)) ? 0 : 2)
                        | (connected(pos.below()) ? 0 : 4)
                        | (connected(pos.relative(right.getOpposite())) ? 0 : 8);
                updated.add(new PortalTile(pos, alongZ, edges));
            }
        }
        tiles = List.copyOf(updated);
        dirty = false;
    }

    public @Nullable CustomGeometryRenderer extract(ClientLevel level, CameraRenderState camera) {
        if (level != this.level || (chunks.isEmpty() && !dirty)) return null;
        // A render distance change can drop chunks without an unload callback.
        var keys = chunks.keySet().iterator();
        while (keys.hasNext()) {
            long key = keys.nextLong();
            if (!level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key))) {
                keys.remove();
                dirty = true;
            }
        }
        if (dirty) rebuild(level);
        var snapshot = tiles;
        if (snapshot.isEmpty()) return null;
        int tick = Math.floorMod(level.getGameTime(), PortalTexture.PERIOD);
        return (pose, out) -> {
            for (int i = 0; i < snapshot.size(); i++) snapshot.get(i).draw(camera, out, tick);
        };
    }
}
