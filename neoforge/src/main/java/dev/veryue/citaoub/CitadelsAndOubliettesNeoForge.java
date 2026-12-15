package dev.veryue.citaoub;

import dev.veryue.citaoub.discovery.StructureDiscovery;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.trail.TrailStructure;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import dev.veryue.citaoub.worldgen.registry.ModuleLibrary;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod("cit_a_oub")
public class CitadelsAndOubliettesNeoForge {
    public CitadelsAndOubliettesNeoForge(IEventBus eventBus) {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> ModuleLibrary.validate(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> StructureDiscovery.tick(event.getServer()));
        eventBus.addListener(this::register);
        eventBus.addListener(this::registerModules);
        eventBus.addListener(CastleChestLoot::gatherData);
    }

    private void registerModules(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(ModuleDefinition.REGISTRY, ModuleDefinition.CODEC);
    }

    private void register(RegisterEvent event) {
        event.register(Registries.STRUCTURE_TYPE, CastleTypes.TIERED_CASTLE_ID, () -> CastleTypes.CASTLE);
        event.register(Registries.STRUCTURE_PIECE, CastleTypes.GROUND_ID, () -> CastleTypes.GROUND);
        event.register(Registries.STRUCTURE_PIECE, CastleTypes.MODULE_ID, () -> CastleTypes.MODULE);
        event.register(Registries.STRUCTURE_TYPE, TombStructure.ID, () -> TombStructure.TYPE);
        event.register(Registries.STRUCTURE_PIECE, TombStructure.PIECE_ID, () -> TombStructure.PIECE);
        event.register(Registries.STRUCTURE_TYPE, TrailStructure.ID, () -> TrailStructure.TYPE);
        event.register(Registries.STRUCTURE_PIECE, TrailStructure.TILE_ID, () -> TrailStructure.PIECE);
        event.register(Registries.STRUCTURE_PIECE, TrailStructure.MARKER_ID, () -> TrailStructure.MARKER);
    }
}
