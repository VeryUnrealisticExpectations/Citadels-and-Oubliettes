package dev.veryue.citaoub.trail;

import dev.veryue.citaoub.trail.model.TrailCell;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;

/** Resolve the whole route before splitting it at chunk boundaries. */
public class TrailTreads {
    private static final int ABSENT = Integer.MIN_VALUE;
    private static final byte SLAB = 21;
    private static final StairsShape[] SHAPES = { StairsShape.STRAIGHT, StairsShape.INNER_LEFT,
            StairsShape.INNER_RIGHT, StairsShape.OUTER_LEFT, StairsShape.OUTER_RIGHT };
    private final Long2IntOpenHashMap floors = new Long2IntOpenHashMap();

    public TrailTreads() {
        floors.defaultReturnValue(ABSENT);
    }

    public void add(TrailCell cell) {
        floors.put(ChunkPos.pack(cell.x(), cell.z()), cell.y());
    }

    public byte[] encode(List<TrailCell> tile, List<TrailMarker> markers) {
        byte[] result = new byte[tile.size()];
        for (int i = 0; i < tile.size(); i++) {
            var c = tile.get(i);
            if (markers.stream().noneMatch(m -> m.getBoundingBox().isInside(c.x(), c.y() + 1, c.z()))) {
                result[i] = tread(c);
            }
        }
        return result;
    }

    private int neighbor(TrailCell c, Direction dir) {
        return floors.get(ChunkPos.pack(c.x() + dir.getStepX(), c.z() + dir.getStepZ()));
    }

    private byte tread(TrailCell c) {
        int y = c.y();
        Direction down = null;
        boolean climbs = false;
        for (var dir : Direction.Plane.HORIZONTAL) {
            int h = neighbor(c, dir);
            if (h > y) climbs = true;
            if (h == y - 1 && (down == null || neighbor(c, dir.getOpposite()) > neighbor(c, down.getOpposite()))) {
                down = dir;
            }
        }
        if (down == null) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                var side = dir.getClockWise();
                if (neighbor(c, dir) != y || neighbor(c, side) != y) continue;
                int x = c.x() + dir.getStepX() + side.getStepX();
                int z = c.z() + dir.getStepZ() + side.getStepZ();
                if (floors.get(ChunkPos.pack(x, z)) == y - 1) {
                    return neighbor(c, side.getOpposite()) > neighbor(c, dir.getOpposite())
                            ? corner(side, dir, false) : corner(dir, side, false);
                }
            }
            return 0;
        }
        var uphill = down.getOpposite();
        if (!climbs && neighbor(c, uphill) < y) return SLAB;
        for (var side : Direction.Plane.HORIZONTAL) {
            if (side.getAxis() != down.getAxis() && neighbor(c, side) == y - 1) {
                return corner(down, side, true);
            }
        }
        return (byte) (1 + uphill.get2DDataValue());
    }

    private static byte corner(Direction down, Direction side, boolean outer) {
        var facing = down.getOpposite();
        boolean left = side.getOpposite() == facing.getCounterClockWise();
        int shape = (outer ? 3 : 1) + (left ? 0 : 1);
        return (byte) (1 + facing.get2DDataValue() + 4 * shape);
    }

    // Values 1..4 keep the original straight stair encoding in saved starts.
    public static BlockState state(byte code) {
        if (code == SLAB) return Blocks.COBBLESTONE_SLAB.defaultBlockState();
        if (code < 1 || code > 20) return Blocks.COBBLESTONE.defaultBlockState();
        return Blocks.COBBLESTONE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.from2DDataValue((code - 1) & 3))
                .setValue(StairBlock.SHAPE, SHAPES[(code - 1) / 4]);
    }
}
