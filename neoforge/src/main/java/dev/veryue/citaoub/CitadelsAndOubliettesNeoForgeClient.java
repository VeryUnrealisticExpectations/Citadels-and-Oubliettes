package dev.veryue.citaoub;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.veryue.citaoub.client.DungeonOverlay;
import dev.veryue.citaoub.client.PortalFadeOverlay;
import dev.veryue.citaoub.client.PortalScene;
import dev.veryue.citaoub.client.PortalTexture;
import dev.veryue.citaoub.dungeon.DungeonDebug;
import dev.veryue.citaoub.dungeon.PortalFade;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.context.ContextKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@Mod(value = "cit_a_oub", dist = Dist.CLIENT)
public class CitadelsAndOubliettesNeoForgeClient {
    private static final ContextKey<CustomGeometryRenderer> PORTALS = new ContextKey<>(CastleTypes.id("portals"));

    private static final RenderType DEBUG = RenderType.create("cit_a_oub:dungeon_debug",
            RenderSetup.builder(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(CastleTypes.id("pipeline/dungeon_debug"))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                    .build()).createRenderSetup());

    public CitadelsAndOubliettesNeoForgeClient(IEventBus eventBus) {
        var scene = new PortalScene();
        eventBus.addListener((RegisterClientPayloadHandlersEvent event) -> {
            event.register(PortalFade.TYPE, (fade, context) -> PortalFadeOverlay.receive(fade));
            event.register(DungeonDebug.TYPE, (packet, context) -> scene.debug(packet));
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel level) scene.setLevel(level);
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ClientLevel level) scene.unloadLevel(level);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel) scene.load(event.getChunk());
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() instanceof ClientLevel) scene.unload(event.getChunk());
        });
        NeoForge.EVENT_BUS.addListener((ExtractLevelRenderStateEvent event) -> {
            var level = event.getLevel();
            var state = event.getRenderState();
            state.setRenderData(PORTALS, scene.extract(level, state.cameraRenderState));
        });
        NeoForge.EVENT_BUS.addListener((SubmitCustomGeometryEvent event) -> {
            var portals = event.getLevelRenderState().getRenderData(PORTALS);
            if (portals != null) event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), PortalTexture.RENDER_TYPE, portals);
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterLevel event) -> {
            var overlay = scene.overlay();
            if (overlay != null) drawOverlay(event, overlay);
        });
    }

    // Iris can occlude even always-on-top gizmos during the world pass.
    private static void drawOverlay(RenderLevelStageEvent.AfterLevel event, DungeonOverlay overlay) {
        var primitives = new DrawableGizmoPrimitives();
        overlay.emit(primitives, 1);
        if (primitives.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            stack.mul(event.getModelViewMatrix());
            var lines = buffers.getBuffer(DEBUG);
            primitives.render(event.getPoseStack(), ignored -> lines,
                    event.getLevelRenderState().cameraRenderState, event.getModelViewMatrix());
            buffers.endBatch(DEBUG);
        } finally {
            stack.popMatrix();
        }
    }
}
