package dev.veryue.citaoub.discovery;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

public interface Discoverable {
    boolean isDiscoveryHit(StructurePiece piece, BlockPos hit);

    default @Nullable DiscoveryNameHolder nameHolder(StructureStart start) {
        for (var piece : start.getPieces()) {
            if (piece instanceof DiscoveryNameHolder holder) return holder;
        }
        return null;
    }
}
