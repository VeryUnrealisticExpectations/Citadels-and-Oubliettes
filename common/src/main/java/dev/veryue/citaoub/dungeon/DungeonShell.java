package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.mixin.protection.DungeonTemplateAccess;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record DungeonShell(BoundingBox bounds, long[] cells) {
    public static final MapCodec<DungeonShell> FIELDS = RecordCodecBuilder.mapCodec(i -> i.group(
            BoundingBox.CODEC.fieldOf("bounds").forGetter(DungeonShell::bounds),
            Codec.LONG_STREAM.fieldOf("cells").forGetter(s -> Arrays.stream(s.cells))
    ).apply(i, (bounds, cells) -> new DungeonShell(bounds, cells.toArray())));
    public static final Codec<DungeonShell> CODEC = FIELDS.codec();
    public static final StreamCodec<ByteBuf, DungeonShell> STREAM_CODEC = StreamCodec.composite(
            BoundingBox.STREAM_CODEC, DungeonShell::bounds, ByteBufCodecs.LONG_ARRAY, DungeonShell::cells,
            DungeonShell::new);

    public static DungeonShell create(DungeonRoom room, List<Integer> opening) {
        var bounds = room.bounds();
        int volume = Math.multiplyExact(Math.multiplyExact(bounds.getXSpan(), bounds.getYSpan()), bounds.getZSpan());
        var shell = new DungeonShell(bounds, new long[Math.ceilDiv(volume, 64)]);
        var air = new BitSet(volume);
        for (var piece : room.pieces()) {
            var palette = ((DungeonTemplateAccess) piece.template()).cit_a_oub$palettes().getFirst();
            for (var block : palette.blocks()) {
                var pos = piece.origin().offset(block.pos().rotate(piece.rotation()));
                if (!bounds.isInside(pos)) throw new IllegalArgumentException("Block outside template " + room.id());
                int index = shell.index(pos);
                shell.cells[index >>> 6] |= 1L << index;
                air.set(index, block.state().isAir());
            }
        }
        for (var pos : room.openingCells(opening)) {
            if (!shell.contains(pos)) throw new IllegalArgumentException("Missing arch cell " + pos + " in " + room.id());
            air.clear(shell.index(pos));
        }
        shell.trimExterior(air);
        return shell;
    }

    // A vault can include air above the roof. Flood from exposed sides on each horizontal
    // layer so daylight shafts never flood the room below and joined arches stay open.
    private void trimExterior(BitSet air) {
        int width = bounds.getXSpan(), depth = bounds.getZSpan();
        var fringe = new IntArrayFIFOQueue();
        for (int i = air.nextSetBit(0); i >= 0; i = air.nextSetBit(i + 1)) {
            int x = i % width, z = i / width % depth;
            if (x == 0 || x == width - 1 || z == 0 || z == depth - 1
                    || !marked(i - 1) || !marked(i + 1) || !marked(i - width) || !marked(i + width)) {
                fringe.enqueue(i);
                air.clear(i);
            }
        }
        while (!fringe.isEmpty()) {
            int i = fringe.dequeueInt();
            cells[i >>> 6] &= ~(1L << i);
            int x = i % width, z = i / width % depth;
            if (x > 0) visit(air, fringe, i - 1);
            if (x + 1 < width) visit(air, fringe, i + 1);
            if (z > 0) visit(air, fringe, i - width);
            if (z + 1 < depth) visit(air, fringe, i + width);
        }
    }

    private static void visit(BitSet air, IntArrayFIFOQueue fringe, int index) {
        if (!air.get(index)) return;
        air.clear(index);
        fringe.enqueue(index);
    }

    private boolean marked(int index) {
        return (index >>> 6) < cells.length && (cells[index >>> 6] & (1L << index)) != 0;
    }

    private int index(BlockPos pos) {
        return ((pos.getY() - bounds.minY()) * bounds.getZSpan() + pos.getZ() - bounds.minZ())
                * bounds.getXSpan() + pos.getX() - bounds.minX();
    }

    public boolean contains(BlockPos pos) {
        return cell(pos) >= 0;
    }

    public int cell(BlockPos pos) {
        if (!bounds.isInside(pos)) return -1;
        int index = index(pos);
        return marked(index) ? index : -1;
    }
}
