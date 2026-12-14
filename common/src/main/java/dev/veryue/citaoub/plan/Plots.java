package dev.veryue.citaoub.plan;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** A bounded two-dimensional occupancy and paving pass. Indexing has a 4+ block exterior guard. */
public class Plots {
    public static final int GATE_WIDTH = 7;
    private static final int HALF = GATE_WIDTH / 2;
    private static final int N = 256;
    private static final int ORIGIN = 128 * N + 128;
    private static final int[] NEIGHBORS = {-N, 1, -1, N};
    private static final int[] ARM = {-N, 1, N, -1};
    private final Map<String, Footprint> templates;
    private final Roster outer, inner;
    private Module approach;
    private final byte[] grade = new byte[N * N];
    private final byte[] flags = new byte[N * N];
    private static final byte WALL = 1, PATH = 2, STEP = 3, CHEEK = 4, PLOT = 5, AISLE = 6, VIEW = 7, LANE = 8;
    private final int[] queue = new int[N * N];
    private final char[] parent = new char[N * N];
    private final char[] prev = new char[N * N];
    private final int[] distance = new int[N * N];
    private final byte[] costs = new byte[N * N];
    private int[] destinations = new int[128];
    private int stops;
    private List<Module> modules;
    private SplittableRandom random;
    private int rise;

    public Plots(Map<String, Footprint> templates, Roster outer, Roster inner) {
        this.outer = outer;
        this.inner = inner;
        this.templates = templates;
    }

    public void begin(List<Module> modules, SplittableRandom random, int rise) {
        this.rise = rise;
        this.modules = modules;
        this.random = random;
        stops = 0;
        Arrays.fill(flags, (byte) 0);
        Arrays.fill(grade, (byte) -1);
    }

    public void release() {
        modules = null;
        random = null;
    }

    private void destination(int p) {
        if (stops == destinations.length) destinations = Arrays.copyOf(destinations, stops * 2);
        destinations[stops++] = p;
    }

    private static int at(int x, int z) {
        return ORIGIN + z * N + x;
    }

    private boolean wall(Module m) {
        var f = templates.get(m.id());
        if (Math.abs(m.worldX(f.left(), f.back())) > 123 || Math.abs(m.worldX(f.right(), f.front())) > 123
                || Math.abs(m.worldZ(f.left(), f.back())) > 123 || Math.abs(m.worldZ(f.right(), f.front())) > 123)
            return false;
        int d = switch (m.turn()) { case 0 -> 1; case 1 -> N; case 2 -> -1; default -> -N; };
        for (int z = f.back(); z <= f.front(); z++) {
            // Reserve the interior corners of the tower for its two doorways.
            boolean corner = f.role() == Role.CORNER && z <= 0;
            int left = corner ? f.left() : f.rowLeft(z);
            int right = corner ? f.right() : f.rowRight(z);
            int p = at(m.worldX(left, z), m.worldZ(left, z));
            for (int x = left; x <= right; x++, p += d) {
                if (flags[p] != 0) return false;
                flags[p] = WALL;
                grade[p] = (byte) m.y();
            }
        }
        return true;
    }

    public boolean fill(Ring ring, int first) {
        for (int i = first; i < modules.size(); i++) if (!wall(modules.get(i))) return false;
        int origin = at(0, (ring.front() + ring.back()) / 2);
        int level = ring.level();
        if (flags[origin] != 0) return false;
        queue[0] = origin;
        grade[origin] = (byte) level;
        int tail = 1;
        for (int head = 0; head < tail; head++) {
            int p = queue[head];
            for (int d : NEIGHBORS) {
                int next = p + d;
                if (flags[next] != 0) {
                    if (grade[next] != level) return false;
                } else if (grade[next] != level) {
                    if (next < N || next >= grade.length - N || level > 0 && grade[next] < 0) return false;
                    queue[tail++] = next;
                    grade[next] = (byte) level;
                }
            }
        }
        return true;
    }

    public boolean outerGate(Ring lower) {
        var gate = lower.gatehouse();
        var f = lower.walls().gate;
        int last = gate.z() + f.front() + 3;
        if (last > 123 || Math.abs(lower.gate()) > 117) return false;
        for (int z = gate.z() + f.back(); z <= last; z++) {
            for (int x = -HALF; x <= HALF; x++) {
                int p = at(lower.gate() + x, z);
                grade[p] = 0;
                flags[p] = PATH;
            }
        }
        approach = new Module(f.id(), lower.gate(), 0, last + 1, 0, false);
        return true;
    }

    public boolean innerGate(Ring upper) {
        var gate = upper.gatehouse();
        var f = upper.walls().gate;
        var landing = upper.walls().landing;
        var axis = landing.marker("gate/main");
        int start = gate.z() + f.front() + 1;
        int steps = start + landing.depth();
        if (steps + rise > 124 || Math.abs(upper.gate()) > 117) return false;
        for (int z = gate.z() + f.back(); z < steps + rise; z++) {
            for (int x = -HALF - 1; x <= HALF + 1; x++) {
                int p = at(upper.gate() + x, z);
                if (z >= start && (flags[p] != 0 || grade[p] != 0)) return false;
                if (z < start && Math.abs(x) > HALF) continue;
                grade[p] = (byte) (rise - Math.max(z - steps, 0));
                flags[p] = Math.abs(x) > HALF ? CHEEK : z >= steps ? STEP : PATH;
            }
        }
        modules.add(new Module(landing.id(), upper.gate() - axis.x(), rise, start - axis.z(), 0, false));
        destination(at(upper.gate(), gate.z() + f.marker("gate/main").z()));
        return true;
    }

    public boolean reserveView(Ring lower, Ring upper) {
        int first = upper.gatehouse().z() + upper.walls().gate.front() + 1;
        int last = lower.gatehouse().z() + lower.walls().gate.back() - 1;
        int left = Math.min(lower.gate(), upper.gate()) - 6;
        int right = Math.max(lower.gate(), upper.gate()) + 6;
        // Keep the full width of both offset approaches open to traffic and sight.
        for (int z = first; z <= last; z++) {
            for (int p = at(left, z); p <= at(right, z); p++) {
                if (flags[p] == 0) flags[p] = VIEW;
            }
        }
        int foot = first + upper.walls().landing.depth() + rise;
        return avenue(foot, upper.gate() - HALF, upper.gate() + HALF, last, lower.gate(), 0);
    }

    // Sweep the whole road width through each bend, including when the gates are far apart laterally.
    private boolean avenue(int first, int left, int right, int last, int gate, int level) {
        if (first > last) return false;
        int run = last - first - 2 * HALF;
        for (int z = first; z <= last; z++) {
            double from = run <= 0 ? 0 : Math.max(0, (z - first - 2 * HALF - 0.5) / run);
            double to = run <= 0 ? 1 : Math.min(1, (z - first + 0.5) / run);
            int west = left + (int) Math.round((gate - HALF - left) * (gate - HALF < left ? to : from));
            int east = right + (int) Math.round((gate + HALF - right) * (gate + HALF > right ? to : from));
            for (int p = at(west, z); p <= at(east, z); p++) {
                if (grade[p] != level || flags[p] != 0 && flags[p] != VIEW && flags[p] != AISLE) return false;
                flags[p] = PATH;
            }
        }
        return true;
    }

    public boolean keep(Ring ring, int offset) {
        var f = inner.pick(Role.KEEP, random).primary();
        int gap = ring.front() - ring.back() - f.depth() - ring.walls().corner.depth();
        if (gap < 0) return false;
        int z = ring.back() - f.back() + ring.walls().radius + (gap == 0 ? 0 : 1) + random.nextInt(1 + gap / 3);
        int x = 1 + random.nextInt(-2, 3) + offset;
        if (x + f.left() < -123 || x + f.right() > 123 || z + f.back() < -123 || z + f.front() > 123) return false;
        var keep = new Module(f.id(), x, rise, z, 0, false);
        var porch = f.entrances().stream().filter(e -> e.key().equals("access/main")).findFirst().orElseThrow();
        var main = porch.marker().placed(keep);
        for (int dz = f.back(); dz <= f.front(); dz++) {
            for (int dx = f.left(); dx <= f.right(); dx++) {
                boolean outside = dx < f.rowLeft(dz) || dx > f.rowRight(dz);
                if (dz == f.back() && outside) continue;
                int p = at(x + dx, z + dz);
                if (grade[p] != rise || flags[p] != 0) return false;
                boolean forecourt = z + dz >= main.z() && dx >= f.porchLeft() && dx <= f.porchRight();
                flags[p] = outside || forecourt ? AISLE : PLOT;
            }
        }
        int gateEdge = ring.gatehouse().z() + ring.walls().gate.back() - 1;
        if (!avenue(main.z(), main.x() - porch.right(), main.x() + porch.left(), gateEdge, ring.gate(), rise))
            return false;
        modules.add(keep);
        return true;
    }

    public int area(int level) {
        int area = 0;
        for (int i = 0; i < flags.length; i++) {
            if (grade[i] == level && flags[i] == 0) area++;
        }
        return area;
    }

    // Reuse the flood-fill buffers before routing the roads.
    public int findGaps(int minimum, int level) {
        int count = 0;
        Arrays.fill(parent, 0, N + 1, (char) 0);
        for (int p = N + 1; p < flags.length; p++) {
            if (grade[p] != level || flags[p] != 0) {
                parent[p] = 0;
                continue;
            }
            int side = 1 + Math.min(parent[p - 1], Math.min(parent[p - N], parent[p - N - 1]));
            parent[p] = (char) side;
            if (side >= minimum) queue[count++] = p - (minimum / 2) * (N + 1);
        }
        return count;
    }

    public int takeGap(int remaining) {
        int index = random.nextInt(remaining);
        int center = queue[index];
        queue[index] = queue[remaining - 1];
        return center;
    }

    public boolean placeInGap(Footprint home, int center, int turn, int margin) {
        int x = center % N - 128, z = center / N - 128;
        int offset = -(home.back() + home.front()) / 2;
        var origin = new Module(home.id(), x, 0, z, turn, false);
        return place(home, origin.worldX(0, offset), grade[center], origin.worldZ(0, offset), turn, margin);
    }

    public boolean place(Footprint f, int x, int y, int z, int turn, int margin) {
        if (x < -120 || x > 120 || z < -120 || z > 120) return false;
        if (grade[at(x, z)] != y || flags[at(x, z)] != 0) return false;
        var m = new Module(f.id(), x, y, z, turn, false);
        if (!clear(m, f.left(), f.right(), f.back(), f.front(), margin)) return false;
        int x0 = m.worldX(f.left(), f.back()), x1 = m.worldX(f.right(), f.front());
        int z0 = m.worldZ(f.left(), f.back()), z1 = m.worldZ(f.right(), f.front());
        for (int row = Math.min(z0, z1); row <= Math.max(z0, z1); row++) {
            Arrays.fill(flags, at(Math.min(x0, x1), row), at(Math.max(x0, x1), row) + 1, PLOT);
        }
        modules.add(m);
        return true;
    }

    public boolean clear(Module m, int left, int right, int back, int front, int margin) {
        int a = m.worldX(left, back), b = m.worldX(right, front);
        int c = m.worldZ(left, back), d = m.worldZ(right, front);
        int x0 = Math.min(a, b), x1 = Math.max(a, b), z0 = Math.min(c, d), z1 = Math.max(c, d);
        if (x0 < -120 || x1 > 120 || z0 < -120 || z1 > 120 || margin < 0
                || x0 - margin < -128 || z0 - margin < -128 || x1 + margin >= 128 || z1 + margin >= 128) return false;
        for (int z = z0 - margin; z <= z1 + margin; z++) {
            int last = at(x1 + margin, z);
            for (int i = at(x0 - margin, z); i <= last; i++) {
                if (flags[i] != 0 || grade[i] != m.y()) return false;
            }
        }
        return true;
    }

    public boolean roads(Ring lower, int lampSpacing) {
        for (Module m : modules) {
            var f = templates.get(m.id());
            for (var entrance : f.entrances()) {
                var marker = entrance.marker().placed(m);
                int dest = at(marker.x() + entrance.step() * marker.dx(), marker.z() + entrance.step() * marker.dz());
                destination(dest);
                if (entrance.step() == 0) {
                    // Access points may lie inside an overhanging roof. Open the marked lane to its edge.
                    var a = entrance.marker();
                    for (int x = a.x(), z = a.z(); x >= f.left() && x <= f.right() && z >= f.back() && z <= f.front();
                            x += a.dx(), z += a.dz()) {
                        int p = at(m.worldX(x, z), m.worldZ(x, z));
                        if (flags[p] != PATH) flags[p] = AISLE;
                    }
                }
            }
        }
        var origin = lower.walls().gate.marker("gate/main").placed(lower.gatehouse());
        int root = at(origin.x(), origin.z());
        routes(root);
        int lanes = 0;
        double length = 0;
        for (int i = 0; i < stops; i++) {
            int dest = destinations[i];
            if (parent[dest] == 0) return false;
            for (int p = dest; p != parent[p]; ) {
                int next = parent[p];
                parent[p] = (char) p;
                if (flags[p] != PATH && flags[p] != STEP && flags[p] != AISLE) {
                    int stride = Math.abs(p - next);
                    length += stride == 1 || stride == N ? 1 : Math.sqrt(2);
                }
                for (int z = -1; z <= 1; z++) {
                    for (int x = -1; x <= 1; x++) {
                        int q = p + z * N + x;
                        if (grade[p] != grade[q]) continue;
                        if (flags[q] == 0) {
                            flags[q] = LANE;
                            queue[lanes++] = q;
                        } else if (flags[q] == AISLE || flags[q] == VIEW) flags[q] = PATH;
                    }
                }
                p = next;
            }
        }
        for (Module m : modules) {
            for (var entrance : templates.get(m.id()).entrances()) {
                var a = entrance.marker();
                for (int n = 0; n < entrance.depth(); n++) {
                    for (int k = -entrance.left(); k <= entrance.right(); k++) {
                        int x = a.x() - a.dx() * n - k * a.dz();
                        int z = a.z() - a.dz() * n + k * a.dx();
                        flags[at(m.worldX(x, z), m.worldZ(x, z))] = PATH;
                    }
                }
            }
        }
        if (lampSpacing > 0) illuminate(lanes, (int) Math.round(length / lampSpacing), lampSpacing);
        for (int i = 0; i < lanes; i++) flags[queue[i]] = PATH;
        return true;
    }

    private void illuminate(int lanes, int wanted, int spacing) {
        // Only new paving can carry an arm. Gate tunnels and thresholds are part of other templates.
        Arrays.fill(parent, (char) 0);
        int separation = Math.max(3, spacing * 3 / 4);
        for (int remaining = lanes; remaining > 0 && wanted > 0; ) {
            int index = random.nextInt(remaining);
            int road = queue[index];
            queue[index] = queue[--remaining];
            queue[remaining] = road;
            if (parent[road] != 0 || flags[road] != LANE || !clearArm(road)) continue;
            int start = random.nextInt(4);
            for (int n = 0; n < 4; n++) {
                int turn = (start + n) & 3;
                int post = road - ARM[turn];
                if (grade[post] != grade[road] || flags[post] != 0) continue;
                if (!clearArm(post)) continue;
                var light = (grade[post] == 0 ? outer : inner).pick(Role.LAMP, random);
                if (light == null) break;
                modules.add(new Module(light.id(), post % N - 128, grade[post] + 1, post / N - 128, turn, false));
                shade(road, separation);
                flags[post] = PLOT;
                wanted--;
                break;
            }
        }
    }

    private boolean clearArm(int p) {
        // Fences would join a stall or wall even if only one side receives the chunk update.
        for (int d : NEIGHBORS) {
            byte next = flags[p + d];
            if (next != 0 && next != LANE) return false;
        }
        return true;
    }

    private void shade(int p, int radius) {
        int x = p % N, z = p / N;
        int left = Math.max(0, x - radius + 1), right = Math.min(N, x + radius);
        for (int row = Math.max(0, z - radius + 1); row < Math.min(N, z + radius); row++) {
            Arrays.fill(parent, row * N + left, row * N + right, (char) 1);
        }
    }

    private boolean open(int i) {
        return grade[i] >= 0 && flags[i] != PLOT && flags[i] != WALL && flags[i] != CHEEK;
    }

    // Interpolate seeded costs over eight-block patches so nearby routes share gentle bends.
    private void roadCosts() {
        int stride = N / 8 + 1;
        int[] field = new int[stride * stride];
        for (int i = 0; i < field.length; i++) field[i] = random.nextInt(8, 27);
        Arrays.fill(costs, (byte) 0);
        for (int p = 0; p < grade.length; p++) {
            if (!open(p)) continue;
            if (flags[p] == PATH) {
                costs[p] = 5;
                continue;
            }
            int x = p % N, z = p / N;
            int a = z / 8 * stride + x / 8;
            int u = x % 8, v = z % 8;
            int top = field[a] * (8 - u) + field[a + 1] * u;
            int bottom = field[a + stride] * (8 - u) + field[a + stride + 1] * u;
            int edge = open(p - 1) && open(p + 1) && open(p - N) && open(p + N) ? 0 : 9;
            costs[p] = (byte) (((8 - v) * top + v * bottom) / 64 + edge);
        }
    }

    private static final int[] MOVES = {-N, 1, -1, N, -N - 1, -N + 1, N - 1, N + 1};

    private void routes(int root) {
        roadCosts();
        Arrays.fill(distance, Integer.MAX_VALUE);
        Arrays.fill(parent, (char) 0);
        parent[root] = (char) root;
        distance[root] = 0;
        // Each move costs at most 49. Dijkstra needs only 64 rotating buckets.
        int[] heads = new int[64];
        prev[root] = 0;
        heads[0] = root;
        queue[root] = 0;
        int pending = 1;
        for (int cost = 0; pending > 0; cost++) {
            int bucket = cost % heads.length;
            while (heads[bucket] != 0) {
                int p = heads[bucket];
                heads[bucket] = queue[p];
                prev[queue[p]] = 0;
                pending--;
                for (int d : MOVES) {
                    int n = p + d;
                    if (costs[n] == 0 || distance[n] <= cost) continue;
                    int weight = costs[n];
                    if (Math.abs(d) != N && Math.abs(d) != 1) {
                        int side = p + (d < 0 ? -N : N);
                        int other = p + n - side;
                        if (costs[side] == 0 || costs[other] == 0 || grade[p] != grade[n]
                                || grade[p] != grade[side] || grade[p] != grade[other]) continue;
                        weight = (weight * 14 + 5) / 10;
                    } else if (grade[p] != grade[n] && !(Math.abs(d) == N && (flags[p] == STEP || flags[n] == STEP))) {
                        continue;
                    }
                    int next = cost + weight;
                    if (next >= distance[n]) continue;
                    if (distance[n] != Integer.MAX_VALUE) {
                        if (prev[n] == 0) heads[distance[n] % heads.length] = queue[n];
                        else queue[prev[n]] = queue[n];
                        prev[queue[n]] = prev[n];
                    } else pending++;
                    parent[n] = (char) p;
                    distance[n] = next;
                    int target = next % heads.length;
                    queue[n] = heads[target];
                    prev[queue[n]] = (char) n;
                    prev[n] = 0;
                    heads[target] = n;
                }
            }
        }
    }

    public Plan finish(int turn) {
        var columns = PackedColumns.from(grade, flags, N, turn, STEP, CHEEK, PATH, queue);
        if (columns == null) return null;
        modules.replaceAll(m -> m.turned(turn));
        return new Plan(modules, columns, rise, approach.turned(turn));
    }
}
