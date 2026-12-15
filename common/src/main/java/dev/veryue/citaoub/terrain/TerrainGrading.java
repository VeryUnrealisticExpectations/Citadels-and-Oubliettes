package dev.veryue.citaoub.terrain;

import dev.veryue.citaoub.trail.TrailPiece;
import dev.veryue.citaoub.trail.TrailStructure;
import dev.veryue.citaoub.worldgen.registry.CastleStructure;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public class TerrainGrading {
    public static void gradeTerrainForStructure(WorldGenContext context, ChunkStep step,
                                                StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk) {
        var references = chunk.getAllReferences();
        if (references.isEmpty()) return;
        for (var entry : references.entrySet()) {
            if (entry.getValue().isEmpty() || !(entry.getKey() instanceof CastleStructure
                    || entry.getKey() instanceof TrailStructure)) continue;
            var manager = context.level().structureManager();
            if (!manager.shouldGenerateStructures()) return;
            var region = new WorldGenRegion(context.level(), chunks, step, chunk);
            var pos = chunk.getPos();
            var height = chunk.getHeightAccessorForGeneration();
            var clip = new BoundingBox(pos.getMinBlockX(), height.getMinY() + 1, pos.getMinBlockZ(),
                    pos.getMaxBlockX(), height.getMaxY(), pos.getMaxBlockZ());
            // Only read starts in the generation cache. CARVERS may write solely to its own chunk.
            manager.forWorldGenRegion(region).fillStartsForStructure(entry.getKey(), entry.getValue(), start -> {
                for (var piece : start.getPieces()) {
                    if (piece instanceof GroundPiece tile && tile.getBoundingBox().intersects(clip))
                        tile.afterCarvers(region, context.generator(), clip);
                    if (piece instanceof TrailPiece trail && trail.getBoundingBox().intersects(clip))
                        trail.afterCarvers(region, clip);
                }
            });
        }
    }
}
