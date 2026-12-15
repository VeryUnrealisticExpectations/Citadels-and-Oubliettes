package dev.veryue.citaoub.terrain;

import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public interface TerrainPiece {
    void afterCarvers(WorldGenLevel level, ChunkGenerator generator, BoundingBox clip);
}
