package dev.veryue.citaoub.plan;

/** Anchor in blocks from the center. Reflect local Z before rotating clockwise in quarter turns. */
public record Module(String id, int x, int y, int z, int turn, boolean mirror) {
    public int worldX(int dx, int dz) {
        if (mirror) dz = -dz;
        return x + switch (turn) {
            case 0 -> dx;
            case 1 -> -dz;
            case 2 -> -dx;
            default -> dz;
        };
    }

    public int worldZ(int dx, int dz) {
        if (mirror) dz = -dz;
        return z + switch (turn) {
            case 0 -> dz;
            case 1 -> dx;
            case 2 -> -dz;
            default -> -dx;
        };
    }

    public Module turned(int turns) {
        var origin = new Module(id, 0, y, 0, turns, false);
        return new Module(id, origin.worldX(x, z), y, origin.worldZ(x, z), (turn + turns) & 3, mirror);
    }
}
