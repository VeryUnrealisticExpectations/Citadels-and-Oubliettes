package dev.veryue.citaoub.trail;

import dev.veryue.citaoub.trail.model.TrailCell;
import dev.veryue.citaoub.trail.model.TrailPlan;

import static dev.veryue.citaoub.trail.TrailPlanner.INVALID;
import static dev.veryue.citaoub.trail.TrailPlanner.STEP;
import static dev.veryue.citaoub.trail.TrailPlanner.hash;
import static dev.veryue.citaoub.trail.TrailPlanner.x;
import static dev.veryue.citaoub.trail.TrailPlanner.z;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** Sweep the centerline, then check the full width and both shoulders before committing. */
public class TrailSurface {
    private static final int FIT_PASSES = 12;
    private static final int SIZE = 80;
    private static final int EMPTY = Integer.MAX_VALUE;
    private static final int[] NEIGHBORS = {1, -1, SIZE, -SIZE};
    private final IntBinaryOperator surface;
    private final IntBinaryOperator detail;
    private final boolean[] fixed = new boolean[SIZE * SIZE];
    private final int width;
    private final long seed;
    private final int[] ground = new int[SIZE * SIZE];
    private final int[] floor = new int[SIZE * SIZE];
    private final int[] route = new int[TrailPlanner.N];

    public TrailSurface(IntBinaryOperator surface, int width, long seed) {
        this(surface, surface, width, seed);
    }

    public TrailSurface(IntBinaryOperator surface, IntBinaryOperator detail, int width, long seed) {
        this.detail = detail;
        this.surface = surface;
        this.width = width;
        this.seed = seed;
        Arrays.fill(ground, EMPTY);
    }

    private int index(int x, int z) {
        return (z + 4) * SIZE + x + SIZE / 2;
    }

    public int ground(int x, int z) {
        int i = index(x, z);
        if (ground[i] == EMPTY) ground[i] = surface.applyAsInt(x, z);
        return ground[i];
    }

    public Optional<TrailPlan> build(int[] parent, int[] height, int end, boolean allowBends) {
        int count = 0;
        for (int i = end; i >= 0; i = parent[i]) route[count++] = i;
        Arrays.fill(floor, EMPTY);
        Arrays.fill(fixed, false);
        boolean curved = allowBends && TrailPlanner.sweep(this, seed, route, count, height);
        if (!curved) {
            Arrays.fill(floor, EMPTY);
            followRoute(height, count);
        }
        var cells = new ArrayList<TrailCell>();
        for (int i = 0; i < floor.length; i++) {
            int y = floor[i];
            if (y == EMPTY) continue;
            int x = i % SIZE - SIZE / 2;
            int z = i / SIZE - 4;
            int cover = ground(x, z);
            if (cover == INVALID || cover < y - 5) return Optional.empty();
            for (int offset : NEIGHBORS) {
                int other = floor[i + offset];
                if (other != EMPTY && Math.abs(y - other) > 1) return Optional.empty();
            }
            cells.add(new TrailCell(x, y, z, fixed[i] && cover >= y + 6, false, false));
        }
        int lanes = cells.size();
        if (!mark(cells, route[count - 1], route[count - 2], height[TrailPlanner.START], curved)
                || !mark(cells, end, route[1], height[end], curved)) return Optional.empty();
        fit(cells, lanes, end, height[end]);
        return Optional.of(new TrailPlan(width, cells));
    }

    private void fit(ArrayList<TrailCell> cells, int lanes, int end, int endY) {
        int[] target = new int[floor.length];
        int last = index(x(end), z(end));
        for (int n = lanes; n < cells.size(); n++) {
            var pad = cells.get(n);
            for (int offset : NEIGHBORS) {
                int i = index(pad.x(), pad.z()) + offset;
                if (floor[i] != EMPTY && Math.abs(floor[i] - pad.y()) <= 1) fixed[i] = true;
            }
        }
        for (int n = 0; n < lanes; n++) {
            var c = cells.get(n);
            int i = index(c.x(), c.z());
            if (fixed[i] || c.z() == 0) {
                target[i] = c.y();
            } else if (i == last) {
                target[i] = endY;
            } else {
                target[i] = detail == surface ? ground[i] : detail.applyAsInt(c.x(), c.z());
            }
        }

        // Start with the connected sweep. Each move respects all four neighbors, even across bends.
        for (int pass = 0; pass < FIT_PASSES; pass++) {
            boolean changed = false;
            for (int n = 0; n < lanes; n++) {
                var c = cells.get(n);
                int i = index(c.x(), c.z());
                if (fixed[i] || c.z() == 0) continue;
                int sum = target[i] * 2, count = 2;
                int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
                for (int offset : NEIGHBORS) {
                    int other = floor[i + offset];
                    if (other == EMPTY) continue;
                    low = Math.max(low, other - 1);
                    high = Math.min(high, other + 1);
                    sum += target[i + offset];
                    count++;
                }
                int aim = i == last ? endY : Math.floorDiv(sum + count / 2, count);
                int fitted = Math.clamp(aim, low, high);
                if (floor[i] != fitted) {
                    floor[i] = fitted;
                    changed = true;
                }
            }
            if (!changed) break;
        }
        for (int n = 0; n < lanes; n++) {
            var c = cells.get(n);
            int y = floor[index(c.x(), c.z())];
            if (y != c.y()) cells.set(n, new TrailCell(c.x(), y, c.z(), false, false, false));
        }
    }

    private void followRoute(int[] height, int count) {
        for (int n = count - 1; n > 0; n--) {
            int a = route[n], b = route[n - 1];
            int length = Math.max(Math.abs(x(b) - x(a)), Math.abs(z(b) - z(a)));
            for (int j = 0; j <= length; j++) {
                double t = (double) j / length;
                int prev = n + 1 < count ? route[n + 1] : a;
                int next = n > 1 ? route[n - 2] : b;
                int cx = curve(x(prev), x(a), x(b), x(next), length, t);
                int cz = curve(z(prev), z(a), z(b), z(next), length, t);
                int y = (int) Math.round(height[a] + t * (height[b] - height[a]));
                sweep(cx, y, cz, length > STEP);
            }
        }
    }

    public void sweep(int cx, int y, int cz) {
        sweep(cx, y, cz, false);
    }

    private void sweep(int cx, int y, int cz, boolean tunnel) {
        int low = -(width / 2);
        for (int dz = low; dz < low + width; dz++) {
            if (cz + dz < 0) continue;
            for (int dx = low; dx < low + width; dx++) {
                int k = index(cx + dx, cz + dz);
                if (tunnel) fixed[k] = true;
                if (floor[k] != EMPTY) continue;
                int level = y;
                for (int offset : NEIGHBORS) {
                    int other = floor[k + offset];
                    if (other != EMPTY) level = Math.clamp(level, other - 1, other + 1);
                }
                floor[k] = level;
            }
        }
    }

    // Cubic interpolation rounds corners without pulling a long tunnel away from its surveyed axis.
    private static int curve(int prev, int a, int b, int next, int length, double t) {
        double p = a + t * (b - a);
        if (length == STEP) {
            int direction = Integer.signum(b - a);
            double in = Integer.signum(a - prev) - direction;
            double out = Integer.signum(next - b) - direction;
            p += 0.5 * STEP * t * (1 - t) * ((1 - t) * in - t * out);
        }
        return (int) Math.round(p);
    }

    private boolean mark(ArrayList<TrailCell> cells, int end, int inward, int y, boolean curved) {
        int draw = hash(seed, end == TrailPlanner.START ? -1 : -2);
        int alongX = curved ? 0 : Integer.signum(x(inward) - x(end));
        int alongZ = Integer.signum(z(inward) - z(end));
        for (int radius = draw & 1; radius >= 0; radius--) {
            for (int attempt = 0; attempt < 2; attempt++) {
                int side = ((draw >>> 1) & 1) == attempt ? -1 : 1;
                int dx = alongZ * side, dz = -alongX * side;
                int inset = radius + (alongX != 0 && alongZ != 0 && width % 2 == 0 ? 2 : 1);
                int x = x(end) + alongX * inset;
                int z = z(end) + alongZ * inset;
                // Start at the shoulder of the square sweep. On diagonals move one
                // cardinal step beyond its corner so the pad still touches the paving.
                x += dx * ((dx < 0 ? width / 2 : (width - 1) / 2) + radius + 1);
                z += dz * ((dz < 0 ? width / 2 : (width - 1) / 2) + radius + (dx == 0 ? 1 : 0));
                if (z - radius < 0 || !fits(x, z, y, radius)) continue;
                for (int u = -radius; u <= radius; u++) {
                    for (int v = -radius; v <= radius; v++) {
                        boolean center = u == 0 && v == 0;
                        cells.add(new TrailCell(x + u, y, z + v, false, center, center && radius == 1));
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean fits(int x, int z, int y, int radius) {
        boolean adjacent = false;
        for (int u = x - radius; u <= x + radius; u++) {
            for (int v = z - radius; v <= z + radius; v++) {
                if (floor[index(u, v)] != EMPTY) return false;
                for (int offset : NEIGHBORS) {
                    int lane = floor[index(u, v) + offset];
                    if (lane != EMPTY && Math.abs(lane - y) <= 1) adjacent = true;
                }
                int h = ground(u, v);
                if (h == INVALID || h < y - 3 || h > y + 3) return false;
            }
        }
        return adjacent;
    }
}
