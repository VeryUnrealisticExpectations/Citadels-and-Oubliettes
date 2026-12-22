package dev.veryue.citaoub;

import dev.veryue.citaoub.discovery.DiscoveryNamePool;
import dev.veryue.citaoub.discovery.StructureDiscovery;
import dev.veryue.citaoub.dungeon.DungeonDebug;
import dev.veryue.citaoub.dungeon.DungeonManager;
import dev.veryue.citaoub.dungeon.DungeonPortalBlock;
import dev.veryue.citaoub.dungeon.PortalFade;
import dev.veryue.citaoub.dungeon.PortalReady;
import dev.veryue.citaoub.dungeon.encounter.DungeonDifficultyProvider;
import dev.veryue.citaoub.dungeon.DungeonLayout;
import dev.veryue.citaoub.dungeon.encounter.Encounter;
import dev.veryue.citaoub.dungeon.encounter.ServerDifficultyProvider;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.trail.TrailStructure;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import dev.veryue.citaoub.worldgen.registry.ModuleLibrary;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

@Mod("cit_a_oub")
public class CitadelsAndOubliettesNeoForge {
    public CitadelsAndOubliettesNeoForge(IEventBus eventBus) {
        var events = new NeoForgeCustomEvents();
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player)
                DungeonManager.get(player.level().getServer()).joined(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player)
                DungeonManager.get(player.level().getServer()).changedLevel(player, event.getFrom());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
            if (event.getEntity() instanceof ServerPlayer player)
                DungeonManager.get(player.level().getServer()).changedLevel(player, event.getOriginal().level().dimension());
        });
        var discovery = new StructureDiscovery();
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            ModuleLibrary.validate(event.getServer());
            discovery.validate(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DungeonManager.registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var server = event.getServer();
            DungeonManager.get(server).snapshotRestoration(level -> level.restoringBlockSnapshots);
            DungeonManager.get(server).start(FMLPaths.CONFIGDIR.get(), level -> {
                server.markWorldsDirty();
                NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
            }, level -> {
                server.markWorldsDirty();
                NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
            });
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            var server = event.getServer();
            discovery.tick(server);
            DungeonManager.get(server).tick(events);
        });
        eventBus.addListener(this::register);
        eventBus.addListener(this::registerNetwork);
        eventBus.addListener((NewRegistryEvent event) -> event.create(new RegistryBuilder<>(DungeonDifficultyProvider.REGISTRY)));
        eventBus.addListener(this::registerModules);
        eventBus.addListener(CastleChestLoot::gatherData);
    }

    private void registerNetwork(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(PortalFade.TYPE, PortalFade.CODEC);
        registrar.playToClient(DungeonDebug.TYPE, DungeonDebug.CODEC);
        registrar.playToServer(PortalReady.TYPE, PortalReady.CODEC,
                (ready, context) -> ready.handle((ServerPlayer) context.player()));
    }

    private void registerModules(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(ModuleDefinition.REGISTRY, ModuleDefinition.CODEC);
        event.dataPackRegistry(Encounter.REGISTRY, Encounter.CODEC);
        event.dataPackRegistry(DungeonLayout.REGISTRY, DungeonLayout.CODEC);
        event.dataPackRegistry(DiscoveryNamePool.REGISTRY, DiscoveryNamePool.CODEC);
    }

    private void register(RegisterEvent event) {
        event.register(Registries.BLOCK, DungeonPortalBlock.KEY.identifier(),
                () -> new DungeonPortalBlock(BlockBehaviour.Properties.of().setId(DungeonPortalBlock.KEY)));
        event.register(DungeonDifficultyProvider.REGISTRY, ServerDifficultyProvider.ID, () -> ServerDifficultyProvider.CODEC);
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
