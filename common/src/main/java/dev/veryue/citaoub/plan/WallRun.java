package dev.veryue.citaoub.plan;

import java.util.List;
import java.util.SplittableRandom;

/** Exact tiling of the space between two tower ports. Each curved pair rejoins its starting axis. */
public class WallRun {
    private final SplittableRandom random;
    private final List<Module> modules;
    private final int level;
    private final WallSet walls;

    public WallRun(SplittableRandom random, List<Module> modules, int level, WallSet walls) {
        this.random = random;
        this.modules = modules;
        this.level = level;
        this.walls = walls;
    }

    private int towerSplit(int free, int bend) {
        int split = 0;
        int choices = 0;
        int arcs = walls.arcSpan(bend);
        for (int before = 1; before < free; before++) {
            int after = free - before;
            if (!walls.fits(before) || !walls.fits(after)) continue;
            if (bend != 0 && !walls.fits(before - arcs) && !walls.fits(after - arcs)) continue;
            if (random.nextInt(++choices) == 0) split = before;
        }
        return split;
    }

    public boolean outer(int x, int z, int turn, int length, int bend, boolean tower) {
        int arcs = walls.arcSpan(bend);
        if (bend != 0 && !walls.fits(length - arcs)) bend = 0;
        var choice = tower ? walls.roster.pick(Role.TOWER, random) : null;
        if (choice == null) return add(x, z, turn, length, bend, null);
        var shape = choice.primary();
        int span = shape.span();
        int before = towerSplit(length - span, bend);
        if (before == 0) return add(x, z, turn, length, bend, null);
        int after = length - before - span;
        boolean bendFirst = walls.fits(before - arcs) && (!walls.fits(after - arcs) || random.nextBoolean());
        if (!add(x, z, turn, before, bendFirst ? bend : 0, null)) return false;
        var axis = new Module(shape.id(), x, level, z, turn, false);
        var port = shape.marker("port/east");
        modules.add(new Module(shape.id(), axis.worldX(before + port.x(), port.z()), level,
                axis.worldZ(before + port.x(), port.z()), (turn + 2) & 3, false));
        return add(axis.worldX(before + span, 0), axis.worldZ(before + span, 0), turn, after, bendFirst ? 0 : bend, null);
    }

    public boolean add(int x, int z, int turn, int length, int bend, Footprint annex) {
        int closer = 0;
        if (annex != null) length -= annex.span();
        var filler = level > 0 && !walls.fits(length) ? walls.roster.pick(Role.CLOSER, random) : null;
        if (filler != null) {
            while (length > 0 && !walls.fits(length)) {
                closer++;
                length -= filler.primary().span();
            }
        }
        var curve = walls.arc(bend);
        int arcs = bend != 0 && walls.fits(length - 2 * curve.span()) ? 2 : 0;
        if (arcs > 0) length -= curve.span() * arcs;
        if (!walls.fits(length)) return false;
        while (length > 0 || arcs > 0 || closer > 0 || annex != null) {
            int options = (length > 0 ? 1 : 0) + (arcs > 0 ? 1 : 0)
                    + (closer > 0 ? 1 : 0) + (annex != null ? 1 : 0);
            int pick = random.nextInt(options);
            boolean mirror = false;
            Footprint f;
            if (closer > 0 && pick-- == 0) {
                f = filler.primary();
                closer--;
            } else if (annex != null && pick-- == 0) {
                f = annex;
                annex = null;
            } else if (arcs > 0 && pick-- == 0) {
                f = curve;
                mirror = (arcs-- == 2) == (bend > 0);
            } else {
                f = walls.section(length, random);
                length -= f.span();
            }
            var axis = new Module(f.id(), x, level, z, turn, mirror);
            var start = f.marker("port/west");
            var piece = new Module(f.id(), axis.worldX(-start.x(), -start.z()), level,
                    axis.worldZ(-start.x(), -start.z()), turn, mirror);
            modules.add(piece);
            var end = f.marker("port/east").placed(piece);
            x = end.x() + end.dx();
            z = end.z() + end.dz();
        }
        return true;
    }
}
