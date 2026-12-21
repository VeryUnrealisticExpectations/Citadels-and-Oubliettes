package dev.veryue.citaoub.client;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public class PortalTile {
    private final AABB bounds;
    private final boolean alongZ;
    private final int edges;

    public PortalTile(BlockPos pos, boolean alongZ, int edges) {
        this.bounds = new AABB(pos);
        this.alongZ = alongZ;
        this.edges = edges;
    }

    public static RenderSetup createSetup() {
        var pipeline = RenderPipeline.builder()
                .withLocation(CastleTypes.id("pipeline/dungeon_portal"))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader(CastleTypes.id("core/dungeon_portal"))
                .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withUniform("Globals", UniformType.UNIFORM_BUFFER)
                .withSampler("Sampler0").withSampler("Sampler1")
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .withCull(true).build();
        return RenderSetup.builder(pipeline)
                .withTexture("Sampler0", CastleTypes.id("textures/effect/dungeon_portal.png"))
                .withTexture("Sampler1", CastleTypes.id("textures/effect/dungeon_portal_edge.png"))
                .createRenderSetup();
    }

    public void draw(CameraRenderState camera, VertexConsumer out) {
        if (!camera.cullFrustum.isVisible(bounds)) return;
        float x = (float) (bounds.minX - camera.pos.x);
        float y = (float) (bounds.minY - camera.pos.y);
        float z = (float) (bounds.minZ - camera.pos.z);
        // Aim the sheet at the viewer. An inward-facing black plane hides the wall during crossing.
        float normal = alongZ ? x : z;
        boolean front = normal < -0.5F;
        face(out, x, y, z, front ? 0.5625F : 0.4375F, front, edges + 1);
        if (normal > -1.0F && normal < 0.0F) {
            face(out, x, y, z, 0.0625F, true, 0);
            face(out, x, y, z, 0.9375F, false, 0);
        }
    }

    private void face(VertexConsumer out, float x, float y, float z, float depth, boolean front, int mask) {
        float x0 = alongZ ? x + depth : x;
        float x1 = alongZ ? x + depth : x + 1;
        float z0 = alongZ ? z + 1 : z + depth;
        float z1 = alongZ ? z : z + depth;
        float bottom = front ? 0 : 1;
        float top = 1 - bottom;
        out.addVertex(x0, y + bottom, z0).setUv(0, top).setColor(mask, 0, 0, 255);
        out.addVertex(x1, y + bottom, z1).setUv(1, top).setColor(mask, 0, 0, 255);
        out.addVertex(x1, y + top, z1).setUv(1, bottom).setColor(mask, 0, 0, 255);
        out.addVertex(x0, y + top, z0).setUv(0, bottom).setColor(mask, 0, 0, 255);
    }
}
