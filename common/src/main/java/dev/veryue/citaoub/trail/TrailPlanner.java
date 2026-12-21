package dev.veryue.citaoub.trail;

import dev.veryue.citaoub.trail.model.TrailPlan;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/** Local coordinates start on the last exterior landing block, facing downhill along +Z. */
public class TrailPlanner {
    static final int STEP = 6;
    static final int SIDE = 11;
    static final int N = SIDE * 12;
    static final int START = SIDE / 2;
    static final int INVALID = Integer.MIN_VALUE;
    private static final int ATTEMPTS = 3;
    private final int[] heights = new int[N];
    private final int[] costs = new int[N];
    private final int[] parent = new int[N];
    private final boolean[] closed = new boolean[N];
    private final long seed;

    private TrailPlanner(long seed, int height, TrailSurface terrain) {
        this.seed = seed;
        for (int i = 0; i < N; i++) heights[i] = terrain.ground(x(i), z(i));
        heights[START] = height;
        Arrays.fill(costs, Integer.MAX_VALUE);
        Arrays.fill(parent, -1);
        costs[START] = 0;
    }

    public static int widthForEntrance(int openingBlocks) {
        if (openingBlocks < 1) throw new IllegalArgumentException("Invalid entrance width");
        return openingBlocks <= 5 ? 2 : openingBlocks <= 9 ? 3 : openingBlocks <= 13 ? 4 : 5;
    }

    public static Optional<TrailPlan> plan(long seed, int width, int height, IntBinaryOperator ground) {
        return plan(seed, width, height, ground, plan -> true);
    }

    public static Optional<TrailPlan> plan(long seed, int width, int height, IntBinaryOperator ground,
                                    Predicate<TrailPlan> accept) {
        return plan(seed, width, height, ground, ground, accept);
    }

    public static Optional<TrailPlan> plan(long seed, int width, int height, IntBinaryOperator ground,
                                           IntBinaryOperator detail, Predicate<TrailPlan> accept) {
        if (width < 2 || width > 5) throw new IllegalArgumentException("Expected a trail width of 2 to 5");
        var terrain = new TrailSurface(ground, detail, width, seed);
        var search = new TrailPlanner(seed, height, terrain);
        search.routes();
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            int end = search.destination();
            if (end < 0) break;
            var plan = terrain.build(search.parent, search.heights, end, attempt < ATTEMPTS - 1);
            if (plan.isPresent() && accept.test(plan.get())) return plan;
            for (int i = 0; i < N; i++) {
                if (Math.abs(x(i) - x(end)) <= STEP && Math.abs(z(i) - z(end)) <= STEP) search.closed[i] = false;
            }
        }
        return Optional.empty();
    }

    public static int x(int i) {
        return (i % SIDE - START) * STEP;
    }

    public static int z(int i) {
        return i / SIDE * STEP;
    }

    public static int hash(long seed, int i) {
        long n = seed + i * 0x9E3779B97F4A7C15L;
        n = (n ^ n >>> 30) * 0xBF58476D1CE4E5B9L;
        n = (n ^ n >>> 27) * 0x94D049BB133111EBL;
        return (int) (n ^ n >>> 31);
    }

    // One shortest-path tree shares all search work between candidate trailheads.
    private void routes() {
        for (int step = 0; step < N; step++) {
            int p = -1;
            for (int i = 0; i < N; i++) {
                if (!closed[i] && costs[i] < Integer.MAX_VALUE && (p < 0 || costs[i] < costs[p])) p = i;
            }
            if (p < 0) return;
            closed[p] = true;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 || p == START && dz != 1) continue;
                    extend(p, dx, dz);
                }
            }
        }
    }

    private void extend(int p, int dx, int dz) {
        int prev = parent[p];
        int bend = 0;
        if (prev >= 0) {
            int ax = Integer.signum(x(p) - x(prev)), az = Integer.signum(z(p) - z(prev));
            bend = ax == dx && az == dz ? 0 : ax * dx + az * dz > 0 ? 4 : 14;
        }
        boolean diagonal = dx != 0 && dz != 0;
        int heading = dx + dz * SIDE;
        // Longer edges are only legal through an intervening ridge.
        for (int span = 1; span <= (diagonal ? 3 : 5); span++) {
            int q = p + heading * span;
            if (q < SIDE || q >= N || Math.abs(x(q) - x(p)) != Math.abs(dx * span * STEP)
                    || heights[q] == INVALID) return;
            int drop = heights[p] - heights[q];
            if (span == 1 && drop >= -2 && drop <= (diagonal ? 6 : 5)) {
                int grade = drop < 0 ? -drop * 10 : Math.max(0, drop - (diagonal ? 3 : 2));
                int cost = (diagonal ? 17 : 12) + grade * grade + (hash(seed, q) & 7);
                relax(p, q, cost + bend);
                return;
            }
            if (span > 1 && drop >= -1 && drop <= span * 4) {
                int cover = 0;
                for (int j = 1; j < span; j++) {
                    int depth = heights[p + heading * j] - heights[p] + drop * j / span;
                    if (depth < 2) return;
                    cover = Math.max(cover, depth);
                }
                if (cover >= 6) relax(p, q, bend + span * (diagonal ? 18 : 13) + 18);
                return;
            }
            if (drop > 0) return;
        }
    }

    private void relax(int p, int q, int edge) {
        int total = costs[p] + edge;
        if (total < costs[q]) {
            costs[q] = total;
            parent[q] = p;
        }
    }

    private int destination() {
        int best = -1, score = Integer.MIN_VALUE;
        for (int p = 6 * SIDE; p < N; p++) {
            if (!closed[p]) continue;
            int drop = heights[START] - heights[p];
            if (drop < 6) continue;
            int value = 2 * z(p) + 3 * Math.min(30, drop) - costs[p] / 2 + (hash(seed ^ 761, p) & 31);
            if (value > score) {
                best = p;
                score = value;
            }
        }
        return best;
    }

    private static final int MOUTH = 4;

    public static boolean sweep(TrailSurface surface, long seed, int[] route, int count, int[] heights) {
        int end = route[0], start = route[count - 1];
        for (int n = 1; n < count; n++) {
            // Keep bored spans and routes already doubling back on their surveyed axes.
            if (z(route[n - 1]) - z(route[n]) != STEP) return false;
        }
        int run = z(end), drop = heights[start] - heights[end];
        boolean steep = drop * 5 >= run * 2;
        int turns = Math.clamp((run - 2 * MOUTH) / (steep ? 11 : 15), 2, 4);
        int draw = hash(seed, end + 200);
        int side = (draw & 1) == 0 ? -1 : 1;
        int reach = (steep ? 11 : 6) + ((draw >>> 1) & 3);
        int lastX = 0, lastZ = 0, lastY = heights[start];
        for (int n = 0; n <= turns + 2; n++) {
            int nextX, nextZ, nextY;
            if (n == 0) {
                nextX = 0;
                nextZ = MOUTH;
                nextY = (2 * heights[route[count - 2]] + heights[start]) / 3;
            } else if (n > turns) {
                nextX = x(end);
                nextZ = n == turns + 1 ? run - MOUTH : run;
                nextY = n == turns + 1 ? (heights[end] + 2 * heights[route[1]]) / 3 : heights[end];
            } else {
                int jitter = Math.floorMod(hash(seed, n + 400), 3) - 1;
                nextZ = MOUTH + n * (run - 2 * MOUTH) / (turns + 1) + jitter;
                int a = route[count - 1 - nextZ / STEP], b = route[count - 2 - nextZ / STEP];
                int offset = nextZ % STEP;
                int grade = ((STEP - offset) * heights[a] + offset * heights[b] + STEP / 2) / STEP;
                int center = ((STEP - offset) * x(a) + offset * x(b)) / STEP;
                int aim = center + side * (reach + jitter);
                nextX = center;
                nextY = grade;
                int best = Integer.MAX_VALUE;
                for (int u = 2; u <= reach + 2; u++) {
                    int candidate = center + side * u;
                    if (Math.abs(candidate) > 30) break;
                    int natural = surface.ground(candidate, nextZ);
                    if (natural == INVALID) continue;
                    int y = Math.clamp(natural, grade - 2, grade + 2);
                    int cost = 2 * Math.abs(candidate - aim) + 3 * Math.abs(natural - y)
                            + 5 * Math.max(0, y - lastY);
                    if (cost < best) {
                        best = cost;
                        nextX = candidate;
                        nextY = y;
                    }
                }
                side = -side;
            }
            if (nextY > lastY + 1) nextY = lastY + 1;
            if (n == turns + 2 && nextY != heights[end]) return false;
            int span = nextZ - lastZ;
            int samples = 2 * (span + Math.abs(nextX - lastX));
            for (int j = 0; j <= samples; j++) {
                double t = (double) j / samples;
                double across = t * t * (3 - 2 * t);
                double forward = t + (steep ? 1.4 : 0.4) * (t - across);
                int cx = lastX + (int) Math.round(across * (nextX - lastX));
                int cz = lastZ + (int) Math.round(forward * span);
                int cy = lastY + (int) Math.round(t * (nextY - lastY));
                surface.sweep(cx, cy, cz);
            }
            lastX = nextX;
            lastY = nextY;
            lastZ = nextZ;
        }
        return true;
    }
}
