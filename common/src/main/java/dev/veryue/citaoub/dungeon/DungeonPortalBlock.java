package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.MapCodec;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class DungeonPortalBlock extends Block {
    public static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, CastleTypes.id("dungeon_portal"));
    public static final MapCodec<DungeonPortalBlock> CODEC = simpleCodec(DungeonPortalBlock::new);
    private static final VoxelShape CONTACT_X = Block.box(0, 0, 7, 16, 16, 9);
    private static final VoxelShape CONTACT_Z = Block.box(7, 0, 0, 9, 16, 16);

    public DungeonPortalBlock(Properties properties) {
        // Fluids use the solid flag independently of the walk-through collision shape.
        super(properties.noCollision().noOcclusion().forceSolidOn().strength(-1.0F, 3600000.0F).noLootTable()
                .pushReaction(PushReaction.BLOCK).lightLevel(state -> 5).noTerrainParticles());
    }

    @Override
    public MapCodec<DungeonPortalBlock> codec() {
        return CODEC;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public VoxelShape getEntityInsideCollisionShape(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        if (!(entity instanceof ServerPlayer)) return Shapes.empty();
        return alongZ(level, pos) ? CONTACT_Z : CONTACT_X;
    }

    public static boolean alongZ(BlockGetter level, BlockPos pos) {
        if (hasZNeighbour(level, pos)) return true;
        if (level.getBlockState(pos.east()).getBlock() instanceof DungeonPortalBlock
                || level.getBlockState(pos.west()).getBlock() instanceof DungeonPortalBlock) return false;
        // On a narrow tip or next to a hole, use the adjoining row to resolve the plane.
        var above = pos.above();
        if (level.getBlockState(above).getBlock() instanceof DungeonPortalBlock && hasZNeighbour(level, above)) return true;
        var below = pos.below();
        return level.getBlockState(below).getBlock() instanceof DungeonPortalBlock && hasZNeighbour(level, below);
    }

    private static boolean hasZNeighbour(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos.north()).getBlock() instanceof DungeonPortalBlock
                || level.getBlockState(pos.south()).getBlock() instanceof DungeonPortalBlock;
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                             InsideBlockEffectApplier effects, boolean precise) {
        if (entity instanceof ServerPlayer player) {
            DungeonManager.get(player.level().getServer()).touchPortal(player, pos, state);
        }
    }
}
