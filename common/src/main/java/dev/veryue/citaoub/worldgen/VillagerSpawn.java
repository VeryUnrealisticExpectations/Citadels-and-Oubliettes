package dev.veryue.citaoub.worldgen;

import dev.veryue.citaoub.plan.Marker;
import dev.veryue.citaoub.plan.Module;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public class VillagerSpawn {
    private static final long SALT = 0x56696c6c61676572L;
    private final BlockPos feet;
    private final Direction facing;
    private boolean placed;

    public VillagerSpawn(BlockPos feet, Direction facing, boolean placed) {
        this.feet = feet;
        this.facing = facing;
        this.placed = placed;
    }

    public static VillagerSpawn choose(BlockPos center, Module module, Marker marker, float chance, long seed) {
        if (marker == null || chance <= 0) return null;
        // Moving the spawn point inside a building must not reroll its occupant.
        long anchor = BlockPos.asLong(center.getX() + module.x(), center.getY() + module.y(), center.getZ() + module.z());
        if (new SplittableRandom(seed ^ anchor ^ SALT).nextDouble() >= chance) return null;
        var placed = marker.placed(module);
        var feet = center.offset(placed.x(), placed.y(), placed.z());
        var facing = Direction.getNearest(placed.dx(), 0, placed.dz(), Direction.NORTH);
        return new VillagerSpawn(feet, facing, false);
    }

    public static VillagerSpawn load(CompoundTag tag) {
        if (!tag.contains("VillagerPos")) return null;
        return new VillagerSpawn(BlockPos.of(tag.getLong("VillagerPos").orElseThrow()),
                Direction.from2DDataValue(tag.getInt("VillagerFacing").orElseThrow()),
                tag.getBoolean("VillagerPlaced").orElseThrow());
    }

    public synchronized void save(CompoundTag tag) {
        tag.putLong("VillagerPos", feet.asLong());
        tag.putInt("VillagerFacing", facing.get2DDataValue());
        tag.putBoolean("VillagerPlaced", placed);
    }

    public synchronized void spawn(WorldGenLevel level, BoundingBox clip) {
        if (placed || !clip.isInside(feet)) return;
        var floor = feet.below();
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()
                || !level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return;
        var villager = EntityType.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (villager == null) return;
        float yaw = facing.toYRot();
        villager.snapTo(feet, yaw, 0);
        villager.setYHeadRot(yaw);
        villager.setYBodyRot(yaw);
        villager.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntityWithPassengers(villager);
        placed = true;
    }
}
