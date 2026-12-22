package dev.veryue.citaoub;

import com.mojang.serialization.MapCodec;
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
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class CitadelsAndOubliettesFabric implements ModInitializer {
    public static final Registry<MapCodec<? extends DungeonDifficultyProvider>> DIFFICULTY_PROVIDERS =
            FabricRegistryBuilder.create(DungeonDifficultyProvider.REGISTRY).buildAndRegister();

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, DungeonPortalBlock.KEY,
                new DungeonPortalBlock(BlockBehaviour.Properties.of().setId(DungeonPortalBlock.KEY)));
        PayloadTypeRegistry.clientboundPlay().register(PortalFade.TYPE, PortalFade.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DungeonDebug.TYPE, DungeonDebug.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PortalReady.TYPE, PortalReady.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PortalReady.TYPE, (ready, context) -> ready.handle(context.player()));
        var events = new FabricCustomEvents();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                DungeonManager.get(server).joined(handler.getPlayer()));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) ->
                DungeonManager.get(to.getServer()).changedLevel(player, from.dimension()));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) ->
                DungeonManager.get(player.level().getServer()).changedLevel(player, oldPlayer.level().dimension()));
        var discovery = new StructureDiscovery();
        ServerLifecycleEvents.SERVER_STARTING.register(discovery::validate);
        ServerLifecycleEvents.SERVER_STARTING.register(ModuleLibrary::validate);
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> DungeonManager.registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> DungeonManager.get(server).start(
                FabricLoader.getInstance().getConfigDir(),
                level -> ServerLevelEvents.LOAD.invoker().onLevelLoad(server, level),
                level -> ServerLevelEvents.UNLOAD.invoker().onLevelUnload(server, level)));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            discovery.tick(server);
            DungeonManager.get(server).tick(events);
        });
        DynamicRegistries.register(ModuleDefinition.REGISTRY, ModuleDefinition.CODEC);
        DynamicRegistries.register(Encounter.REGISTRY, Encounter.CODEC);
        DynamicRegistries.register(DungeonLayout.REGISTRY, DungeonLayout.CODEC);
        DynamicRegistries.register(DiscoveryNamePool.REGISTRY, DiscoveryNamePool.CODEC);
        Registry.register(DIFFICULTY_PROVIDERS, ServerDifficultyProvider.ID, ServerDifficultyProvider.CODEC);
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
