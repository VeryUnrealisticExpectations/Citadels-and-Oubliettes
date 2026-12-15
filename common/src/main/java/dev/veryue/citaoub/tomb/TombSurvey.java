package dev.veryue.citaoub.tomb;

import java.util.Optional;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Test the unmodified terrain before creating any pieces. Local depth runs into the hillside. */
public class TombSurvey {
    private final IntBinaryOperator terrain;
    private final int x;
    private final int z;
    private final int surface;

    public TombSurvey(IntBinaryOperator terrain, int x, int z) {
        this.terrain = terrain;
        this.x = x;
        this.z = z;
        surface = terrain.applyAsInt(x, z);
    }

    private int height(Direction outward, int side, int depth) {
        return terrain.applyAsInt(x - depth * outward.getStepX() + side * outward.getStepZ(),
                z - depth * outward.getStepZ() - side * outward.getStepX());
    }

    public Optional<TombSite> cairn(int minimumY, int maxRelief) {
        if (surface < minimumY) return Optional.empty();
        int low = surface, high = surface;
        Direction downhill = Direction.SOUTH;
        int best = Integer.MAX_VALUE;
        for (var dir : Direction.Plane.HORIZONTAL) {
            int rim = height(dir, 0, -10);
            int corner = height(dir, 8, -8);
            low = Math.min(low, Math.min(rim, corner));
            high = Math.max(high, Math.max(rim, corner));
            if (high - low > maxRelief) return Optional.empty();
        }
        for (var dir : Direction.Plane.HORIZONTAL) {
            int drop = height(dir, 0, -30);
            if (drop < best) {
                best = drop;
                downhill = dir;
            }
        }
        int grade = low + (high - low) / 2;
        if (grade < minimumY || Math.abs(grade - surface) > 2) return Optional.empty();
        for (int side : new int[]{0, -3, 3}) {
            int approach = height(downhill, side, -15);
            if (approach < grade - 4 || approach > grade + 2) return Optional.empty();
        }
        return Optional.of(new TombSite(new BlockPos(x, grade, z).relative(downhill, 15), downhill));
    }

    public Optional<TombSite> vault(int minimumY, int cover) {
        if (surface < minimumY - 6) return Optional.empty();
        int[] rim = new int[4];
        for (var dir : Direction.Plane.HORIZONTAL) rim[dir.get2DDataValue()] = height(dir, 0, 10);
        for (var dir : Direction.Plane.HORIZONTAL) {
            int ridge = rim[dir.get2DDataValue()];
            int toe = rim[dir.getOpposite().get2DDataValue()];
            if (ridge - toe < 9) continue;
            for (int offset : new int[]{0, -5, 5}) {
                int ground = offset == 0 ? surface : height(dir, 0, offset);
                int front = height(dir, 0, offset - 4);
                int grade = Math.max(minimumY, Math.max(ground - 4, front - 1));
                if (ground < grade || front < grade - 5) continue;
                if (!enclosed(dir, offset, grade, cover)) continue;
                return Optional.of(new TombSite(new BlockPos(x, grade, z).relative(dir, -offset), dir));
            }
        }
        return Optional.empty();
    }

    private boolean enclosed(Direction dir, int offset, int grade, int cover) {
        if (height(dir, 0, offset + 7) < grade + 11 + cover) return false;
        for (int side : new int[]{-5, 5}) {
            int foot = height(dir, side, offset);
            if (foot < grade - 3 || foot > grade + 8) return false;
            if (height(dir, side, offset + 6) < grade + 6) return false;
        }
        for (int d : new int[]{7, 16, 24, 12, 20}) {
            int depth = d + offset;
            if (d != 7 && height(dir, 0, depth) < grade + 11 + cover) return false;
            for (int sign : new int[]{-1, 1}) {
                if (height(dir, 8 * sign, depth) < grade + 8 + cover
                        || height(dir, 4 * sign, depth) < grade + 10 + cover
                        || height(dir, 2 * sign, depth) < grade + 11 + cover) return false;
            }
        }
        return true;
    }
}
