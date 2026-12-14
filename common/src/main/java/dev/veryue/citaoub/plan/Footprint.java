package dev.veryue.citaoub.plan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Immutable template geometry in planner coordinates. */
public class Footprint {
    private final String id;
    private final Role role;
    private final Marker anchor;
    private final int right, front;
    private final Map<String, Marker> markers;
    private final List<Entrance> entrances;
    private final int[] rowLeft, rowRight;
    private final int porchLeft, porchRight;

    public Footprint(String id, Role role, int width, int height, int depth, List<Marker> source, boolean[][] occupied) {
        this.id = id;
        this.role = role;
        if (width < 1 || depth < 1 || height < 1 || width > 128 || depth > 128)
            throw new IllegalArgumentException(id + ": invalid module dimensions");
        anchor = source.stream().filter(m -> m.name().equals("anchor")).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(id + ": missing anchor"));
        if (anchor.y() != 0 || anchor.dz() != -1)
            throw new IllegalArgumentException(id + ": castle anchor must face north at base level");
        right = width - 1 - anchor.x();
        front = depth - 1 - anchor.z();
        var named = new HashMap<String, Marker>();
        var positions = new HashSet<List<Integer>>();
        var roads = new ArrayList<Entrance>();
        var stops = new HashSet<List<Integer>>();
        for (var m : source) {
            if (m.x() < 0 || m.x() >= width || m.y() < 0 || m.y() >= height || m.z() < 0 || m.z() >= depth
                    || !positions.add(List.of(m.x(), m.y(), m.z()))) {
                throw new IllegalArgumentException(id + ": invalid or duplicate position " + m);
            }
            var local = m.relativeTo(anchor);
            String key = m.name();
            if (key.startsWith("entrance/") || key.startsWith("access/")) {
                var road = Entrance.read(local);
                key = road.key();
                int stopX = m.x() + m.dx() * road.step(), stopZ = m.z() + m.dz() * road.step();
                if (!stops.add(List.of(stopX, stopZ)))
                    throw new IllegalArgumentException(id + ": duplicate road destination " + m);
                if (road.step() == 1 && stopX >= 0 && stopX < width && stopZ >= 0 && stopZ < depth)
                    throw new IllegalArgumentException(id + ": entrance must face out of the plot " + m);
                for (int n = 0; n < road.depth(); n++) {
                    for (int k : new int[]{-road.left(), road.right()}) {
                        int x = m.x() - m.dx() * n - k * m.dz();
                        int z = m.z() - m.dz() * n + k * m.dx();
                        if (x < 0 || x >= width || z < 0 || z >= depth)
                            throw new IllegalArgumentException(id + ": threshold outside footprint " + m);
                    }
                }
                roads.add(road);
            } else if (key.startsWith("port/")) {
                boolean valid = switch (key) {
                    case "port/west" -> m.dx() == -1 && m.x() == 0;
                    case "port/east" -> m.dx() == 1 && m.x() == width - 1;
                    case "port/north" -> m.dz() == -1 && m.z() == 0;
                    case "port/south" -> m.dz() == 1 && m.z() == depth - 1;
                    default -> false;
                };
                if (!valid) throw new IllegalArgumentException(id + ": invalid outward port " + local);
            } else if (key.equals("light/main")) {
                if (role != Role.LAMP || local.dz() != -1 || local.y() < 2 || local.x() != 0 || local.z() != -1)
                    throw new IllegalArgumentException(id + ": expected a light over the adjacent path");
            } else if (!key.equals("anchor") && !key.equals("gate/main") && !key.equals("spawn/villager")) {
                throw new IllegalArgumentException(id + ": unknown marker role " + key);
            }
            if (named.put(key, local) != null) throw new IllegalArgumentException(id + ": repeated " + key);
        }
        markers = Map.copyOf(named);
        entrances = List.copyOf(roads);
        boolean sparse = role.sparse();
        rowLeft = sparse ? new int[depth] : null;
        rowRight = sparse ? new int[depth] : null;
        if (sparse) for (int z = 0; z < depth; z++) {
            int x0 = 0, x1 = width - 1;
            while (x0 < width && !occupied[x0][z]) x0++;
            while (x1 >= 0 && !occupied[x1][z]) x1--;
            if (x1 < x0) throw new IllegalArgumentException(id + ": empty wall or keep row " + z);
            rowLeft[z] = x0 - anchor.x();
            rowRight[z] = x1 - anchor.x();
        }
        int start = 0, end = -1;
        if (role == Role.KEEP) {
            var main = marker("access/main");
            if (main.dz() != 1) throw new IllegalArgumentException("Keep porch must face south");
            end = width - 1;
            for (int z = main.z() + anchor.z(); z < depth; z++) {
                int x = main.x() + anchor.x();
                if (occupied[x][z]) throw new IllegalArgumentException("Blocked keep approach");
                int left = x, right = x;
                while (left > 0 && !occupied[left - 1][z]) left--;
                while (right < width - 1 && !occupied[right + 1][z]) right++;
                start = Math.max(start, left);
                end = Math.min(end, right);
            }
        }
        porchLeft = start - anchor.x();
        porchRight = end - anchor.x();
        validate();
    }

    public Role role() { return role; }

    private void validate() {
        if (role == Role.LAMP) {
            marker("light/main");
            if (markers.size() != 2 || width() != 1 || depth() != 2)
                throw new IllegalArgumentException("Lamp requires only a post and one projecting arm");
            return;
        }
        boolean landing = role == Role.LANDING;
        boolean gate = role == Role.GATE;
        boolean corner = role == Role.CORNER || role == Role.REAR_CORNER;
        boolean wall = switch (role) {
            case WALL, CURVE, CLOSER, TOWER, GATE, CORNER, REAR_CORNER, ATTACHMENT -> true;
            default -> false;
        };
        if (gate || landing) {
            var axis = marker("gate/main");
            if (axis.dz() != 1 || axis.x() - left() < Plots.GATE_WIDTH / 2 || right() - axis.x() < Plots.GATE_WIDTH / 2
                    || landing && (axis.z() != back() || axis.x() - left() != Plots.GATE_WIDTH / 2 + 1
                    || right() - axis.x() != Plots.GATE_WIDTH / 2 + 1))
                throw new IllegalArgumentException(id + ": invalid south-facing gate axis");
        } else if (markers.containsKey("gate/main")) {
            throw new IllegalArgumentException(id + ": unexpected gate axis");
        }
        if (markers.keySet().stream().filter(k -> k.startsWith("port/")).count() != (wall ? 2 : 0))
            throw new IllegalArgumentException(id + ": incorrect number of wall ports");
        if (corner) {
            var west = marker("port/west");
            var side = marker(role == Role.REAR_CORNER ? "port/south" : "port/north");
            if (west.y() != 1 || side.y() != 1 || west.x() >= 0 || west.z() != 0 || side.x() != 0 || Math.abs(west.x()) != Math.abs(side.z()))
                throw new IllegalArgumentException(id + ": incompatible corner ports");
        } else if (wall) {
            if (marker("port/west").y() != 1 || marker("port/east").y() != 1
                    || (role == Role.CURVE ? shift() >= 0 : shift() != 0))
                throw new IllegalArgumentException(id + ": incompatible wall ports for " + role.key());
        }
        boolean needsRoad = !wall && !landing || corner || role == Role.TOWER || role == Role.ATTACHMENT;
        if (needsRoad && !markers.containsKey("entrance/main") && !markers.containsKey("access/main"))
            throw new IllegalArgumentException(id + ": missing main entrance or access");
    }

    public Marker marker(String name) {
        var result = markers.get(name);
        if (result == null) throw new IllegalArgumentException(id + ": missing marker " + name);
        return result;
    }

    public String id() { return id; }
    public Marker villager() { return markers.get("spawn/villager"); }
    public Marker anchor() { return anchor; }
    public int left() { return -anchor.x(); }
    public int right() { return right; }
    public int back() { return -anchor.z(); }
    public int front() { return front; }
    public int porchLeft() { return porchLeft; }
    public int porchRight() { return porchRight; }
    public int rowLeft(int z) { return rowLeft == null ? left() : rowLeft[z + anchor.z()]; }
    public int rowRight(int z) { return rowRight == null ? right() : rowRight[z + anchor.z()]; }
    public int width() { return right - left() + 1; }
    public int depth() { return front - back() + 1; }
    public int span() { return marker("port/east").x() - marker("port/west").x() + 1; }
    public int shift() { return marker("port/east").z() - marker("port/west").z(); }
    public List<Entrance> entrances() { return entrances; }
}
