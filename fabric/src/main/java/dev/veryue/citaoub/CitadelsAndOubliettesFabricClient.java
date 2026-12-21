package dev.veryue.citaoub;

import dev.veryue.citaoub.client.PortalFadeOverlay;
import dev.veryue.citaoub.client.PortalScene;
import dev.veryue.citaoub.client.PortalTexture;
import dev.veryue.citaoub.dungeon.DungeonDebug;
import dev.veryue.citaoub.dungeon.PortalFade;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.gizmos.Gizmos;

public class CitadelsAndOubliettesFabricClient implements ClientModInitializer {
    private static final RenderStateDataKey<CustomGeometryRenderer> PORTALS = RenderStateDataKey.create();

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(PortalFade.TYPE, (fade, context) -> PortalFadeOverlay.receive(fade));
        var scene = new PortalScene();
        ClientPlayNetworking.registerGlobalReceiver(DungeonDebug.TYPE, (packet, context) -> scene.debug(packet));
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> scene.setLevel(level));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> scene.setLevel(null)));
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> scene.load(chunk));
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> scene.unload(chunk));
        LevelRenderEvents.END_EXTRACTION.register(context -> {
            var overlay = scene.overlay();
            if (overlay != null) Gizmos.addGizmo(overlay).setAlwaysOnTop();
            var level = context.level();
            var state = context.levelState();
            state.setData(PORTALS, scene.extract(level, state.cameraRenderState));
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            var portals = context.levelState().getData(PORTALS);
            if (portals != null) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), PortalTexture.RENDER_TYPE, portals);
        });
    }
}
