package dev.veryue.citaoub.plan;

/** Threshold widths are relative to someone looking out through the doorway. */
public record Entrance(String key, Marker marker, int step, int left, int right, int depth) {
    public static Entrance read(Marker m) {
        String[] parts = m.name().split("/", -1);
        boolean outside = parts[0].equals("entrance");
        if (parts.length < 2 || parts[1].isBlank() || parts.length != 2 && parts.length != 5)
            throw new IllegalArgumentException("Invalid road marker " + m);
        String key = parts[0] + "/" + parts[1];
        if (parts.length == 2) return new Entrance(key, m, outside ? 1 : 0, 0, 0, 0);
        int left = Integer.parseInt(parts[2]), right = Integer.parseInt(parts[3]), depth = Integer.parseInt(parts[4]);
        if (left < 0 || right < 0 || depth < 1 || left > 128 || right > 128 || depth > 128)
            throw new IllegalArgumentException("Invalid threshold width or depth " + m);
        return new Entrance(key, m, outside ? 1 : 0, left, right, depth);
    }
}
