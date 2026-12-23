package dev.veryue.citaoub.plan;

import java.util.List;
import java.util.SplittableRandom;

/** Tower centers and gate axis for a closed circuit prior to site rotation. */
public record Ring(int west, int east, int front, int back, int gate, int level, WallSet walls, Module gatehouse) {

    public static Ring fit(WallSet walls, SplittableRandom random, int width, int depth, int front, int level) {
        int tower = 2 * walls.radius + 1;
        int pair = walls.gateSpace(width);
        int left = -1;
        int count = 0;
        for (int n = Math.max(1, pair / 2 - 12); n <= Math.min(pair - 1, pair / 2 + 12); n++) {
            if (walls.fits(n) && walls.fits(pair - n) && random.nextInt(++count) == 0) left = n;
        }
        if (left < 0) return null;
        int west = walls.radius - width / 2;
        var start = walls.gate.marker("port/west");
        var gatehouse = new Module(walls.gate.id(), tower + left - width / 2 - start.x(), level,
                front - start.z(), 0, false);
        int gate = walls.gate.marker("gate/main").placed(gatehouse).x();
        return new Ring(west, west + width - tower, front, front - depth + tower, gate, level, walls, gatehouse);
    }

    public boolean place(SplittableRandom random, List<Module> modules, int leftBend, int rightBend,
                  int rearBend, boolean rearTower, ModuleRule rearCorner, ModuleRule westWing, ModuleRule eastWing) {
        boolean inner = level > 0;
        boolean sideTower = !inner && east - west >= 114;
        String corner = walls.corner.id();
        int r = walls.radius;
        int end = rearCorner == null ? r : rearCorner.primary().marker("port/south").z();
        int start = walls.gate.marker("port/west").placed(gatehouse).x();
        int finish = walls.gate.marker("port/east").placed(gatehouse).x();
        modules.add(gatehouse);
        modules.add(new Module(corner, east, level, front, 0, false));
        modules.add(new Module(corner, west, level, front, 1, false));
        modules.add(new Module(corner, west, level, back, 2, false));
        modules.add(new Module(rearCorner == null ? corner : rearCorner.id(), east, level, back, rearCorner == null ? 3 : 0, false));
        var run = new WallRun(random, modules, level, walls);
        int depth = front - back - 2 * r - 1;
        if (!run.add(west + r + 1, front, 0, start - west - r - 1, 0, null)
                || !run.add(finish + 1, front, 0, east - r - finish - 1, 0, null)) return false;
        int rear = east - west - r - end - 1;
        if (inner) {
            return run.add(west, front - r - 1, 3, depth, -leftBend, westWing == null ? null : westWing.primary())
                    && run.add(east, back + end + 1, 1, depth - end + r, -rightBend, eastWing == null ? null : eastWing.primary())
                    && run.add(west + r + 1, back, 0, rear, -rearBend, null);
        }
        // Reserve the bay by the front corner before fitting curves and towers. The wing faces into the court.
        int westSpan = westWing == null ? 0 : westWing.primary().span();
        int eastSpan = eastWing == null ? 0 : eastWing.primary().span();
        if (westWing != null && !run.add(west, front - r - westSpan, 1, westSpan, 0, westWing.primary())) return false;
        if (eastWing != null) {
            // The east corner opens north. Leave a straight section for the approach to its door.
            int gap = 1;
            while (gap <= depth - eastSpan && (!walls.fits(gap) || !walls.fits(depth - eastSpan - gap))) gap++;
            if (gap > depth - eastSpan || !run.add(east, front - r - 1, 3, gap, 0, null)
                    || !run.add(east, front - r - 1 - gap, 3, eastSpan, 0, eastWing.primary())) return false;
            eastSpan += gap;
        }
        return run.outer(west, front - r - 1 - westSpan, 3, depth - westSpan, -leftBend, sideTower)
                && run.outer(east, back + r + 1, 1, depth - eastSpan, -rightBend, sideTower)
                && run.outer(west + r + 1, back, 0, rear, -rearBend, rearTower);
    }
}
