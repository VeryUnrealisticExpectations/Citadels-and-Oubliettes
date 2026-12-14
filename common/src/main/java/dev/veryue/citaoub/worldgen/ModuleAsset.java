package dev.veryue.citaoub.worldgen;

import dev.veryue.citaoub.plan.Footprint;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public record ModuleAsset(Identifier module, Identifier location, StructureTemplate template, Footprint shape,
                          Optional<Float> villagerChance, StructureProcessorList processors) {
}
