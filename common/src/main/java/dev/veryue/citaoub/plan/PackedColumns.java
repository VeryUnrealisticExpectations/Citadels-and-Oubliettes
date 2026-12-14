package dev.veryue.citaoub.plan;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.RandomAccess;

/** Immutable snapshot. Only callers requesting an individual column pay for a record. */
public final class PackedColumns extends AbstractList<Column> implements RandomAccess {
    private final int[] cells;

    public PackedColumns(int[] packed, int count) {
        if (count < 0 || count > packed.length) throw new IllegalArgumentException("Invalid column count " + count);
        cells = Arrays.copyOf(packed, count);
    }

    public static PackedColumns from(byte[] grade, byte[] flags, int width, int turn,
                                     byte step, byte cheek, byte path, int[] scratch) {
        var transform = new Module("", 0, 0, 0, turn, false);
        int stair = Column.stair(turn);
        int count = 0;
        for (int i = 0; i < grade.length; i++) {
            if (grade[i] < 0) continue;
            int x = i % width - width / 2;
            int z = i / width - width / 2;
            if (Math.abs(x) > 123 || Math.abs(z) > 123) return null;
            int kind = flags[i] == path ? Column.PATH : flags[i] == step ? stair
                    : flags[i] == cheek ? Column.RETAINING : Column.LAWN;
            scratch[count++] = (transform.worldX(x, z) & 255) | (transform.worldZ(x, z) & 255) << 8
                    | grade[i] << 16 | kind << 24;
        }
        return new PackedColumns(scratch, count);
    }

    public int x(int index) {
        return (byte) cells[index];
    }

    public int z(int index) {
        return (byte) (cells[index] >> 8);
    }

    public int y(int index) {
        return (cells[index] >> 16) & 255;
    }

    public int kind(int index) {
        return cells[index] >>> 24;
    }

    @Override
    public Column get(int index) {
        return new Column(x(index), z(index), y(index), Column.surfaceName(kind(index)));
    }

    @Override
    public int size() {
        return cells.length;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PackedColumns packed ? Arrays.equals(cells, packed.cells) : super.equals(other);
    }
}
