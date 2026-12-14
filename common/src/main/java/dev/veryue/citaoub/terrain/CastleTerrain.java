package dev.veryue.citaoub.terrain;

import dev.veryue.citaoub.plan.Module;
import dev.veryue.citaoub.plan.Plan;
import java.util.OptionalInt;
import java.util.function.IntBinaryOperator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

public class CastleTerrain {
    private final int centerX;
    private final int centerZ;
    private final int minimum;
    private final int maximum;
    private final IntBinaryOperator floor;

    public CastleTerrain(Structure.GenerationContext context, int centerX, int centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
        minimum = Math.max(context.heightAccessor().getMinY() + 2, context.chunkGenerator().getSeaLevel());
        maximum = context.heightAccessor().getMaxY() - 56;
        floor = (x, z) -> height(context, x, z);
    }

    public OptionalInt sample() {
        return SiteSurvey.sample(floor, centerX, centerZ, minimum, maximum);
    }

    public int approach(Plan plan, int baseY) {
        Module gate = plan.approach();
        int height = floor.applyAsInt(centerX + gate.worldX(0, GroundGrid.APPROACH_LENGTH),
                centerZ + gate.worldZ(0, GroundGrid.APPROACH_LENGTH));
        return Math.clamp(Math.max(minimum, height) - baseY, -5, 5);
    }

    private static int height(Structure.GenerationContext context, int x, int z) {
        return context.chunkGenerator().getFirstOccupiedHeight(x, z,
                Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
    }
}
