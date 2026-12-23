package dev.veryue.citaoub.plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicReference;

public class CastlePlanner {
    public static final int KEEP_MIN_SIZE = 160;
    public static final int LAMP_SPACING = 18;
    public static final int ATTEMPTS = 6;

    private final Map<String, Footprint> templates;
    private final WallSet outer, inner;
    private final Roster lowerCourt, upperCourt;
    private final AtomicReference<Plots> spare = new AtomicReference<>();

    public CastlePlanner(Map<String, Footprint> templates, List<ModuleRule> rules, boolean hasKeep) {
        lowerCourt = Roster.forCourt(rules, false);
        upperCourt = Roster.forCourt(rules, true);
        this.templates = Map.copyOf(templates);
        outer = new WallSet(lowerCourt, false);
        inner = hasKeep ? new WallSet(upperCourt, true) : null;
        if (hasKeep) {
            int width = 91;
            while (width <= 151 && !inner.possible(width)) width++;
            if (width > 151) throw new IllegalArgumentException("No tileable inner gate span");
        }
    }

    public Optional<Plan> plan(long worldSeed, int centerX, int centerZ, int size, int rise) {
        return plan(worldSeed, centerX, centerZ, size, rise, Map.of());
    }

    /** The default tiers use three-block wall increments. An exterior approach can extend past the towers. */
    public Optional<Plan> plan(long worldSeed, int centerX, int centerZ, int size, int rise,
                                      Map<String, Integer> weights) {
        int minimum = size >= 210 ? 210 : size >= KEEP_MIN_SIZE ? KEEP_MIN_SIZE : size >= 140 ? 140 : 120;
        return plan(worldSeed, centerX, centerZ, size, rise, weights, minimum, size >= KEEP_MIN_SIZE);
    }

    public Optional<Plan> plan(long worldSeed, int centerX, int centerZ, int size, int rise,
                                      Map<String, Integer> weights, int minimum, boolean hasKeep) {
        return plan(worldSeed, centerX, centerZ, size, rise, weights, minimum, hasKeep, LAMP_SPACING);
    }

    public Optional<Plan> plan(long worldSeed, int centerX, int centerZ, int size, int rise,
                               Map<String, Integer> weights, int minimum, boolean hasKeep, int lampSpacing) {
        return plan(worldSeed, centerX, centerZ, size, rise, weights, minimum, hasKeep, lampSpacing,
                outerWing(worldSeed, centerX, centerZ, weights));
    }

    // Keep the outer attachment draw independent of the number of layout and size retries.
    public ModuleRule outerWing(long worldSeed, int centerX, int centerZ, Map<String, Integer> weights) {
        var random = new SplittableRandom(worldSeed ^ 0x4F5554455257494EL
                ^ (centerX * 0x9E3779B97F4A7C15L) ^ (centerZ * 0xD1B54A32D192ED03L));
        var wing = lowerCourt.pick(Role.ATTACHMENT, random);
        return wing != null && random.nextInt(100) < wing.chance(weights) ? wing : null;
    }

    public Optional<Plan> plan(long worldSeed, int centerX, int centerZ, int size, int rise,
                               Map<String, Integer> weights, int minimum, boolean hasKeep, int lampSpacing,
                               ModuleRule wing) {
        if (lampSpacing < 0 || lampSpacing > 64) throw new IllegalArgumentException("Invalid lamp spacing");
        if (hasKeep && inner == null || minimum < 120 || size < minimum || size > 240 || rise < 1 || rise > 8) return Optional.empty();
        int minSpan = minimumSpan(minimum);
        if (minSpan > 240) return Optional.empty();
        size = Math.max(size, minSpan);
        var random = new SplittableRandom(worldSeed ^ 0x434954414F55424CL
                ^ (centerX * 0x9E3779B97F4A7C15L) ^ (centerZ * 0xD1B54A32D192ED03L));
        int turn = random.nextInt(4);
        if (!hasKeep) rise = 0;
        // Retain one idle workspace per template set. Concurrent starts always own separate arrays.
        var site = spare.getAndSet(null);
        if (site == null) site = new Plots(templates, lowerCourt, upperCourt);
        try {
            for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
                var plan = generate(site, random.split(), turn, size, rise, weights, minSpan, lampSpacing, wing);
                if (plan != null) return Optional.of(plan);
            }
            return Optional.empty();
        } finally {
            site.release();
            spare.compareAndSet(null, site);
        }
    }

    public int minimumSpan(int minimum) {
        // Gateway, two corner towers and the connecting wall runs must tile the front exactly.
        int step = outer.step;
        int span = (minimum + step - 1) / step * step;
        while (span <= 240 && !outer.possible(span)) span += step;
        return span;
    }

    private Plan generate(Plots site, SplittableRandom random, int turn, int size, int rise,
                                 Map<String, Integer> weights, int minSpan, int lampSpacing, ModuleRule wing) {
        var outer = this.outer.select(random, minSpan, size);
        if (outer == null) return null;
        int step = outer.step;
        int slack = Math.min((size - minSpan) / step, 24 / step);
        int w = step * (size / step - random.nextInt(1 + slack));
        int d = step * (size / step - random.nextInt(1 + slack));
        int ends = 2 * (2 * outer.radius + 1);
        while (w >= minSpan && (!outer.fitsFront(w) || !outer.fits(w - ends))) w -= step;
        if (w < minSpan) {
            w = minSpan;
            while (w <= size && (!outer.fitsFront(w) || !outer.fits(w - ends))) w += step;
            if (w > size) return null;
        }
        while (d >= minSpan && !outer.fits(d - ends)) d -= step;
        if (d < minSpan) d = w;
        var lower = Ring.fit(outer, random, w, d, d / 2 - outer.radius, 0);
        if (lower == null) return null;
        Ring upper = null;
        int iw = 0, innerDepth = 0;
        WallSet inner = null;
        if (rise > 0) {
            int maximum = Math.min(151, Math.max(91, w - 30));
            inner = this.inner.select(random, 91, maximum);
            if (inner == null) return null;
            iw = w < 153 ? 91 : Math.min(151, 91 + 6 * random.nextInt((w - 121) / 6 + 1));
            iw = inner.innerWidth(iw, maximum);
            if (iw < 0) return null;
            int gap = 20 + rise + Math.min(2, d - 120) + random.nextInt(1 + Math.min(30, (d - 120) / 2));
            int clearance = inner.gate.front() - outer.gate.back() + inner.landing.depth() + rise;
            gap = Math.max(gap, clearance + 1 + Plots.GATE_WIDTH);
            innerDepth = 83 + 3 * random.nextInt(1 + Math.min(20, Math.max(0, d - 120 - (gap - 20 - rise)) / 3));
            upper = Ring.fit(inner, random, iw, innerDepth, lower.front() - gap, rise);
            if (upper == null) return null;
        }

        var modules = new ArrayList<Module>();
        site.begin(modules, random, rise);
        int margin = (size - w) / 2 + 5;
        int leftBend = outer.bend(random, margin);
        int rightBend = outer.bend(random, margin);
        if (random.nextBoolean() && w - iw >= 48) leftBend = outer.inwardBend();
        if (random.nextBoolean() && w - iw >= 56) rightBend = outer.inwardBend();
        int rearBend = outer.bend(random, (size - d) / 2 + 5);
        boolean rearTower = upper == null || upper.back() - lower.back() >= 16;
        if (wing != null && !wing.part().fits(w, d)) return null;
        boolean westWing = wing != null && (wing.part().side().equals("west")
                || wing.part().side().equals("either") && random.nextBoolean());
        if (!lower.place(random, modules, leftBend, rightBend, rearBend, rearTower, null,
                westWing ? wing : null, westWing ? null : wing)
                || !site.fill(lower,0)) return null;
        if (!site.outerGate(lower)) return null;
        if (upper != null) {
            int first = modules.size();
            var rear = upperCourt.attachment(Role.REAR_CORNER, "either", iw, innerDepth, weights, random);
            var west = upperCourt.attachment(Role.ATTACHMENT, "west", iw, innerDepth, weights, random);
            var east = upperCourt.attachment(Role.ATTACHMENT, "east", iw, innerDepth, weights, random);
            int rearSpace = upper.back() - lower.back() - 21;
            int innerBend = inner.bend(random, (w - iw) / 2 - 12);
            if (!upper.place(random, modules, innerBend, innerBend, inner.bend(random, rearSpace), false, rear, west, east)
                    || !site.fill(upper, first) || !site.innerGate(upper)
                    || !site.keep(upper, rear == null ? 0 : rear.part().keepOffset())) return null;
            if (!site.reserveView(lower, upper)) return null;
        }

        if (!new Bailey(site, random, weights, size).populate(lower, upper, lowerCourt, upperCourt)) return null;
        if (!site.roads(lower, lampSpacing)) return null;
        return site.finish(turn);
    }
}
