package dev.veryue.citaoub.mixin;

import dev.veryue.citaoub.terrain.CastleGrading;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// so lithostitched apparently doesn't have anything for carvers i thought it did
// so we'll just mixin in and do some more terrain mods to make the land suitable for the castle
// sine the castles are so large
@Mixin(ChunkStatusTasks.class)
public abstract class ChunkStatusTasksMixin {
    @Inject(method = "generateCarvers", at = @At("RETURN"))
    private static void cit_a_oub$gradeTerrain(WorldGenContext context, ChunkStep step,
                                              StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk,
                                              CallbackInfoReturnable<CompletableFuture<ChunkAccess>> callback) {
        CastleGrading.flattenTerrainForStructure(context, step, chunks, chunk);
    }
}
