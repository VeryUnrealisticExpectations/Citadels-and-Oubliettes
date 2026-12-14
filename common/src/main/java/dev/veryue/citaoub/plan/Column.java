package dev.veryue.citaoub.plan;

import java.util.List;

/** Final ground elevation, relative to the foundation, including the surface block. */
public record Column(int x, int z, int y, String surface) {
    public static final int LAWN = 1;
    public static final int PATH = 2;
    public static final int RETAINING = 7;
    private static final List<String> SURFACES = List.of(
            "lawn", "path", "stair_north", "stair_south", "stair_east", "stair_west", "retaining");

    public static int stair(int turn) {
        return switch (turn) {
            case 0 -> 3;
            case 1 -> 5;
            case 2 -> 4;
            case 3 -> 6;
            default -> throw new IllegalArgumentException("Invalid stair turn " + turn);
        };
    }

    public int kind() {
        int kind = SURFACES.indexOf(surface) + 1;
        if (kind == 0) throw new IllegalArgumentException("Unknown courtyard surface " + surface);
        return kind;
    }

    public static String surfaceName(int kind) {
        return SURFACES.get(kind - 1);
    }
}
