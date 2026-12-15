package dev.veryue.citaoub.terrain;

import dev.veryue.citaoub.plan.Plan;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public class GroundPiece extends StructurePiece implements TerrainPiece {
    private final byte[] cells;
    private final int baseY;
    private final boolean gradeAtCarvers;

    public GroundPiece(int x, int y, int z, int lowest, byte[] cells) {
        super(CastleTypes.GROUND, 0, new BoundingBox(x, y + (lowest > 8 ? 0 : lowest), z, x + 15, y + 8, z + 15));
        this.baseY = y;
        this.cells = cells;
        this.gradeAtCarvers = true;
    }

    public GroundPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(CastleTypes.GROUND, tag);
        this.cells = tag.getByteArray("Cells").filter(data -> data.length == 512).orElseThrow();
        this.baseY = tag.getInt("Y").orElseThrow();
        // Older starts may already have neighbors saved at CARVERS without any grading.
        this.gradeAtCarvers = tag.getBooleanOr("GradeAtCarvers", false);
    }

    public static void addPieces(StructurePiecesBuilder builder, Plan plan, int approach, int centerX, int baseY, int centerZ) {
        if ((centerX & 15) != 8 || (centerZ & 15) != 8) {
            throw new IllegalArgumentException("Castle origin must be the center of the start chunk");
        }
        GroundGrid grid = new GroundGrid(plan.columns(), centerX, centerZ);
        grid.approach(plan.approach(), approach);
        grid.slopes();
        int width = GroundGrid.SIZE / 16;
        int count = width * width;
        for (int n = 0; n < count; n++) {
            // Keep the structure reference position in the start chunk.
            int tile = (n + count / 2) % count;
            int tx = tile % width;
            int tz = tile / width;
            byte[] data = grid.tile(tx, tz);
            if (data == null) {
                if (n != 0) continue;
                data = new byte[512];
            }
            int lowest = 9;
            for (int k = 0; k < data.length; k += 2) {
                if (data[k] > 0) {
                    lowest = Math.min(lowest, GroundGrid.rise(data[k + 1]));
                }
            }
            builder.addPiece(new GroundPiece(centerX + tx * 16 - GroundGrid.RADIUS,
                    baseY, centerZ + tz * 16 - GroundGrid.RADIUS, lowest, data));
        }
    }

    @Override
    public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putByteArray("Cells", cells);
        tag.putInt("Y", baseY);
        if (gradeAtCarvers) tag.putBoolean("GradeAtCarvers", true);
    }

    @Override
    public boolean isCloseToChunk(ChunkPos pos, int distance) {
        // Only the actual buildings should influence the vanilla beardifier.
        return false;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
        if (gradeAtCarvers && level instanceof WorldGenRegion) {
            finishSurface(level, clip);
        } else {
            grade(level, generator, clip, false);
        }
    }

    @Override
    public void afterCarvers(WorldGenLevel level, ChunkGenerator generator, BoundingBox clip) {
        if (gradeAtCarvers) grade(level, generator, clip, true);
    }

    public void finishSurface(WorldGenLevel level, BoundingBox clip) {
        var cursor = new BlockPos.MutableBlockPos();
        for (int k = 0; k < cells.length; k += 2) {
            int type = cells[k];
            if (type == 0 || type == GroundGrid.SLOPE) continue;
            int x = boundingBox.minX() + (k >> 1 & 15);
            int z = boundingBox.minZ() + (k >> 5);
            int y = baseY + GroundGrid.rise(cells[k + 1]);
            if (!clip.isInside(x, y, z)) continue;
            cursor.set(x, y, z);
            var state = surface(type);
            if (level.getBlockState(cursor) != state) level.setBlock(cursor, state, Block.UPDATE_CLIENTS);
        }
    }

    private void grade(WorldGenLevel level, ChunkGenerator generator, BoundingBox clip, boolean early) {
        // The carver task still uses worldgen heightmaps. Minecraft primes final maps before decoration.
        var topMap = early ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE;
        var floorMap = early ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        var cursor = new BlockPos.MutableBlockPos();
        for (int k = 0; k < cells.length; k += 2) {
            int type = cells[k];
            if (type == 0) continue;
            int x = boundingBox.minX() + (k >> 1 & 15);
            int z = boundingBox.minZ() + (k >> 5);
            if (!clip.isInside(x, baseY, z)) continue;
            int data = cells[k + 1] & 255;
            int y = baseY + GroundGrid.rise(data);
            int retain = data & 15;
            int top = Math.min(clip.maxY(), level.getHeight(topMap, x, z) - 1);
            if (type == GroundGrid.SLOPE) {
                int natural = Math.min(top, level.getHeight(floorMap, x, z) - 1);
                while (natural > clip.minY()) {
                    BlockState state = level.getBlockState(cursor.set(x, natural, z));
                    if (Heightmap.Types.OCEAN_FLOOR.isOpaque().test(state)
                            && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(Blocks.BEE_NEST)) break;
                    natural--;
                }
                double t = retain / 16.0;
                y += (int) Math.round((natural - y) * t * t * (3 - 2 * t));
                if (y == natural || y < generator.getSeaLevel()) continue;
                retain = 0;
            }
            if (y < clip.minY() || y > clip.maxY()) continue;
            for (int h = y + 1; h <= top; h++) {
                cursor.set(x, h, z);
                if (!level.getBlockState(cursor).isAir()) level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int h = y - 1; h >= clip.minY(); h--) {
                cursor.set(x, h, z);
                BlockState old = level.getBlockState(cursor);
                if (old.is(Blocks.BEDROCK)) break;
                int depth = y - h;
                if (depth > Math.max(2, retain) && old.isSolidRender() && !old.is(BlockTags.LOGS)) break;
                Block block = depth <= retain ? Blocks.STONE_BRICKS : depth <= 2 ? Blocks.DIRT : Blocks.STONE;
                if (!old.is(block)) level.setBlock(cursor, block.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            BlockState surface = early && type != GroundGrid.SLOPE ? Blocks.DIRT.defaultBlockState() : surface(type);
            cursor.set(x, y, z);
            if (level.getBlockState(cursor) != surface) level.setBlock(cursor, surface, Block.UPDATE_CLIENTS);
        }
    }

    public BoundingBox finishBorder(WorldGenLevel level, ChunkPos center) {
        int cx = boundingBox.minX() >> 4, cz = boundingBox.minZ() >> 4;
        if (center.getChessboardDistance(cx, cz) != 1) return null;
        var neighbor = level.getChunk(cx, cz);
        var status = neighbor.getPersistedStatus();
        if (status != ChunkStatus.FEATURES && status != ChunkStatus.INITIALIZE_LIGHT) return null;
        var cursor = new BlockPos.MutableBlockPos();
        BoundingBox damage = null;
        for (int k = 0; k < cells.length; k += 2) {
            int type = cells[k];
            if (type == 0 || type == GroundGrid.SLOPE) continue;
            int x = boundingBox.minX() + (k >> 1 & 15);
            int z = boundingBox.minZ() + (k >> 5);
            int y = baseY + GroundGrid.rise(cells[k + 1]);
            boolean road = type == GroundGrid.COBBLE || type == GroundGrid.STONE_PATH
                    || type == GroundGrid.GRAVEL_PATH || type >= 3 && type <= 6;
            if (road) {
                for (int h = y + 1; h <= y + 2; h++) {
                    if (neighbor.getBlockState(cursor.set(x, h, z)).is(BlockTags.LOGS))
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            var floor = neighbor.getBlockState(cursor.set(x, y, z));
            // A lake reaching across the seam can cut through both grade and template.
            boolean cut = floor.isAir() || floor.is(Blocks.LAVA) || type != GroundGrid.STONE_PATH && floor.is(Blocks.STONE);
            for (int h = y - 2; h <= y + 4 && !cut; h++) {
                var block = neighbor.getBlockState(cursor.set(x, h, z));
                cut = block.is(Blocks.CAVE_AIR) || block.is(Blocks.LAVA);
            }
            if (!cut) continue;
            int depth = cells[k + 1] & 15;
            for (int h = y - Math.max(2, depth); h < y; h++) {
                var support = y - h <= depth ? Blocks.STONE_BRICKS : Blocks.DIRT;
                level.setBlock(cursor.set(x, h, z), support.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(cursor.set(x, y, z), surface(type), Block.UPDATE_CLIENTS);
            for (int h = y + 1; h <= y + 8; h++) {
                var block = neighbor.getBlockState(cursor.set(x, h, z));
                if (block.is(Blocks.CAVE_AIR) || block.is(Blocks.LAVA) || block.is(Blocks.STONE))
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (damage == null) damage = new BoundingBox(x, y, z, x, y + 8, z);
            else {
                damage.encapsulate(cursor.set(x, y, z));
                damage.encapsulate(cursor.set(x, y + 8, z));
            }
        }
        return damage;
    }

    private static BlockState surface(int type) {
        return switch (type) {
            case GroundGrid.COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
            case GroundGrid.STONE_PATH -> Blocks.STONE.defaultBlockState();
            case GroundGrid.GRAVEL_PATH -> Blocks.GRAVEL.defaultBlockState();
            case 3 -> stair(Direction.NORTH);
            case 4 -> stair(Direction.SOUTH);
            case 5 -> stair(Direction.EAST);
            case 6 -> stair(Direction.WEST);
            case GroundGrid.RETAINING -> Blocks.POLISHED_ANDESITE.defaultBlockState();
            case GroundGrid.CORNER -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            default -> Blocks.GRASS_BLOCK.defaultBlockState();
        };
    }

    private static BlockState stair(Direction direction) {
        return Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, direction);
    }
}
