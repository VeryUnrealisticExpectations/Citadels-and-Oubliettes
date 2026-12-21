package dev.veryue.citaoub.mixin.protection;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the template palette so the dungeon shell follows the shape of the room. */
@Mixin(StructureTemplate.class)
public interface DungeonTemplateAccess {
    @Accessor("palettes")
    public List<StructureTemplate.Palette> cit_a_oub$palettes();
}
