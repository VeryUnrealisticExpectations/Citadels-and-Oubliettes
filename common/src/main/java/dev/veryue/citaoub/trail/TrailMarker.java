package dev.veryue.citaoub.trail;

import dev.veryue.citaoub.trail.model.TrailCell;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public class TrailMarker extends StructurePiece {
    private final StructureTemplate template;
    private final boolean brazier;

    public TrailMarker(StructureTemplateManager templates, TrailCell cell) {
        super(TrailStructure.MARKER, 0, bounds(cell, cell.brazier() ? 1 : 0));
        brazier = cell.brazier();
        template = load(templates, brazier);
    }

    public TrailMarker(StructurePieceSerializationContext context, CompoundTag tag) {
        super(TrailStructure.MARKER, tag);
        brazier = tag.getBoolean("Brazier").orElseThrow();
        template = load(context.structureTemplateManager(), brazier);
    }

    private static BoundingBox bounds(TrailCell cell, int r) {
        return new BoundingBox(cell.x() - r, cell.y() + 1, cell.z() - r,
                cell.x() + r, cell.y() + 2, cell.z() + r);
    }

    private static StructureTemplate load(StructureTemplateManager manager, boolean brazier) {
        var id = CastleTypes.id(brazier ? "trail/soul_brazier" : "trail/torch_post");
        var template = manager.get(id).orElseThrow(() -> new IllegalArgumentException("Missing " + id));
        int width = brazier ? 3 : 1;
        var size = template.getSize();
        if (size.getX() != width || size.getY() != 2 || size.getZ() != width)
            throw new IllegalArgumentException("Bad trail marker size for " + id);
        return template;
    }

    @Override
    public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putBoolean("Brazier", brazier);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos pos, BlockPos reference) {
        var origin = new BlockPos(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ());
        var placement = new StructurePlaceSettings().setBoundingBox(clip).setIgnoreEntities(true)
                .setKnownShape(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        template.placeInWorld(level, origin, reference, placement, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
