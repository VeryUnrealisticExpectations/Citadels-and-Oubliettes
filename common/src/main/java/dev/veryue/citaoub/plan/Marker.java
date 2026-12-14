package dev.veryue.citaoub.plan;

/** A horizontal jigsaw in template coordinates, then relative to its anchor. */
public record Marker(String name, int x, int y, int z, int dx, int dz) {
    public Marker {
        if (Math.abs(dx) + Math.abs(dz) != 1)
            throw new IllegalArgumentException("Expected a horizontal jigsaw: " + name);
    }

    public Marker relativeTo(Marker anchor) {
        return new Marker(name, x - anchor.x, y - anchor.y, z - anchor.z, dx, dz);
    }

    public Marker placed(Module m) {
        return new Marker(name, m.worldX(x, z), m.y() + y, m.worldZ(x, z),
                m.worldX(dx, dz) - m.x(), m.worldZ(dx, dz) - m.z());
    }
}
