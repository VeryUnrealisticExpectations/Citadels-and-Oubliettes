package dev.veryue.citaoub.plan;

import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Dimensions and exact tiling choices for a circuit, shared across layout attempts. */
public class WallSet {
    final Roster roster;
    final Footprint corner, gate, landing;
    final int radius, step;
    private final List<ModuleRule> sections, curves;
    private final boolean[] reachable;
    private final boolean uniform;

    public WallSet(Roster roster, boolean inner) {
        this.roster = roster;
        for (var role : List.of(Role.GATE, Role.CORNER, Role.WALL, Role.WELL)) require(role, inner);
        if (inner) {
            require(Role.LANDING, true);
            require(Role.KEEP, true);
        }
        corner = roster.choices(Role.CORNER).getFirst().primary();
        gate = roster.choices(Role.GATE).getFirst().primary();
        landing = inner ? roster.choices(Role.LANDING).getFirst().primary() : null;
        radius = -corner.marker("port/west").x();
        sections = roster.choices(Role.WALL);
        curves = roster.choices(Role.CURVE).stream()
                .sorted(Comparator.comparingInt(r -> -r.primary().shift())).toList();
        uniform = sections.stream().allMatch(s -> s.part().weight() == sections.getFirst().part().weight());
        reachable = new boolean[256];
        reachable[0] = true;
        for (int i = 1; i < reachable.length; i++) {
            for (var section : sections) if (fits(i - section.primary().span())) reachable[i] = true;
        }
        for (var rule : curves) requireCompatible(rule, 2 * rule.primary().span());
        if (!inner) {
            for (var rule : roster.choices(Role.ATTACHMENT)) requireCompatible(rule, rule.primary().span());
            for (var rule : roster.choices(Role.TOWER)) requireCompatible(rule, rule.primary().span());
            for (var rule : roster.choices(Role.GATE)) requireCompatible(rule, rule.primary().span());
        }
        step = sections.stream().allMatch(s -> s.primary().span() % 3 == 0)
                && roster.choices(Role.CORNER).stream().allMatch(c -> (1 - 2 * c.primary().marker("port/west").x()) % 3 == 0)
                && roster.choices(Role.GATE).stream().allMatch(g -> g.primary().span() % 3 == 0) ? 3 : 1;
    }

    private WallSet(WallSet source, Footprint corner, Footprint gate, Footprint landing) {
        this.roster = source.roster;
        this.corner = corner;
        this.gate = gate;
        this.landing = landing;
        radius = -corner.marker("port/west").x();
        sections = source.sections;
        curves = source.curves;
        uniform = source.uniform;
        reachable = source.reachable;
        step = source.step;
    }

    private void requireCompatible(ModuleRule rule, int occupied) {
        for (int length = occupied; length <= 240; length++) {
            if (fits(length) && fits(length - occupied)) return;
        }
        throw new IllegalArgumentException(rule.id() + ": cannot tile " + occupied
                + " blocks for " + rule.role().key() + " with the eligible straight wall spans");
    }

    private void require(Role role, boolean inner) {
        if (roster.choices(role).isEmpty())
            throw new IllegalArgumentException("Missing " + (inner ? "inner " : "outer ") + role.key());
    }

    public WallSet select(SplittableRandom random, int minimum, int maximum) {
        var corners = roster.choices(Role.CORNER);
        var gates = roster.choices(Role.GATE);
        if (corners.size() == 1 && gates.size() == 1 && roster.choices(Role.LANDING).size() <= 1) return this;
        var usable = corners.stream().filter(c -> gates.stream().anyMatch(g ->
                fitsRange(c.primary(), g.primary(), minimum, maximum))).toList();
        if (usable.isEmpty()) return null;
        var c = Roster.pick(usable, random).primary();
        var g = Roster.pick(gates.stream().filter(rule -> fitsRange(c, rule.primary(), minimum, maximum))
                .toList(), random).primary();
        var l = landing == null ? null : roster.pick(Role.LANDING, random).primary();
        return c == corner && g == gate && l == landing ? this : new WallSet(this, c, g, l);
    }

    public int gateSpace(int width) {
        return width - 2 * (2 * radius + 1) - gate.span();
    }

    public boolean fitsFront(int width) {
        return split(gateSpace(width));
    }

    private boolean split(int pair) {
        for (int left = Math.max(1, pair / 2 - 12); left <= pair / 2; left++) {
            if (fits(left) && fits(pair - left)) return true;
        }
        return false;
    }

    private boolean fitsRange(Footprint corner, Footprint gate, int minimum, int maximum) {
        int ends = 2 * (1 - 2 * corner.marker("port/west").x());
        for (int width = minimum; width <= maximum; width++) {
            int run = width - ends;
            if ((landing != null || fits(run)) && split(run - gate.span())) return true;
        }
        return false;
    }

    public boolean possible(int width) {
        for (var c : roster.choices(Role.CORNER)) {
            for (var g : roster.choices(Role.GATE)) if (fitsRange(c.primary(), g.primary(), width, width)) return true;
        }
        return false;
    }

    public int innerWidth(int sampled, int maximum) {
        if (fitsFront(sampled)) return sampled;
        if (fitsFront(91)) return 91;
        for (int distance = 1; distance <= maximum - 91; distance++) {
            if (sampled - distance >= 91 && fitsFront(sampled - distance)) return sampled - distance;
            if (sampled + distance <= maximum && fitsFront(sampled + distance)) return sampled + distance;
        }
        return -1;
    }

    public boolean fits(int length) {
        return length >= 0 && length < reachable.length && reachable[length];
    }

    public Footprint section(int remaining, SplittableRandom random) {
        if (uniform) {
            // Preserve the original cyclic scan, including draws with a single legal length.
            int index = random.nextInt(sections.size());
            for (int i = 0; i < sections.size(); i++) {
                var f = sections.get(index).primary();
                if (fits(remaining - f.span())) return f;
                index = (index + 1) % sections.size();
            }
        } else {
            int total = 0;
            for (var rule : sections) if (fits(remaining - rule.primary().span()))
                total = Math.addExact(total, rule.part().weight());
            if (total > 0) {
                int pick = random.nextInt(total);
                for (var rule : sections) if (fits(remaining - rule.primary().span())) {
                    pick -= rule.part().weight();
                    if (pick < 0) return rule.primary();
                }
            }
        }
        throw new IllegalStateException("Untileable wall run " + remaining);
    }

    // A signed one-based index keeps the two mirrored halves on the same chosen geometry.
    public int bend(SplittableRandom random, int space) {
        int count = 0;
        while (count < curves.size() && -curves.get(count).primary().shift() <= space) count++;
        if (count <= 1) return count;
        if (count == 2 && curves.get(0).part().weight() == curves.get(1).part().weight())
            return random.nextBoolean() ? 2 : 1;
        return 1 + curves.indexOf(Roster.pick(curves.subList(0, count), random));
    }

    public int inwardBend() {
        return curves.isEmpty() ? 0 : -1;
    }

    public Footprint arc(int bend) {
        if (curves.isEmpty()) return null;
        return curves.get(bend == 0 ? curves.size() - 1 : Math.abs(bend) - 1).primary();
    }

    public int arcSpan(int bend) {
        var arc = arc(bend);
        return arc == null ? 0 : 2 * arc.span();
    }
}
