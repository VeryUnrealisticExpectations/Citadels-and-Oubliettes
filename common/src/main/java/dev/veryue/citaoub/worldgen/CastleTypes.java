package dev.veryue.citaoub.worldgen;

import dev.veryue.citaoub.terrain.GroundPiece;
import dev.veryue.citaoub.worldgen.registry.CastleStructure;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

public class CastleTypes {
    public static final Identifier CASTLES_ID = id("castles");
    public static final Identifier TIERED_CASTLE_ID = id("tiered_castle");
    public static final Identifier GROUND_ID = id("ground");
    public static final Identifier MODULE_ID = id("module");
    public static final StructureType<CastleStructure> CASTLE = () -> CastleStructure.CODEC;
    public static final StructurePieceType GROUND = GroundPiece::new;
    public static final StructurePieceType MODULE = ModulePiece::new;

    public static Identifier resolve(String name) {
        return name.indexOf(':') < 0 ? id(name) : Identifier.parse(name);
    }

    public static String key(Identifier id) {
        return id.getNamespace().equals(MODULE_ID.getNamespace()) ? id.getPath() : id.toString();
    }

    public static String moduleKey(Identifier id) {
        // Keep planner ordering, chance overrides and saved module names stable across the folder move.
        String key = key(id);
        return key.startsWith("castle/") ? key.substring(key.lastIndexOf('/') + 1) : key;
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("cit_a_oub", path);
    }
}
