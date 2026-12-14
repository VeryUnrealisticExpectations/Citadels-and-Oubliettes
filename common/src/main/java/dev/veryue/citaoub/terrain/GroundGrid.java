package dev.veryue.citaoub.terrain;

import dev.veryue.citaoub.plan.Column;
import dev.veryue.citaoub.plan.Module;
import dev.veryue.citaoub.plan.PackedColumns;
import java.util.Arrays;
import java.util.List;

public class GroundGrid {
    public static final int APPROACH_LENGTH = 7;
    public static final int RADIUS = 136;
    public static final int SIZE = 2 * RADIUS;
    public static final int GRASS = Column.LAWN;
    public static final int COBBLE = Column.PATH;
    public static final int RETAINING = Column.RETAINING;
    public static final int CORNER = 8;
    public static final int SLOPE = 10;
    public static final int STONE_PATH = 11;
    public static final int GRAVEL_PATH = 12;

    private final int centerX, centerZ;

    private final byte[] surface = new byte[SIZE * SIZE];
    private final byte[] elevation = new byte[SIZE * SIZE];

    public GroundGrid(List<Column> columns, int centerX, int centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
        if (columns instanceof PackedColumns packed) {
            for (int i = 0; i < packed.size(); i++) {
                put(packed.x(i), packed.z(i), packed.y(i), packed.kind(i));
            }
        } else {
            for (Column column : columns) put(column.x(), column.z(), column.y(), column.kind());
        }
    }

    private void put(int x, int z, int y, int kind) {
        if (x <= -RADIUS || z <= -RADIUS || x >= RADIUS - 1 || z >= RADIUS - 1
                || y < 0 || y > 8 || kind < GRASS || kind > RETAINING) {
            throw new IllegalArgumentException("Invalid ground at " + x + "," + y + "," + z);
        }
        int i = (z + RADIUS) * SIZE + x + RADIUS;
        elevation[i] = (byte) y;
        surface[i] = (byte) kind;
    }

    public void approach(Module gate, int offset) {
        if (Math.abs(offset) > 5) throw new IllegalArgumentException("Gate offset " + offset);
        int facing = (gate.turn() + (offset > 0 ? 2 : 0)) & 3;
        int stair = Column.stair(facing);
        // The top half of a descending stair starts level with the previous block.
        for (int step = 0; step < APPROACH_LENGTH; step++) {
            int height = offset > 0 ? Math.min(step + 1, offset) : Math.max(-step, offset);
            for (int lane = -3; lane <= 3; lane++) {
                int x = gate.worldX(lane, step) + RADIUS;
                int z = gate.worldZ(lane, step) + RADIUS;
                int i = z * SIZE + x;
                if (surface[i] != 0) throw new IllegalArgumentException("Overlapping gate approach");
                surface[i] = (byte) (step < Math.abs(offset) ? stair : COBBLE);
                elevation[i] = (byte) height;
            }
        }
    }

    // Only two perimeter rings are live. Negative surface values hold distance until tile encoding.
    public void slopes() {
        int[] ring = new int[SIZE * 4];
        int count = 0;
        for (int i = 0; i < surface.length; i++) {
            if (surface[i] > 0 && (surface[i - 1] == 0 || surface[i + 1] == 0
                    || surface[i - SIZE] == 0 || surface[i + SIZE] == 0)) {
                if (count == ring.length) ring = Arrays.copyOf(ring, count * 2);
                ring[count++] = i;
            }
        }
        int[] next = new int[ring.length];
        for (int distance = 1; distance <= 15 && count > 0; distance++) {
            int tail = 0;
            for (int head = 0; head < count; head++) {
                int i = ring[head];
                int x = i % SIZE, z = i / SIZE;
                for (int dz = -1; dz <= 1; dz++) {
                    if (z + dz < 0 || z + dz >= SIZE) continue;
                    for (int dx = -1; dx <= 1; dx++) {
                        if (x + dx < 0 || x + dx >= SIZE) continue;
                        int j = i + dz * SIZE + dx;
                        if (surface[j] != 0) continue;
                        surface[j] = (byte) -distance;
                        elevation[j] = elevation[i];
                        if (tail == next.length) next = Arrays.copyOf(next, tail * 2);
                        next[tail++] = j;
                    }
                }
            }
            int[] previous = ring;
            ring = next;
            next = previous;
            count = tail;
        }
    }

    // A grade of +8 and a descending approach of -5 must fit in the same four bits.
    public static int rise(int data) {
        int value = (data & 255) >> 4;
        return value > 8 ? value - 16 : value;
    }

    private static int hash(int x, int z) {
        int h = x * 0x9E3779B9 ^ z * 0x85EBCA6B;
        h = (h ^ (h >>> 16)) * 0x7FEB352D;
        return h ^ (h >>> 15);
    }

    private int paving(int i) {
        int x = centerX + i % SIZE - RADIUS;
        int z = centerZ + i / SIZE - RADIUS;
        // Break up the edges of small patches without seams at chunk boundaries.
        int grain = hash(x, z);
        int patch = hash((x + (grain & 1)) >> 1, (z + ((grain >> 1) & 1)) >> 1);
        int value = ((grain & 4) == 0 ? grain : patch) >>> 24;
        return value < 112 ? COBBLE : value < 192 ? STONE_PATH : GRAVEL_PATH;
    }

    public byte[] tile(int tileX, int tileZ) {
        byte[] result = null;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (tileZ * 16 + z) * SIZE + tileX * 16 + x;
                int k = (z * 16 + x) * 2;
                int kind = surface[i] == COBBLE ? paving(i) : surface[i];
                if (kind == 0) continue;
                int height = elevation[i];
                if (kind < 0) {
                    int distance = -kind;
                    int margin = Math.min(Math.min(i % SIZE, SIZE - 1 - i % SIZE),
                            Math.min(i / SIZE, SIZE - 1 - i / SIZE));
                    if (margin == 0) continue;
                    int width = Math.min(16, distance + margin);
                    int fade = Math.min(15, Math.round(distance * 16f / width));
                    if (result == null) result = new byte[512];
                    result[k] = SLOPE;
                    result[k + 1] = (byte) (height << 4 | fade);
                    continue;
                }
                int eastWest = Math.min(elevation[i - 1], elevation[i + 1]);
                int northSouth = Math.min(elevation[i - SIZE], elevation[i + SIZE]);
                int footing = Math.min(height, Math.min(eastWest, northSouth));
                if (kind == GRASS && footing < height) {
                    kind = Math.max(eastWest, northSouth) < height ? CORNER : RETAINING;
                }
                if (result == null) result = new byte[512];
                result[k + 1] = (byte) (height << 4 | (height - footing));
                result[k] = (byte) kind;
            }
        }
        return result;
    }
}
