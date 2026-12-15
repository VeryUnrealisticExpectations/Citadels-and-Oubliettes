package dev.veryue.citaoub;

import dev.veryue.citaoub.discovery.StructureDiscovery;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.trail.TrailStructure;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import dev.veryue.citaoub.worldgen.registry.ModuleLibrary;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class CitadelsAndOubliettesFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(ModuleLibrary::validate);
        ServerTickEvents.END_SERVER_TICK.register(StructureDiscovery::tick);
        DynamicRegistries.register(ModuleDefinition.REGISTRY, ModuleDefinition.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, CastleTypes.TIERED_CASTLE_ID, CastleTypes.CASTLE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, CastleTypes.GROUND_ID, CastleTypes.GROUND);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, CastleTypes.MODULE_ID, CastleTypes.MODULE);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, TombStructure.ID, TombStructure.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, TombStructure.PIECE_ID, TombStructure.PIECE);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, TrailStructure.ID, TrailStructure.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, TrailStructure.TILE_ID, TrailStructure.PIECE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, TrailStructure.MARKER_ID, TrailStructure.MARKER);
    }
}
