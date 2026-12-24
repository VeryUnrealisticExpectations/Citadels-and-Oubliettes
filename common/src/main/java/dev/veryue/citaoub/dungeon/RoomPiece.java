package dev.veryue.citaoub.dungeon;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;

public record RoomPiece(StructureTemplate template, BlockPos origin, Rotation rotation,
                        Optional<Identifier> encounter, List<JigsawBlockInfo> markers) {
    public RoomPiece(StructureTemplate template, BlockPos origin, Rotation rotation, Optional<Identifier> encounter) {
        this(template, origin, rotation, encounter, template.getJigsaws(origin, rotation));
    }

    public BoundingBox bounds() {
        return template.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), origin);
    }

    public static StructureTemplate load(ServerLevel level, Identifier template) {
        return level.getServer().getStructureManager().get(template)
                .orElseThrow(() -> new IllegalArgumentException("Missing room template " + template));
    }

    public void place(ServerLevel level, RandomSource random) {
        place(level, template, origin, rotation, random);
    }

    public static void place(ServerLevel level, StructureTemplate template, BlockPos origin,
                             Rotation rotation, RandomSource random) {
        var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).addProcessor(JigsawReplacementProcessor.INSTANCE);
        if (!template.placeInWorld(level, origin, origin, settings, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("Failed to place room piece at " + origin);
        }
    }
}
