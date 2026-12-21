package dev.veryue.citaoub.trail;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;

import dev.veryue.citaoub.trail.model.TrailPlan;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Search a coarse lattice, then sample the chosen footprint at the Overworld noise cell spacing. */
public class TrailSurvey implements IntBinaryOperator {
    private static final int GAP = 12;
    private static final int RADIUS = 72 / 4 + 1;
    private static final int SIDE = 2 * RADIUS + 1;
    private final Structure.GenerationContext context;
    private final int[] heights = new int[13 * 13];
    private final int[] detail = new int[SIDE * SIDE];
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
        Arrays.fill(detail, Integer.MAX_VALUE);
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
            heights[i] = estimate(x + dx * GAP, z + dz * GAP, origin + 16);
        }
        return heights[i];
    }

    // Bracket the surface from the expected elevation instead of scanning down from the build limit.
    private int estimate(int blockX, int blockZ, int hint) {
        var density = context.randomState().router().finalDensity();
        int bottom = Math.max(context.chunkGenerator().getSeaLevel() - 8, origin - 80);
        int top = Math.min(context.heightAccessor().getMaxY(), origin + 40) & ~7;
        if (top < bottom) return bottom - 1;
        int y = Math.clamp(hint, (bottom + 7) & ~7, top) & ~7;
        double d = density.compute(new DensityFunction.SinglePointContext(blockX, y, blockZ));
        int step = d > 0 ? 8 : -8;
        while (y + step >= bottom && y + step <= top) {
            double next = density.compute(new DensityFunction.SinglePointContext(blockX, y + step, blockZ));
            if ((next > 0) != (d > 0)) return y + (int) Math.floor(step * d / (d - next));
            y += step;
            d = next;
        }
        return step > 0 ? top : bottom - 1;
    }

    private int corner(int bx, int bz) {
        int i = ((bz >> 2) - (z >> 2) + RADIUS) * SIDE + (bx >> 2) - (x >> 2) + RADIUS;
        if (detail[i] != Integer.MAX_VALUE) return detail[i];
        int expected = interpolate(Math.clamp(bx - x, -72, 72), Math.clamp(bz - z, -72, 72));
        int y = estimate(bx, bz, expected + 4);
        // A thin shelf above a cave can sit between two air samples eight blocks apart.
        if (y < expected - 3) {
            var density = context.randomState().router().finalDensity();
            for (int h = expected; h > y && h >= expected - 4; h -= 2) {
                if (density.compute(new DensityFunction.SinglePointContext(bx, h, bz)) > 0) {
                    y = h;
                    break;
                }
            }
        }
        detail[i] = y;
        return y;
    }

    public int surface(int side, int ahead) {
        int bx = x + ahead * forward.getStepX() + side * forward.getStepZ();
        int bz = z + ahead * forward.getStepZ() - side * forward.getStepX();
        int u = bx & 3, v = bz & 3;
        bx -= u;
        bz -= v;
        int a = corner(bx, bz) * (4 - u) + corner(bx + 4, bz) * u;
        int b = corner(bx, bz + 4) * (4 - u) + corner(bx + 4, bz + 4) * u;
        return Math.clamp(Math.floorDiv(a * (4 - v) + b * v + 8, 16),
                context.chunkGenerator().getSeaLevel(), context.heightAccessor().getMaxY() - 6);
    }

    @Override
    public int applyAsInt(int side, int ahead) {
        if (side == 0 && ahead == 0) return origin;
        int dx = ahead * forward.getStepX() + side * forward.getStepZ();
        int dz = ahead * forward.getStepZ() - side * forward.getStepX();
        if (Math.abs(dx) > 72 || Math.abs(dz) > 72) return TrailPlanner.INVALID;
        int y = interpolate(dx, dz);
        return y < context.chunkGenerator().getSeaLevel() || y + 6 > context.heightAccessor().getMaxY()
                ? TrailPlanner.INVALID : y;
    }

    private int interpolate(int dx, int dz) {
        int i = Math.min(5, Math.floorDiv(dx, GAP)), j = Math.min(5, Math.floorDiv(dz, GAP));
        int u = dx - i * GAP, v = dz - j * GAP;
        int a = sample(i, j) * (GAP - u) + sample(i + 1, j) * u;
        int b = sample(i, j + 1) * (GAP - u) + sample(i + 1, j + 1) * u;
        return Math.floorDiv(a * (GAP - v) + b * v + GAP * GAP / 2, GAP * GAP);
    }
}
