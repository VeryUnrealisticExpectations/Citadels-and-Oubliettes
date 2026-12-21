package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.mixin.protection.DungeonTemplateAccess;
import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record DungeonShell(BoundingBox bounds, long[] cells) {
    public static final Codec<DungeonShell> CODEC = RecordCodecBuilder.create(i -> i.group(
            BoundingBox.CODEC.fieldOf("bounds").forGetter(DungeonShell::bounds),
            Codec.LONG_STREAM.fieldOf("cells").forGetter(s -> Arrays.stream(s.cells))
    ).apply(i, (bounds, cells) -> new DungeonShell(bounds, cells.toArray())));
    public static final StreamCodec<ByteBuf, DungeonShell> STREAM_CODEC = StreamCodec.composite(
            BoundingBox.STREAM_CODEC, DungeonShell::bounds, ByteBufCodecs.LONG_ARRAY, DungeonShell::cells,
            DungeonShell::new);

    // Explicit air belongs to the room. Omitted cells beside stairs and vaults stay outside.
    public static DungeonShell create(DungeonRoom room) {
        var bounds = room.bounds();
        int volume = Math.multiplyExact(Math.multiplyExact(bounds.getXSpan(), bounds.getYSpan()), bounds.getZSpan());
        var shell = new DungeonShell(bounds, new long[Math.ceilDiv(volume, 64)]);
        var palette = ((DungeonTemplateAccess) room.template()).cit_a_oub$palettes().getFirst();
        for (var block : palette.blocks()) {
            int index = shell.index(room.origin().offset(block.pos().rotate(room.rotation())));
            shell.cells[index >>> 6] |= 1L << index;
        }
        return shell;
    }

    private int index(BlockPos pos) {
        return ((pos.getY() - bounds.minY()) * bounds.getZSpan() + pos.getZ() - bounds.minZ())
                * bounds.getXSpan() + pos.getX() - bounds.minX();
    }

    public boolean contains(BlockPos pos) {
        return contains(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean contains(int x, int y, int z) {
        if (!bounds.isInside(x, y, z)) return false;
        int index = ((y - bounds.minY()) * bounds.getZSpan() + z - bounds.minZ()) * bounds.getXSpan() + x - bounds.minX();
        return (index >>> 6) < cells.length && (cells[index >>> 6] & (1L << index)) != 0;
    }

    public int cell(BlockPos pos) {
        return contains(pos) ? index(pos) : -1;
    }
}
