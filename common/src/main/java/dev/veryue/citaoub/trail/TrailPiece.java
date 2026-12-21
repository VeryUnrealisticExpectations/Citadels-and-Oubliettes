package dev.veryue.citaoub.trail;

import java.util.List;

import dev.veryue.citaoub.terrain.TerrainPiece;
import dev.veryue.citaoub.trail.model.TrailCell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class TrailPiece extends StructurePiece implements TerrainPiece {
    private static final int SUPPORT = 24;
    private static final int TUNNEL = 256;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private final int[] cells;
    private final byte[] stairs;
    private final long seed;

    public TrailPiece(List<TrailCell> columns, long seed, byte[] stairs) {
        super(TrailStructure.PIECE, 0, bounds(columns));
        this.seed = seed;
        this.stairs = stairs;
        cells = new int[columns.size()];
        int index = 0;
        for (TrailCell c : columns) {
            if (!boundingBox.isInside(c.x(), c.y(), c.z()))
                throw new IllegalArgumentException("Trail tile crosses a chunk boundary");
            cells[index++] = c.y() << 9 | (c.tunnel() ? TUNNEL : 0) | (c.z() & 15) << 4 | (c.x() & 15);
        }
    }

    private static BoundingBox bounds(List<TrailCell> columns) {
        if (columns.isEmpty() || columns.size() > 256) throw new IllegalArgumentException("Invalid trail tile");
        var first = columns.getFirst();
        int x = first.x() & ~15, z = first.z() & ~15;
        int low = first.y(), high = low;
        for (TrailCell c : columns) {
            low = Math.min(low, c.y());
            high = Math.max(high, c.y());
        }
        return new BoundingBox(x, low - SUPPORT, z, x + 15, high + 8, z + 15);
    }

    public TrailPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(TrailStructure.PIECE, tag);
        cells = tag.getIntArray("Cells").filter(a -> a.length > 0 && a.length <= 256).orElseThrow();
        stairs = tag.getByteArray("Stairs").filter(a -> a.length == cells.length).orElseThrow();
        seed = tag.getLong("Seed").orElseThrow();
    }

    @Override
    public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putIntArray("Cells", cells);
        tag.putByteArray("Stairs", stairs);
        tag.putLong("Seed", seed);
    }

    @Override
    public boolean isCloseToChunk(ChunkPos pos, int distance) {
        return false;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
        afterCarvers(level, generator, clip);
    }

    @Override
    public void afterCarvers(WorldGenLevel level, ChunkGenerator generator, BoundingBox clip) {
        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells.length; i++) {
            int cell = cells[i];
            int x = boundingBox.minX() + (cell & 15);
            int z = boundingBox.minZ() + (cell >> 4 & 15);
            int y = cell >> 9;
            if (!clip.isInside(x, y, z) || y <= clip.minY() || y + 3 > clip.maxY()) continue;
            var floor = level.getBlockState(cursor.set(x, y, z));
            if (protectedBlock(floor)) continue;

            int grain = noise(x, z);
            int patch = noise((x + (grain & 1)) >> 1, (z + (grain >> 1 & 1)) >> 1);
            int room = (cell & TUNNEL) == 0 ? openClearance(level, cursor, x, y, z, clip.maxY())
                    : 3 + (patch & 3) % 3;
            excavate(level, clip, cursor, x, y, z, Math.min(y + room, clip.maxY()));
            boolean stable = underpin(level, clip, cursor, x, y, z);
            int roll = ((grain & 4) == 0 ? grain : patch) >>> 24;
            Block paving = roll < 112 ? Blocks.COBBLESTONE : roll < 176 ? Blocks.STONE
                    : roll < 240 && stable ? Blocks.GRAVEL : Blocks.MOSSY_COBBLESTONE;
            BlockState state = stairs[i] == 0 ? paving.defaultBlockState() : TrailTreads.state(stairs[i]);
            if (floor != state) level.setBlock(cursor.set(x, y, z), state, Block.UPDATE_CLIENTS);
        }
    }

    private int noise(int x, int z) {
        return Mth.murmurHash3Mixer(Long.hashCode(seed) ^ x * 0x9E3779B9 ^ z * 0x85EBCA6B);
    }

    private static boolean protectedBlock(BlockState state) {
        return state.is(Blocks.BEDROCK) || state.hasBlockEntity();
    }

    private static boolean underpin(WorldGenLevel level, BoundingBox clip, BlockPos.MutableBlockPos pos,
                                    int x, int y, int z) {
        for (int h = y - 1; h >= Math.max(y - SUPPORT, clip.minY()); h--) {
            var state = level.getBlockState(pos.set(x, h, z));
            if (protectedBlock(state)) return h < y - 1 || state.is(Blocks.BEDROCK);
            if (state.isSolidRender() && !(state.getBlock() instanceof FallingBlock)
                    && !state.is(BlockTags.LOGS)) return true;
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return false;
    }

    // Peel a thin lip off an open cut without punching through a deep ridge.
    private static int openClearance(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, int maxY) {
        for (int h = 6; h <= 9 && y + h <= maxY; h++) {
            var roof = level.getBlockState(pos.set(x, y + h, z));
            if (roof.isAir() || roof.canBeReplaced() && roof.getFluidState().isEmpty()) return h - 1;
            if (protectedBlock(roof) || !roof.getFluidState().isEmpty() || roof.is(BlockTags.LOGS)) break;
        }
        return 5;
    }

    private void excavate(WorldGenLevel level, BoundingBox clip, BlockPos.MutableBlockPos pos,
                                 int x, int y, int z, int top) {
        // Cap loose material before opening the passage. Never clear a shaft to the surface.
        if (top < clip.maxY()) {
            var roof = level.getBlockState(pos.set(x, top + 1, z));
            if (!protectedBlock(roof) && (roof.getBlock() instanceof FallingBlock
                    || !roof.getFluidState().isEmpty() || roof.is(Blocks.POWDER_SNOW))) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        for (int h = y + 1; h <= top; h++) {
            var old = level.getBlockState(pos.set(x, h, z));
            if (protectedBlock(old)) continue;
            if (!old.isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (Direction side : SIDES) {
                pos.set(x + side.getStepX(), h, z + side.getStepZ());
                if (!clip.isInside(pos) || !boundingBox.isInside(pos)) continue;
                var wall = level.getBlockState(pos);
                if (!wall.getFluidState().isEmpty() && !protectedBlock(wall))
                    level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }
}
