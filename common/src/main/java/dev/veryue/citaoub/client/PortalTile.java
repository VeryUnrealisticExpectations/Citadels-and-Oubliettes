package dev.veryue.citaoub.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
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

    public void draw(CameraRenderState camera, VertexConsumer out, int tick) {
        if (!camera.cullFrustum.isVisible(bounds)) return;
        float x = (float) (bounds.minX - camera.pos.x);
        float y = (float) (bounds.minY - camera.pos.y);
        float z = (float) (bounds.minZ - camera.pos.z);
        // Aim the sheet at the viewer. An inward-facing black plane hides the wall during crossing.
        float normal = alongZ ? x : z;
        boolean front = normal < -0.5F;
        face(out, x, y, z, front ? 0.5625F : 0.4375F, front, tick, 0xffffffff);
        if (normal > -1.0F && normal < 0.0F) {
            face(out, x, y, z, 0.0625F, true, tick, 0xff000000);
            face(out, x, y, z, 0.9375F, false, tick, 0xff000000);
        }
    }

    private void face(VertexConsumer out, float x, float y, float z, float depth, boolean front, int tick, int color) {
        float x0 = alongZ ? x + depth : x;
        float x1 = alongZ ? x + depth : x + 1;
        float z0 = alongZ ? z + 1 : z + depth;
        float z1 = alongZ ? z : z + depth;
        int bottom = front ? 0 : 1;
        int top = 1 - bottom;
        float u0 = (float) edges / PortalTexture.MASKS;
        float u1 = (float) (edges + 1) / PortalTexture.MASKS;
        float v0 = (float) (tick + top) / PortalTexture.PERIOD;
        float v1 = (float) (tick + bottom) / PortalTexture.PERIOD;
        float nx = alongZ ? top - bottom : 0;
        float nz = alongZ ? 0 : top - bottom;
        out.addVertex(x0, y + bottom, z0, color, u0, v0, 0, LightCoordsUtil.FULL_BRIGHT, nx, 0, nz);
        out.addVertex(x1, y + bottom, z1, color, u1, v0, 0, LightCoordsUtil.FULL_BRIGHT, nx, 0, nz);
        out.addVertex(x1, y + top, z1, color, u1, v1, 0, LightCoordsUtil.FULL_BRIGHT, nx, 0, nz);
        out.addVertex(x0, y + top, z0, color, u0, v1, 0, LightCoordsUtil.FULL_BRIGHT, nx, 0, nz);
    }
}
