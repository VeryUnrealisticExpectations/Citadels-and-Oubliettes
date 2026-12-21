package dev.veryue.citaoub.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

public record DungeonLine(int x, int y, int z, int endX, int endY, int endZ, int color, float width) {
    public void draw(VertexConsumer out, Vec3 camera) {
        float nx = Integer.compare(endX, x);
        float ny = Integer.compare(endY, y);
        float nz = Integer.compare(endZ, z);
        out.addVertex((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z))
                .setColor(color).setNormal(nx, ny, nz).setLineWidth(width);
        out.addVertex((float) (endX - camera.x), (float) (endY - camera.y), (float) (endZ - camera.z))
                .setColor(color).setNormal(nx, ny, nz).setLineWidth(width);
    }
}
