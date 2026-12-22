package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record DungeonReturn(UUID dungeon, Vec3 position, Vec2 rotation, long generatedAt) {
    private static final int[] COLUMNS = {0, -1, 1};
    public static final Codec<DungeonReturn> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.STRING_CODEC.fieldOf("dungeon").forGetter(DungeonReturn::dungeon),
            Vec3.CODEC.fieldOf("position").forGetter(DungeonReturn::position),
            Vec2.CODEC.fieldOf("rotation").forGetter(DungeonReturn::rotation),
            Codec.LONG.optionalFieldOf("generated_at", -1L).forGetter(DungeonReturn::generatedAt)
    ).apply(i, DungeonReturn::new));

    public DungeonReturn(UUID dungeon, Vec3 position, Vec2 rotation) {
        this(dungeon, position, rotation, -1);
    }

    public DungeonReturn(UUID dungeon, BlockPos center, Direction facing) {
        this(dungeon, Vec3.atBottomCenterOf(center.relative(facing, 2)), new Vec2(facing.toYRot(), 0));
    }

    public @Nullable Vec3 landing(ServerLevel world) {
        var facing = Direction.fromYRot(rotation.x);
        var right = facing.getCounterClockWise();
        var target = BlockPos.containing(position);
        for (int depth = 0; depth <= 1; depth++) {
            for (int column : COLUMNS) {
                var feet = target.relative(facing, -depth).relative(right, column);
                var floor = feet.below();
                if (world.getWorldBorder().isWithinBounds(feet) && world.isEmptyBlock(feet)
                        && world.isEmptyBlock(feet.above())
                        && world.getBlockState(floor).isCollisionShapeFullBlock(world, floor)) {
                    return Vec3.atBottomCenterOf(feet);
                }
            }
        }
        return null;
    }
}
