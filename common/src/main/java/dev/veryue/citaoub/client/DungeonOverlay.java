package dev.veryue.citaoub.client;

import dev.veryue.citaoub.dungeon.DungeonDebug;
import dev.veryue.citaoub.dungeon.DungeonDebugMode;
import dev.veryue.citaoub.dungeon.DungeonEntrance;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmo;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.LineGizmo;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

public class DungeonOverlay implements Gizmo {
    private static final int YELLOW = 0xffffd535;
    private static final int CYAN = 0xff22efff;
    private static final int GREEN = 0xff54ff72;
    private static final int RED = 0xffff3c47;
    private final List<LineGizmo> lines = new ArrayList<>();

    public DungeonOverlay(ClientLevel level, DungeonDebug packet) {
        for (var room : packet.rooms()) {
            if (packet.mode() == DungeonDebugMode.BOUNDS || packet.mode() == DungeonDebugMode.BOTH) {
                box(room.bounds(), YELLOW, packet.mode() == DungeonDebugMode.BOTH ? 5 : 2.5F);
            }
            if (packet.mode().showsShell()) shell(level, packet, room.bounds(), room.cells());
        }
        if (packet.mode().showsShell()) box(DungeonEntrance.RESERVED, GREEN, 2);
    }

    @Override
    public void emit(GizmoPrimitives primitives, float alphaMultiplier) {
        for (var line : lines) line.emit(primitives, alphaMultiplier);
    }

    private void box(BoundingBox bounds, int color, float width) {
        Shapes.block().forAllEdges((x, y, z, a, b, c) -> lines.add(new LineGizmo(
                new Vec3(bounds.minX() + x * bounds.getXSpan(), bounds.minY() + y * bounds.getYSpan(),
                        bounds.minZ() + z * bounds.getZSpan()),
                new Vec3(bounds.minX() + a * bounds.getXSpan(), bounds.minY() + b * bounds.getYSpan(),
                        bounds.minZ() + c * bounds.getZSpan()), color, width)));
    }

    private void shell(ClientLevel level, DungeonDebug packet, BoundingBox bounds, long[] cells) {
        int sx = bounds.getXSpan(), sy = bounds.getYSpan(), sz = bounds.getZSpan();
        long volume = (long) sx * sy * sz;
        if (sx <= 0 || sy <= 0 || sz <= 0 || volume <= 0 || volume > 8_000_000
                || Math.ceilDiv(volume, 64) != cells.length) return;
        var shape = new BitSetDiscreteVoxelShape(sx, sy, sz);
        for (int i = 0; i < cells.length; i++) {
            for (long remaining = cells[i]; remaining != 0; remaining &= remaining - 1) {
                int index = (i << 6) + Long.numberOfTrailingZeros(remaining);
                if (index < volume) shape.fill(index % sx, index / (sx * sz), index / sx % sz);
            }
        }
        edges(shape, bounds, CYAN, 2);
        var gaps = new BitSetDiscreteVoxelShape(sx, sy, sz);
        var pos = new BlockPos.MutableBlockPos();
        shape.forAllFaces((side, x, y, z) -> {
            pos.set(bounds.minX() + x, bounds.minY() + y, bounds.minZ() + z);
            if (packet.contains(pos.relative(side))) return;
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && chunk.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) gaps.fill(x, y, z);
        });
        if (!gaps.isEmpty()) edges(gaps, bounds, RED, 4);
    }

    private void edges(BitSetDiscreteVoxelShape shape, BoundingBox bounds, int color, float width) {
        shape.forAllEdges((x, y, z, a, b, c) -> lines.add(new LineGizmo(
                new Vec3(bounds.minX() + x, bounds.minY() + y, bounds.minZ() + z),
                new Vec3(bounds.minX() + a, bounds.minY() + b, bounds.minZ() + c), color, width)), true);
    }
}
