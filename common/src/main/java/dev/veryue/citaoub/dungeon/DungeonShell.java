package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.mixin.protection.DungeonTemplateAccess;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public class DungeonShell {
    public static final Codec<DungeonShell> CODEC = RecordCodecBuilder.create(i -> i.group(
            BoundingBox.CODEC.fieldOf("bounds").forGetter(s -> s.bounds),
            BlockPos.CODEC.fieldOf("arch").forGetter(s -> s.arch),
            Codec.LONG_STREAM.fieldOf("cells").forGetter(s -> Arrays.stream(s.cells))
    ).apply(i, (bounds, arch, cells) -> new DungeonShell(bounds, arch, cells.toArray())));

    private final BoundingBox bounds;
    private final BlockPos arch;
    private final long[] cells;

    private DungeonShell(BoundingBox bounds, BlockPos arch, long[] cells) {
        this.bounds = bounds;
        this.arch = arch;
        this.cells = cells;
    }

    // The template includes interior air but omits exterior air beside the stairs and vaulted roof.
    public static DungeonShell create(StructureTemplate template, BlockPos origin, BlockPos connector) {
        var bounds = BoundingBox.fromCorners(origin, origin.offset(template.getSize()).offset(-1, -1, -1));
        int count = Math.multiplyExact(Math.multiplyExact(bounds.getXSpan(), bounds.getYSpan()), bounds.getZSpan());
        var shell = new DungeonShell(bounds, origin.offset(connector), new long[Math.ceilDiv(count, 64)]);
        var palette = ((DungeonTemplateAccess) template).cit_a_oub$palettes().getFirst();
        for (var block : palette.blocks()) {
            var pos = block.pos();
            int index = shell.index(pos.getX(), pos.getY(), pos.getZ());
            shell.cells[index >>> 6] |= 1L << index;
        }
        return shell;
    }

    public DungeonDebug snapshot(ResourceKey<Level> dimension, DungeonDebugMode mode) {
        return new DungeonDebug(dimension, mode, Optional.of(bounds.moved(0, 0, 0)),
                mode.showsShell() ? cells.clone() : new long[0]);
    }

    public int cell(BlockPos pos) {
        if (!bounds.isInside(pos)) return -1;
        return index(pos.getX() - bounds.minX(), pos.getY() - bounds.minY(), pos.getZ() - bounds.minZ());
    }

    private int index(int x, int y, int z) {
        return (y * bounds.getZSpan() + z) * bounds.getXSpan() + x;
    }

    public boolean contains(int x, int y, int z) {
        if (!bounds.isInside(x, y, z)) return false;
        int index = index(x - bounds.minX(), y - bounds.minY(), z - bounds.minZ());
        return (index >>> 6) < cells.length && (cells[index >>> 6] & (1L << index)) != 0;
    }

    public boolean seal(ServerLevel level) {
        var cap = Blocks.STONE_BRICKS.defaultBlockState();
        var pos = new BlockPos.MutableBlockPos();
        for (int pass = 0; pass < 2; pass++) {
            for (int x = -2; x <= 2; x++) {
                int height = Math.abs(x) == 2 ? 4 : 5;
                for (int y = 0; y < height; y++) {
                    pos.setWithOffset(arch, x, y, 0);
                    var existing = level.getBlockState(pos);
                    if (existing == cap) continue;
                    if (!existing.isAir()) return false;
                    if (pass == 1 && !level.setBlock(pos, cap, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) return false;
                }
            }
        }
        return true;
    }
}
