package dev.veryue.citaoub.trail;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;

import dev.veryue.citaoub.trail.model.TrailPlan;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Limit expensive generator calls to a coarse lattice. Placement reads the actual carved rock. */
public class TrailSurvey implements IntBinaryOperator {
    private static final int GAP = 12;
    private final Structure.GenerationContext context;
    private final int[] heights = new int[13 * 13];
    private final int x;
    private final int z;
    private final int origin;
    private Direction forward;

    public TrailSurvey(Structure.GenerationContext context, int x, int z) {
        this(context, x, z, Direction.SOUTH);
    }

    public TrailSurvey(Structure.GenerationContext context, int x, int z, Direction forward) {
        this.forward = forward;
        this.context = context;
        this.x = x;
        this.z = z;
        Arrays.fill(heights, Integer.MAX_VALUE);
        origin = context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState());
        heights[6 * 13 + 6] = origin;
    }

    public Direction downhill(int y) {
        int best = Integer.MIN_VALUE;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int near = sample(2 * dir.getStepX(), 2 * dir.getStepZ());
            int far = sample(5 * dir.getStepX(), 5 * dir.getStepZ());
            int drop = y - far;
            int score = Math.min(drop, 27) - Math.abs(drop - 24) / 2 - Math.abs(near - y + 8) / 2;
            if (score > best) {
                best = score;
                forward = dir;
            }
        }
        return forward;
    }

    public boolean exposed(TrailPlan plan) {
        for (var c : plan.cells()) {
            if (!c.post()) continue;
            int mx = x + c.z() * forward.getStepX() + c.x() * forward.getStepZ();
            int mz = z + c.z() * forward.getStepZ() - c.x() * forward.getStepX();
            int surface = context.chunkGenerator().getFirstOccupiedHeight(mx, mz, Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(), context.randomState());
            if (surface < c.y() - 5 || surface > c.y() + 4) return false;
        }
        return true;
    }

    private int sample(int dx, int dz) {
        int i = (dz + 6) * 13 + dx + 6;
        if (heights[i] == Integer.MAX_VALUE) {
            heights[i] = estimate(x + dx * GAP, z + dz * GAP);
        }
        return heights[i];
    }

    // Evaluate only the aligned density corners near the landing instead of instantiating
    // a noise chunk, aquifer and all interpolation caches for every column.
    private int estimate(int blockX, int blockZ) {
        var density = context.randomState().router().finalDensity();
        int bottom = Math.max(context.chunkGenerator().getSeaLevel() - 8, origin - 80);
        int top = Math.min(context.heightAccessor().getMaxY(), origin + 40) & ~7;
        double above = 0;
        for (int y = top; y >= bottom; y -= 8) {
            double d = density.compute(new DensityFunction.SinglePointContext(blockX, y, blockZ));
            if (d > 0) return y == top ? top : y + (int) (8 * d / (d - above));
            above = d;
        }
        return bottom - 1;
    }

    @Override
    public int applyAsInt(int side, int ahead) {
        if (side == 0 && ahead == 0) return origin;
        int dx = ahead * forward.getStepX() + side * forward.getStepZ();
        int dz = ahead * forward.getStepZ() - side * forward.getStepX();
        if (Math.abs(dx) > 72 || Math.abs(dz) > 72) return TrailPlanner.INVALID;
        int i = Math.min(5, Math.floorDiv(dx, GAP)), j = Math.min(5, Math.floorDiv(dz, GAP));
        int u = dx - i * GAP, v = dz - j * GAP;
        int a = sample(i, j) * (GAP - u) + sample(i + 1, j) * u;
        int b = sample(i, j + 1) * (GAP - u) + sample(i + 1, j + 1) * u;
        int y = Math.floorDiv(a * (GAP - v) + b * v + GAP * GAP / 2, GAP * GAP);
        return y < context.chunkGenerator().getSeaLevel() || y + 6 > context.heightAccessor().getMaxY()
                ? TrailPlanner.INVALID : y;
    }
}
