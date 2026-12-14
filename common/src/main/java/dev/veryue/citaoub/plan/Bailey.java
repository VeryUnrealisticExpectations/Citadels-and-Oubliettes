package dev.veryue.citaoub.plan;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;

public class Bailey {
    private final Map<String, Integer> counts = new HashMap<>();
    private final Plots site;
    private final SplittableRandom random;
    private final Map<String, Integer> weights;
    private final int radius;

    public Bailey(Plots site, SplittableRandom random, Map<String, Integer> weights, int size) {
        this.site = site;
        this.random = random;
        this.weights = weights;
        radius = size / 2;
    }

    public boolean populate(Ring lower, Ring upper, Roster outer, Roster inner) {
        if (upper != null && !well(upper, 1)) return false;
        int area = site.area(0);
        businesses(outer, 0, false);
        var market = outer.pick(Role.MARKET, random);
        int chance = market == null ? 0 : market.chance(weights);
        int markets = market == null ? 0 : 1 + area / 15000;
        boolean hasMarket = false;
        for (int district = 0; district < markets; district++) {
            int pairs = 0;
            for (int i = 0; i < 3 + area / (3200 * markets); i++) {
                if (random.nextInt(100) < chance) pairs++;
            }
            if (pairs > 0) {
                hasMarket |= market(lower, market.primary(), Math.max(2, pairs), district == 0, true)
                        || market(lower, market.primary(), Math.max(3, pairs), district == 0, false);
            }
        }
        if (!hasMarket && chance > 0 && chance >= market.chance()) return false;
        if (!well(lower, Math.min(3, 1 + area / 7500))) return false;
        businesses(outer, 0, true);
        if (!homes(outer, area, 0)) return false;
        if (upper == null || inner.empty()) return true;
        int level = upper.level();
        int space = site.area(level);
        businesses(inner, level, false);
        businesses(inner, level, true);
        return homes(inner, space, level);
    }

    private boolean choose(ModuleRule b) {
        return counts.getOrDefault(b.id(), 0) < b.maxCount() && random.nextInt(100) < b.chance(weights);
    }

    private void businesses(Roster roster, int level, boolean late) {
        for (var b : roster.businesses()) {
            if (b.afterMarket() != late) continue;
            for (int slot = 0; slot < b.maxCount(); slot++) {
                if (!choose(b)) continue;
                for (int i = 0; i < 384; i++) {
                    if (attempt(b, level, b.clearance())) break;
                }
            }
        }
    }

    private boolean homes(Roster roster, int area, int level) {
        int placed = 0, requested = 0;
        for (var home : roster.homes()) if (required(home)) requested++;
        for (var home : roster.compact()) if (required(home)) requested++;
        if (!roster.homes().isEmpty()) {
            for (int i = 0; i < area / 4 || placed < 5 && i < area; i++) {
                var home = roster.homes().get(random.nextInt(roster.homes().size()));
                int margin = placed < 5 && i > area / 6 ? 2 : 3;
                if (choose(home) && attempt(home, level, Math.max(home.clearance(), margin))) placed++;
            }
        }
        if (!roster.compact().isEmpty()) placed += fillGaps(roster, area, level);
        return placed >= Math.min(requested, 3);
    }

    private boolean required(ModuleRule b) {
        return b.countsTowardMinimum() && counts.getOrDefault(b.id(), 0) < b.maxCount()
                && b.chance(weights) >= b.chance() && b.chance(weights) > 0;
    }

    private int fillGaps(Roster roster, int area, int level) {
        int placed = 0;
        for (int left = site.findGaps(roster.gapSize(), level); left > 0 && placed < area / 650; left--) {
            int center = site.takeGap(left);
            var b = roster.compact().get(random.nextInt(roster.compact().size()));
            if (!choose(b)) continue;
            int turn = random.nextInt(4);
            if (fitGap(b.primary(), center, turn, b.clearance())
                    || fitGap(b.fallback(random), center, turn, b.clearance())) {
                counts.merge(b.id(), 1, Integer::sum);
                placed++;
            }
        }
        return placed;
    }

    private boolean fitGap(Footprint f, int center, int turn, int margin) {
        return f != null && (site.placeInGap(f, center, turn, margin)
                || site.placeInGap(f, center, (turn + 1) & 3, margin));
    }

    private boolean attempt(ModuleRule b, int level, int margin) {
        int x = random.nextInt(-radius, radius), z = random.nextInt(-radius, radius), turn = random.nextInt(4);
        if (!site.place(b.primary(), x, level, z, turn, margin)) {
            var fallback = b.fallback(random);
            if (fallback == null || !site.place(fallback, x, level, z, turn, margin)) return false;
        }
        counts.merge(b.id(), 1, Integer::sum);
        return true;
    }

    private boolean well(Ring ring, int wanted) {
        var well = ring.walls().roster.pick(Role.WELL, random).primary();
        int width = ring.east() - ring.west() + 1, depth = ring.front() - ring.back() + 1;
        int[] xs = new int[wanted], zs = new int[wanted];
        int count = 0;
        int spacing = Math.min(width, depth) / 3;
        for (int i = 0; i < 256 && count < wanted; i++) {
            int index = random.nextInt(width * depth);
            int x = ring.west() + index % width, z = ring.back() + index / width;
            boolean near = false;
            for (int j = 0; j < count; j++) {
                if ((x - xs[j]) * (x - xs[j]) + (z - zs[j]) * (z - zs[j]) < spacing * spacing) near = true;
            }
            if (near || !site.place(well, x, ring.level(), z, random.nextInt(4), 3)) continue;
            xs[count] = x;
            zs[count++] = z;
        }
        if (count > 0) return true;

        // A tight keep may leave just one viable well site.
        int start = random.nextInt(width * depth);
        for (int i = 0; i < width * depth; i++) {
            int index = (start + i) % (width * depth);
            int x = ring.west() + index % width, z = ring.back() + index / width;
            if (site.place(well, x, ring.level(), z, random.nextInt(4), 1)) return true;
        }
        return false;
    }

    private boolean market(Ring ring, Footprint stall, int pairs, boolean nearGate, boolean facing) {
        for (int n = pairs; n >= 2; n--) {
            for (int i = 0; i < (facing ? 160 : 512); i++) {
                int x = random.nextInt(-radius, radius), z = random.nextInt(-radius, radius);
                if (nearGate && i < 48) {
                    x = ring.gate() + random.nextInt(-40, 41);
                    z = ring.front() - random.nextInt(14, 37);
                }
                var plaza = new Module(stall.id(), x, 0, z, random.nextInt(4), false);
                int spacing = stall.width() + 3;
                int first = -spacing * (n - 1) / 2;
                int last = first + (n - 1) * spacing;
                int half = Math.max(-stall.left(), stall.right());
                int back = -3 - stall.depth() + 1;
                int margin = facing ? 3 : 2;
                if (!site.clear(plaza, first - half, last + half, back, facing ? -back : -3, margin)) continue;
                // Face counters into a five-block lane. Leave three blocks between roofs for vendor access.
                for (int dx = first; dx <= last; dx += spacing) {
                    for (int row = 0; row < (facing ? 2 : 1); row++) {
                        int dz = (row == 0 ? -1 : 1) * (3 + stall.front());
                        int turn = (plaza.turn() + 2 * row) % 4;
                        if (!site.place(stall, plaza.worldX(dx, dz), 0, plaza.worldZ(dx, dz), turn, margin))
                            throw new IllegalStateException("Market plot was not clear");
                    }
                }
                return true;
            }
        }
        return false;
    }
}
