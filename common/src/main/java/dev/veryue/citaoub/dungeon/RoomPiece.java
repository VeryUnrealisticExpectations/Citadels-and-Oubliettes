package dev.veryue.citaoub.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public record RoomPiece(StructureTemplate template, BlockPos origin, Rotation rotation) {
    public BoundingBox bounds() {
        return template.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), origin);
    }

    public void place(ServerLevel level, RandomSource random) {
        var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).addProcessor(JigsawReplacementProcessor.INSTANCE);
        if (!template.placeInWorld(level, origin, origin, settings, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("Failed to place room piece at " + origin);
        }
    }
}
